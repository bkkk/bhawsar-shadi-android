package com.bhawsarshadi.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.net.URL
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

private const val MAX_PHOTO_BYTES = 2_900_000

@Serializable
private data class ProfilePhotoRow(
    val id: String,
    @SerialName("storage_path") val storagePath: String,
    val visibility: String,
    @SerialName("moderation_status") val moderationStatus: String,
    @SerialName("is_primary") val isPrimary: Boolean,
    @SerialName("sort_order") val sortOrder: Int
)

@Serializable
private data class RegisterProfilePhotoArgs(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_storage_path") val storagePath: String,
    @SerialName("p_visibility") val visibility: String = "connections"
)

@Serializable
private data class UpdateProfilePhotoSettingsArgs(
    @SerialName("p_photo_id") val photoId: String,
    @SerialName("p_visibility") val visibility: String,
    @SerialName("p_make_primary") val makePrimary: Boolean
)

private suspend fun compressPickedImage(context: android.content.Context, uri: Uri): ByteArray =
    withContext(Dispatchers.IO) {
        val source = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not read the selected image.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "The selected file is not a supported image." }

        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1800) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = BitmapFactory.decodeByteArray(source, 0, source.size, options)
            ?: error("Could not decode the selected image.")

        var quality = 86
        var output = ByteArray(0)
        repeat(8) {
            val buffer = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, buffer)
            output = buffer.toByteArray()
            buffer.close()
            if (output.size <= MAX_PHOTO_BYTES) return@repeat
            if (quality > 58) {
                quality -= 8
            } else {
                val nextWidth = (bitmap.width * 0.82f).toInt().coerceAtLeast(480)
                val nextHeight = (bitmap.height * 0.82f).toInt().coerceAtLeast(480)
                if (nextWidth >= bitmap.width || nextHeight >= bitmap.height) return@repeat
                val smaller = Bitmap.createScaledBitmap(bitmap, nextWidth, nextHeight, true)
                bitmap.recycle()
                bitmap = smaller
                quality = 78
            }
        }
        bitmap.recycle()
        require(output.size in 1..MAX_PHOTO_BYTES) {
            "Image could not be compressed below 3 MB. Choose a smaller image."
        }
        output
    }

