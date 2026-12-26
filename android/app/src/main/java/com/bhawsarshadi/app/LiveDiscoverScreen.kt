package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.weight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes

@Serializable
private const val DISCOVER_PAGE_SIZE = 20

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
private data class CreateBlockRow(
    @SerialName("blocker_profile_id") val blockerProfileId: String,
    @SerialName("blocked_profile_id") val blockedProfileId: String
)

@Serializable
private data class CreateReportRow(
    @SerialName("reporter_profile_id") val reporterProfileId: String,
    @SerialName("reported_profile_id") val reportedProfileId: String,
    val reason: String,
    val details: String?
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
    var blockDialog by remember { mutableStateOf(false) }
    var reportDialog by remember { mutableStateOf(false) }
    var reportReasonMenu by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("other") }
    var reportDetails by remember { mutableStateOf("") }
    var signedPrimaryPhotoUrl by remember(profileId) { mutableStateOf<String?>(null) }
    var pageOffset by remember(profileId) { mutableStateOf(0) }
    var hasMore by remember(profileId) { mutableStateOf(true) }
    var searchText by remember(profileId) { mutableStateOf("") }
    var minAgeFilter by remember(profileId) { mutableStateOf("") }
    var maxAgeFilter by remember(profileId) { mutableStateOf("") }
    var cityFilter by remember(profileId) { mutableStateOf("") }
    var filtersExpanded by remember(profileId) { mutableStateOf(false) }
    val context = LocalContext.current
    var showSwipeGuide by remember(profileId) {
        mutableStateOf(!context.getSharedPreferences("bhawsar_shadi_ui", 0).getBoolean("swipe_guide_seen_$profileId", false))
    }

    fun recordDecision(decision: String) {
        val target = profiles.getOrNull(index) ?: return
        if (busy) return
        scope.launch {
            busy = true
            try {
                val result = SupabaseClientProvider.client.rpcWithParams(
                    "record_swipe",
                    RecordSwipeParams(profileId, target.profileId, decision)
                ).decodeAs<SwipeResult>()
                index++
                message = when {
                    result.matched -> "It's a match! You can now chat."
                    index >= profiles.size && hasMore -> "Batch complete. Load more profiles to continue."
                    index >= profiles.size -> "You've reached the end of the available profiles."
                    decision == "interested" -> "Interest saved privately."
                    else -> "Decision saved."
                }
            } catch (error: Exception) {
                message = error.message ?: "Could not save decision."
            } finally {
                busy = false
            }
        }
    }

    suspend fun loadProfiles(append: Boolean = false) {
        try {
            val minAgeValue = minAgeFilter.toIntOrNull()
            val maxAgeValue = maxAgeFilter.toIntOrNull()
            require(minAgeFilter.isBlank() || (minAgeValue != null && minAgeValue in 18..100)) {
                "Minimum age must be between 18 and 100."
            }
            require(maxAgeFilter.isBlank() || (maxAgeValue != null && maxAgeValue in 18..100)) {
                "Maximum age must be between 18 and 100."
            }
            require(minAgeValue == null || maxAgeValue == null || minAgeValue <= maxAgeValue) {
                "Minimum age cannot exceed maximum age."
            }
            val nextPage = SupabaseClientProvider.client.rpcWithParams(
                "discover_profiles",
                DiscoverParams(
                    viewerProfileId = profileId,
                    search = searchText.trim().takeIf { it.isNotEmpty() },
                    minAge = minAgeValue,
                    maxAge = maxAgeValue,
                    city = cityFilter.trim().takeIf { it.isNotEmpty() },
                    limit = DISCOVER_PAGE_SIZE,
                    offset = if (append) pageOffset else 0
                )
            ).decodeList<DiscoverProfile>()
            profiles = if (append) profiles + nextPage else nextPage
            if (!append) index = 0
            pageOffset = if (append) pageOffset + nextPage.size else nextPage.size
            hasMore = nextPage.size == DISCOVER_PAGE_SIZE
            message = when {
                profiles.isEmpty() -> "No profiles currently match your preferences."
                nextPage.isEmpty() -> "You've reached the end of the available profiles."
                else -> "Showing newest profiles that match both users' preferences."
            }
        } catch (error: Exception) {
            message = error.message ?: "Could not load profiles."
        }
    }

    LaunchedEffect(profileId) { loadProfiles() }
    val profile = profiles.getOrNull(index)
    LaunchedEffect(profile?.profileId, profile?.primaryPhotoPath) {
        signedPrimaryPhotoUrl = null
        val path = profile?.primaryPhotoPath
        if (!path.isNullOrBlank()) {
            try {
                signedPrimaryPhotoUrl = SupabaseClientProvider.client.storage["profile-photos"]
                    .createSignedUrl(path = path, expiresIn = 5.minutes)
            } catch (_: Exception) {
                signedPrimaryPhotoUrl = null
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Discover", style = MaterialTheme.typography.headlineSmall)
        TextButton(onClick = { showSwipeGuide = true }) {
            Text("How swiping works")
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.FilterList, contentDescription = "Filters")
                    Text("Filters", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
                    val activeFilters = listOf(searchText, minAgeFilter, maxAgeFilter, cityFilter).count { it.isNotBlank() }
                    if (activeFilters > 0) {
                        Text("$activeFilters active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { filtersExpanded = !filtersExpanded }) {
                        Text(if (filtersExpanded) "Hide" else "Show")
                    }
                }
                if (filtersExpanded) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it.take(100) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Name or keyword") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = minAgeFilter,
                            onValueChange = { minAgeFilter = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.weight(1f),
                            label = { Text("Min age") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = maxAgeFilter,
                            onValueChange = { maxAgeFilter = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.weight(1f),
                            label = { Text("Max age") },
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = cityFilter,
                        onValueChange = { cityFilter = it.take(100) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("City") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    loadProfiles()
                                    filtersExpanded = false
                                    busy = false
                                }
                            }
                        ) { Text("Apply filters") }
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                searchText = ""
                                minAgeFilter = ""
                                maxAgeFilter = ""
                                cityFilter = ""
                                scope.launch {
                                    busy = true
                                    loadProfiles()
                                    filtersExpanded = false
                                    busy = false
                                }
                            }
                        ) { Text("Clear") }
                    }
                    Text(
                        "Results respect Bhawsar eligibility, blocks and both profiles' preferences.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (showSwipeGuide) {
            AlertDialog(
                onDismissRequest = {
                    showSwipeGuide = false
                    context.getSharedPreferences("bhawsar_shadi_ui", 0).edit().putBoolean("swipe_guide_seen_$profileId", true).apply()
                },
                title = { Text("How to discover profiles") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Swipe left")
                            Text("Swipe LEFT — Not interested", modifier = Modifier.padding(start = 10.dp))
                        }
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(Icons.Filled.ArrowForward, contentDescription = "Swipe right")
                            Text("Swipe RIGHT — Interested", modifier = Modifier.padding(start = 10.dp))
                        }
                        Text("You can also use the Interested and Uninterested buttons. A match happens only when both people choose Interested.")
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSwipeGuide = false
                        context.getSharedPreferences("bhawsar_shadi_ui", 0).edit().putBoolean("swipe_guide_seen_$profileId", true).apply()
                    }) { Text("Got it") }
                }
            )
        }
        if (profile == null) {
            Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (profiles.isNotEmpty() && hasMore) "You've reviewed this batch."
                        else message
                    )
                    if (profiles.isNotEmpty() && hasMore) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    loadProfiles(append = true)
                                    busy = false
                                }
                            }
                        ) { Text("Load more profiles") }
                    }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                loadProfiles()
                                busy = false
                            }
                        }
                    ) { Text(if (profiles.isEmpty()) "Refresh" else "Refresh results") }
                }
            }
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(profile.profileId, busy) {
                        var horizontalDrag = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                horizontalDrag += dragAmount
                            },
                            onDragEnd = {
                                if (horizontalDrag > 100f) recordDecision("interested")
                                else if (horizontalDrag < -100f) recordDecision("uninterested")
                                horizontalDrag = 0f
                            },
                            onDragCancel = { horizontalDrag = 0f }
                        )
                    }
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    signedPrimaryPhotoUrl?.let { photoUrl ->
                        SupabasePhotoImage(
                            url = photoUrl,
                            modifier = Modifier.fillMaxWidth().height(260.dp)
                        )
                    }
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
                    onClick = { recordDecision("uninterested") }
                ) { Text("Uninterested") }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = { recordDecision("interested") }
                ) { Text("Interested") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = { reportDialog = true }
                ) { Text("Report") }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = { blockDialog = true }
                ) { Text("Block") }
            }
            if (blockDialog) {
                AlertDialog(
                    onDismissRequest = { if (!busy) blockDialog = false },
                    title = { Text("Block ${profile.displayName}?") },
                    text = { Text("This profile will be excluded from your discovery. Any active match between you will end and chat access will stop.") },
                    confirmButton = {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        SupabaseClientProvider.client.postgrest["blocks"].insert(
                                            CreateBlockRow(profileId, profile.profileId)
                                        )
                                        blockDialog = false
                                        message = "Profile blocked. Any active match has ended."
                                        loadProfiles()
                                    } catch (error: Exception) {
                                        message = error.message ?: "Could not block this profile."
                                    } finally { busy = false }
                                }
                            }
                        ) { Text(if (busy) "Blocking…" else "Block profile") }
                    },
                    dismissButton = {
                        TextButton(onClick = { blockDialog = false }, enabled = !busy) { Text("Cancel") }
                    }
                )
            }
            if (reportDialog) {
                AlertDialog(
                    onDismissRequest = { if (!busy) reportDialog = false },
                    title = { Text("Report ${profile.displayName}") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Choose the closest reason. Reports are sent to moderators.")
                            TextButton(onClick = { reportReasonMenu = true }) {
                                Text("Reason: " + when (reportReason) {
                                    "fake_profile" -> "Fake profile"
                                    "harassment" -> "Harassment"
                                    "inappropriate_photo" -> "Inappropriate photo"
                                    "spam" -> "Spam"
                                    "fraud" -> "Fraud"
                                    else -> "Other"
                                })
                            }
                            DropdownMenu(
                                expanded = reportReasonMenu,
                                onDismissRequest = { reportReasonMenu = false }
                            ) {
                                listOf(
                                    "fake_profile" to "Fake profile",
                                    "harassment" to "Harassment",
                                    "inappropriate_photo" to "Inappropriate photo",
                                    "spam" to "Spam",
                                    "fraud" to "Fraud",
                                    "other" to "Other"
                                ).forEach { (value, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = { reportReason = value; reportReasonMenu = false }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = reportDetails,
                                onValueChange = { reportDetails = it.take(2000) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Details (optional)") },
                                maxLines = 4
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        SupabaseClientProvider.client.postgrest["reports"].insert(
                                            CreateReportRow(
                                                profileId,
                                                profile.profileId,
                                                reportReason,
                                                reportDetails.trim().takeIf { it.isNotEmpty() }
                                            )
                                        )
                                        reportDialog = false
                                        reportDetails = ""
                                        reportReason = "other"
                                        message = "Report submitted to moderators."
                                    } catch (error: Exception) {
                                        message = error.message ?: "Could not submit report."
                                    } finally { busy = false }
                                }
                            }
                        ) { Text(if (busy) "Submitting…" else "Submit report") }
                    },
                    dismissButton = {
                        TextButton(onClick = { reportDialog = false }, enabled = !busy) { Text("Cancel") }
                    }
                )
            }
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
