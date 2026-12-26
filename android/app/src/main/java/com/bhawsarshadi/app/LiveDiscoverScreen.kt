package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class DiscoverParams(
    @SerialName("p_viewer_profile_id") val viewerProfileId: String,
    @SerialName("p_search") val search: String? = null,
    @SerialName("p_min_age") val minAge: Int? = null,
    @SerialName("p_max_age") val maxAge: Int? = null,
    @SerialName("p_city") val city: String? = null,
    @SerialName("p_community") val community: String? = null,
    @SerialName("p_limit") val limit: Int = 20,
    @SerialName("p_offset") val offset: Int = 0
)

@Serializable
private data class RecordSwipeParams(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_target_profile_id") val targetProfileId: String,
    @SerialName("p_decision") val decision: String
)

@Serializable
private data class DiscoverProfile(
    @SerialName("profile_id") val profileId: String,
    @SerialName("display_name") val displayName: String,
    val gender: String,
    val age: Int,
    @SerialName("height_cm") val heightCm: Int? = null,
    val community: String? = null,
    @SerialName("sub_community") val subCommunity: String? = null,
    val city: String? = null,
    val state: String? = null,
    @SerialName("education_level") val educationLevel: String? = null,
    @SerialName("education_detail") val educationDetail: String? = null,
    val occupation: String? = null,
    @SerialName("income_range") val incomeRange: String? = null,
    val about: String? = null,
    @SerialName("family_summary") val familySummary: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("primary_photo_path") val primaryPhotoPath: String? = null
)

@Serializable
private data class SwipeResult(
    val decision: String,
    val matched: Boolean,
    @SerialName("match_ended") val matchEnded: Boolean
)

@Composable
internal fun LiveDiscoverScreen(profileId: String) {
    val scope = rememberCoroutineScope()
    var profiles by remember(profileId) { mutableStateOf<List<DiscoverProfile>>(emptyList()) }
    var index by remember(profileId) { mutableStateOf(0) }
    var message by remember(profileId) { mutableStateOf("Loading profiles…") }
    var busy by remember { mutableStateOf(false) }

    suspend fun loadProfiles() {
        try {
            profiles = SupabaseClientProvider.client.postgrest.rpc(
                "discover_profiles",
                DiscoverParams(viewerProfileId = profileId)
            ).decodeList<DiscoverProfile>()
            index = 0
            message = if (profiles.isEmpty()) {
                "No profiles currently match your preferences."
            } else {
                "Showing profiles that match both users' preferences."
            }
        } catch (error: Exception) {
            message = error.message ?: "Could not load profiles."
        }
    }

    LaunchedEffect(profileId) { loadProfiles() }
    val profile = profiles.getOrNull(index)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Discover", style = MaterialTheme.typography.headlineSmall)
        if (profile == null) {
            Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(message)
                    OutlinedButton(onClick = { scope.launch { loadProfiles() } }) { Text("Refresh") }
                }
            }
        } else {
            Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(profile.displayName, style = MaterialTheme.typography.headlineSmall)
                    Text("Age: ${profile.age}")
                    profile.heightCm?.let { Text("Height: $it cm") }
                    profile.community?.let { Text("Community: $it") }
                    profile.subCommunity?.let { Text("Sub-community: $it") }
                    profile.city?.let { Text("City: $it") }
                    profile.state?.let { Text("State: $it") }
                    profile.educationDetail?.let { Text("Education: $it") }
                    profile.occupation?.let { Text("Occupation: $it") }
                    profile.incomeRange?.let { Text("Income range: $it") }
                    profile.about?.let { Text(it) }
                    if (profile.isVerified) Text("Verified profile", color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Contact information is not shown. A match is created only after both people independently choose Interested.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                SupabaseClientProvider.client.postgrest.rpc(
                                    "record_swipe",
                                    RecordSwipeParams(profileId, profile.profileId, "uninterested")
                                ).decodeAs<SwipeResult>()
                                index++
                                message = "Decision saved."
                            } catch (error: Exception) {
                                message = error.message ?: "Could not save decision."
                            } finally { busy = false }
                        }
                    }
                ) { Text("Uninterested") }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                val result = SupabaseClientProvider.client.postgrest.rpc(
                                    "record_swipe",
                                    RecordSwipeParams(profileId, profile.profileId, "interested")
                                ).decodeAs<SwipeResult>()
                                index++
                                message = if (result.matched) "It's a match! You can now chat." else "Interest saved privately."
                            } catch (error: Exception) {
                                message = error.message ?: "Could not save decision."
                            } finally { busy = false }
                        }
                    }
                ) { Text("Interested") }
            }
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