@Composable
internal fun ProfilePhotosScreen(profileId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photos by remember(profileId) { mutableStateOf<List<ProfilePhotoRow>>(emptyList()) }
    var signedUrls by remember(profileId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember(profileId) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember(profileId) {
        mutableStateOf("Photos are private until approved. New uploads are reviewed by moderators.")
    }
    var pendingDelete by remember { mutableStateOf<ProfilePhotoRow?>(null) }
    var visibilityPhoto by remember { mutableStateOf<ProfilePhotoRow?>(null) }
    var visibilityMenu by remember { mutableStateOf(false) }

    suspend fun loadPhotos() {
        loading = true
        try {
            val client = SupabaseClientProvider.client
            val rows = client.postgrest["profile_photos"].select {
                filter { eq("profile_id", profileId) }
            }.decodeList<ProfilePhotoRow>().sortedBy { it.sortOrder }
            photos = rows
            val bucket = client.storage["profile-photos"]
            val urls = mutableMapOf<String, String>()
            rows.forEach { photo ->
                try {
                    urls[photo.id] = bucket.createSignedUrl(
                        path = photo.storagePath,
                        expiresIn = 5.minutes
                    )
                } catch (_: Exception) {
                    // Pending/rejected or non-visible objects intentionally have no usable signed preview.
                }
            }
            signedUrls = urls
        } catch (error: Exception) {
            message = error.message ?: "Could not load photos."
        } finally {
            loading = false
        }
    }

    suspend fun uploadPhoto(uri: Uri) {
        busy = true
        try {
            require(photos.size < 5) { "You can add up to five photos." }
            val bytes = compressPickedImage(context, uri)
            val path = "$profileId/${UUID.randomUUID()}.jpg"
            val bucket = SupabaseClientProvider.client.storage["profile-photos"]
            bucket.upload(path, bytes) {
                contentType = ContentType.Image.JPEG
            }
            try {
                SupabaseClientProvider.client.rpcWithParams(
                    "register_my_profile_photo",
                    RegisterProfilePhotoArgs(profileId, path)
                ).decodeAs<String>()
            } catch (error: Exception) {
                try { bucket.delete(path) } catch (_: Exception) { }
                throw error
            }
            message = "Photo uploaded. It will appear to other members after moderator approval."
            loadPhotos()
        } catch (error: Exception) {
            message = error.message ?: "Could not upload the photo."
        } finally {
            busy = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) scope.launch { uploadPhoto(uri) }
    }

    LaunchedEffect(profileId) { loadPhotos() }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Manage photos", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text(
            "Up to five photos. JPEG is stored privately; new photos start pending and need moderator approval. " +
                "Signed previews expire after five minutes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && !loading && photos.size < 5,
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) { Text(if (busy) "Uploading…" else "Add photo") }
            OutlinedButton(onClick = { scope.launch { loadPhotos() } }, enabled = !busy && !loading) {
                Text("Refresh")
            }
        }
        if (busy || loading) CircularProgressIndicator()
        if (photos.isEmpty() && !loading) {
            Text("No photos uploaded yet.")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(photos, key = { it.id }) { photo ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            signedUrls[photo.id]?.let { url ->
                                SupabasePhotoImage(
                                    url = url,
                                    modifier = Modifier.fillMaxWidth().height(220.dp)
                                )
                            } ?: Text(
                                "Preview unavailable while photo is pending, rejected, or private.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("Review: ${photo.moderationStatus}")
                            Text("Visibility: ${photo.visibility}")
                            if (photo.isPrimary) {
                                Text("Primary photo", color = MaterialTheme.colorScheme.primary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = {
                                        visibilityPhoto = photo
                                        visibilityMenu = true
                                    }
                                ) { Text("Privacy") }
                                if (photo.moderationStatus == "approved" && !photo.isPrimary) {
                                    OutlinedButton(
                                        enabled = !busy,
                                        onClick = {
                                            scope.launch {
                                                busy = true
                                                try {
                                                    SupabaseClientProvider.client.rpcWithParams(
                                                        "update_profile_photo_settings",
                                                        UpdateProfilePhotoSettingsArgs(photo.id, photo.visibility, true)
                                                    )
                                                    message = "Primary photo updated."
                                                    loadPhotos()
                                                } catch (error: Exception) {
                                                    message = error.message ?: "Could not update primary photo."
                                                } finally { busy = false }
                                            }
                                        }
                                    ) { Text("Make primary") }
                                }
                                TextButton(
                                    enabled = !busy,
                                    onClick = { pendingDelete = photo }
                                ) { Text("Delete") }
                            }
                            DropdownMenu(
                                expanded = visibilityMenu && visibilityPhoto?.id == photo.id,
                                onDismissRequest = { visibilityMenu = false }
                            ) {
                                listOf(
                                    "connections" to "Matches only",
                                    "discoverable" to "Approved members",
                                    "private" to "Only me"
                                ).forEach { (value, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            visibilityMenu = false
                                            scope.launch {
                                                busy = true
                                                try {
                                                    SupabaseClientProvider.client.rpcWithParams(
                                                        "update_profile_photo_settings",
                                                        UpdateProfilePhotoSettingsArgs(photo.id, value, false)
                                                    )
                                                    message = "Photo privacy updated."
                                                    loadPhotos()
                                                } catch (error: Exception) {
                                                    message = error.message ?: "Could not update photo privacy."
                                                } finally { busy = false }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    pendingDelete?.let { photo ->
        AlertDialog(
            onDismissRequest = { if (!busy) pendingDelete = null },
            title = { Text("Delete this photo?") },
            text = { Text("The stored image and its profile photo record will be deleted.") },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                val bucket = SupabaseClientProvider.client.storage["profile-photos"]
                                bucket.delete(photo.storagePath)
                                SupabaseClientProvider.client.postgrest["profile_photos"].delete {
                                    filter { eq("id", photo.id) }
                                }
                                pendingDelete = null
                                message = "Photo deleted."
                                loadPhotos()
                            } catch (error: Exception) {
                                message = error.message ?: "Could not delete the photo."
                            } finally { busy = false }
                        }
                    }
                ) { Text(if (busy) "Deleting…" else "Delete photo") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }, enabled = !busy) { Text("Cancel") }
            }
        )
    }
}

@Composable
internal fun SupabasePhotoImage(url: String, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                URL(url).openStream().use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) {
                null
            }
        }
    }
    bitmap?.let { image ->
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = "Profile photo",
            modifier = modifier
        )
    }
}
