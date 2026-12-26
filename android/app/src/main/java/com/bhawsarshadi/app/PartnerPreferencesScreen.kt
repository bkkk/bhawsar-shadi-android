package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class StoredPartnerPreferences(
    @SerialName("min_age") val minAge: Int? = null,
    @SerialName("max_age") val maxAge: Int? = null,
    @SerialName("min_height_cm") val minHeightCm: Int? = null,
    @SerialName("max_height_cm") val maxHeightCm: Int? = null,
    @SerialName("preferred_genders") val preferredGenders: List<String> = emptyList()
)

@Serializable
private data class SavePartnerPreferencesArgs(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_min_age") val minAge: Int?,
    @SerialName("p_max_age") val maxAge: Int?,
    @SerialName("p_min_height_cm") val minHeightCm: Int?,
    @SerialName("p_max_height_cm") val maxHeightCm: Int?,
    @SerialName("p_preferred_genders") val preferredGenders: List<String>
)

@Composable
internal fun PartnerPreferencesScreen(profileId: String) {
    val scope = rememberCoroutineScope()
    var minAge by remember(profileId) { mutableStateOf("") }
    var maxAge by remember(profileId) { mutableStateOf("") }
    var minHeight by remember(profileId) { mutableStateOf("") }
    var maxHeight by remember(profileId) { mutableStateOf("") }
    var preferredGenders by remember(profileId) { mutableStateOf(setOf<String>()) }
    var loading by remember(profileId) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember(profileId) {
        mutableStateOf("Set your preferred age, height and gender. Matching checks both profiles' preferences.")
    }

    suspend fun loadPreferences() {
        loading = true
        try {
            val saved = SupabaseClientProvider.client.postgrest["partner_preferences"].select {
                filter { eq("profile_id", profileId) }
            }.decodeList<StoredPartnerPreferences>().firstOrNull()
            minAge = saved?.minAge?.toString().orEmpty()
            maxAge = saved?.maxAge?.toString().orEmpty()
            minHeight = saved?.minHeightCm?.toString().orEmpty()
            maxHeight = saved?.maxHeightCm?.toString().orEmpty()
            preferredGenders = saved?.preferredGenders?.toSet().orEmpty()
            message = if (saved == null) {
                "No preferences saved yet. Empty fields mean no limit."
            } else {
                "Your saved preferences are loaded. Discovery applies two-way compatibility."
            }
        } catch (error: Exception) {
            message = error.message ?: "Could not load preferences."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(profileId) { loadPreferences() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Partner preferences", style = MaterialTheme.typography.headlineSmall)
        Text(
            "A profile appears only when it fits your preferences and your profile fits theirs. " +
                "Leave a field empty to keep it unrestricted.",
            style = MaterialTheme.typography.bodyMedium
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Age range", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = minAge,
                    onValueChange = { minAge = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Minimum age") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = maxAge,
                    onValueChange = { maxAge = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Maximum age") },
                    singleLine = true
                )
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Height range", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = minHeight,
                    onValueChange = { minHeight = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Minimum height (cm)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = maxHeight,
                    onValueChange = { maxHeight = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Maximum height (cm)") },
                    singleLine = true
                )
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Preferred gender", style = MaterialTheme.typography.titleMedium)
                Text("Select none to allow any gender.")
                listOf(
                    "woman" to "Woman",
                    "man" to "Man",
                    "non_binary" to "Non-binary",
                    "prefer_not_to_say" to "Prefer not to say"
                ).forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = value in preferredGenders,
                            onCheckedChange = { checked ->
                                preferredGenders = if (checked) preferredGenders + value else preferredGenders - value
                            }
                        )
                        Text(label)
                    }
                }
            }
        }
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val minAgeValue = minAge.toIntOrNull()
                        val maxAgeValue = maxAge.toIntOrNull()
                        val minHeightValue = minHeight.toIntOrNull()
                        val maxHeightValue = maxHeight.toIntOrNull()
                        require(minAge.isBlank() || (minAgeValue != null && minAgeValue in 18..100)) { "Minimum age must be 18–100." }
                        require(maxAge.isBlank() || (maxAgeValue != null && maxAgeValue in 18..100)) { "Maximum age must be 18–100." }
                        require(minAgeValue == null || maxAgeValue == null || minAgeValue <= maxAgeValue) {
                            "Minimum age cannot exceed maximum age."
                        }
                        require(minHeight.isBlank() || (minHeightValue != null && minHeightValue in 120..230)) { "Minimum height must be 120–230 cm." }
                        require(maxHeight.isBlank() || (maxHeightValue != null && maxHeightValue in 120..230)) { "Maximum height must be 120–230 cm." }
                        require(minHeightValue == null || maxHeightValue == null || minHeightValue <= maxHeightValue) {
                            "Minimum height cannot exceed maximum height."
                        }

                        SupabaseClientProvider.client.rpcWithParams(
                            "save_partner_preferences",
                            SavePartnerPreferencesArgs(
                                profileId = profileId,
                                minAge = minAgeValue,
                                maxAge = maxAgeValue,
                                minHeightCm = minHeightValue,
                                maxHeightCm = maxHeightValue,
                                preferredGenders = preferredGenders.sorted()
                            )
                        )
                        message = "Preferences saved. New discovery results will use two-way matching."
                    } catch (error: Exception) {
                        message = error.message ?: "Could not save preferences."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !loading && !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (busy) "Saving…" else "Save preferences")
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
