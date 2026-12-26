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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
private data class EditableProfile(
    @SerialName("profile_id") val profileId: String,
    @SerialName("display_name") val displayName: String,
    val gender: String,
    val age: Int,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    @SerialName("height_cm") val heightCm: Int? = null,
    @SerialName("marital_status") val maritalStatus: String? = null,
    @SerialName("sub_community") val subCommunity: String? = null,
    @SerialName("mother_tongue") val motherTongue: String? = null,
    val city: String? = null,
    val state: String? = null,
    @SerialName("native_place") val nativePlace: String? = null,
    @SerialName("education_level") val educationLevel: String? = null,
    @SerialName("education_detail") val educationDetail: String? = null,
    val occupation: String? = null,
    @SerialName("income_range") val incomeRange: String? = null,
    val about: String? = null,
    @SerialName("family_summary") val familySummary: String? = null
)

@Serializable
private data class UpdateMyProfileArgs(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_display_name") val displayName: String,
    @SerialName("p_gender") val gender: String,
    @SerialName("p_date_of_birth") val dateOfBirth: String,
    @SerialName("p_height_cm") val heightCm: Int?,
    @SerialName("p_marital_status") val maritalStatus: String?,
    @SerialName("p_sub_community") val subCommunity: String?,
    @SerialName("p_mother_tongue") val motherTongue: String?,
    @SerialName("p_city") val city: String?,
    @SerialName("p_state") val state: String?,
    @SerialName("p_native_place") val nativePlace: String?,
    @SerialName("p_education_level") val educationLevel: String?,
    @SerialName("p_education_detail") val educationDetail: String?,
    @SerialName("p_occupation") val occupation: String?,
    @SerialName("p_income_range") val incomeRange: String?,
    @SerialName("p_about") val about: String?,
    @SerialName("p_family_summary") val familySummary: String?
)

@Composable
internal fun ProfileEditorScreen(
    profileId: String,
    onSaved: () -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var displayName by remember(profileId) { mutableStateOf("") }
    var gender by remember(profileId) { mutableStateOf("woman") }
    var genderMenu by remember { mutableStateOf(false) }
    var dateOfBirth by remember(profileId) { mutableStateOf<LocalDate?>(null) }
    var height by remember(profileId) { mutableStateOf("") }
    var maritalStatus by remember(profileId) { mutableStateOf("") }
    var subCommunity by remember(profileId) { mutableStateOf("") }
    var motherTongue by remember(profileId) { mutableStateOf("") }
    var city by remember(profileId) { mutableStateOf("") }
    var state by remember(profileId) { mutableStateOf("") }
    var nativePlace by remember(profileId) { mutableStateOf("") }
    var educationLevel by remember(profileId) { mutableStateOf("") }
    var educationDetail by remember(profileId) { mutableStateOf("") }
    var occupation by remember(profileId) { mutableStateOf("") }
    var incomeRange by remember(profileId) { mutableStateOf("") }
    var about by remember(profileId) { mutableStateOf("") }
    var familySummary by remember(profileId) { mutableStateOf("") }
    var loading by remember(profileId) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember(profileId) { mutableStateOf("Your community remains Bhawsar. Profile approval and verification are controlled by moderators.") }

    suspend fun loadProfile() {
        loading = true
        try {
            val saved = SupabaseClientProvider.client.postgrest.rpc("get_my_profiles")
                .decodeList<EditableProfile>()
                .firstOrNull { it.profileId == profileId }
                ?: error("Profile not found.")
            displayName = saved.displayName
            gender = saved.gender
            dateOfBirth = saved.dateOfBirth?.let(LocalDate::parse)
            height = saved.heightCm?.toString().orEmpty()
            maritalStatus = saved.maritalStatus.orEmpty()
            subCommunity = saved.subCommunity.orEmpty()
            motherTongue = saved.motherTongue.orEmpty()
            city = saved.city.orEmpty()
            state = saved.state.orEmpty()
            nativePlace = saved.nativePlace.orEmpty()
            educationLevel = saved.educationLevel.orEmpty()
            educationDetail = saved.educationDetail.orEmpty()
            occupation = saved.occupation.orEmpty()
            incomeRange = saved.incomeRange.orEmpty()
            about = saved.about.orEmpty()
            familySummary = saved.familySummary.orEmpty()
            message = "Edit your public profile details. Private contact details are not shown here."
        } catch (error: Exception) {
            message = error.message ?: "Could not load your profile."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(profileId) { loadProfile() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Edit profile", style = MaterialTheme.typography.headlineSmall)
        Text("Community is fixed to Bhawsar. Account ownership, approval and verification cannot be edited here.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Basic details", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(displayName, { displayName = it.take(120) }, modifier = Modifier.fillMaxWidth(), label = { Text("Full name") }, singleLine = true)
                Column {
                    TextButton(onClick = { genderMenu = true }, enabled = !loading && !busy) { Text("Gender: $gender") }
                    DropdownMenu(expanded = genderMenu, onDismissRequest = { genderMenu = false }) {
                        listOf("woman" to "Woman", "man" to "Man", "non_binary" to "Non-binary", "prefer_not_to_say" to "Prefer not to say")
                            .forEach { (value, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { gender = value; genderMenu = false })
                            }
                    }
                }
                DateOfBirthField(
                    dateOfBirth = dateOfBirth,
                    onDateSelected = { dateOfBirth = it },
                    enabled = !loading && !busy
                )
                OutlinedTextField(height, { height = it.filter(Char::isDigit).take(3) }, modifier = Modifier.fillMaxWidth(), label = { Text("Height in cm") }, singleLine = true)
                OutlinedTextField(maritalStatus, { maritalStatus = it.take(40) }, modifier = Modifier.fillMaxWidth(), label = { Text("Marital status") }, singleLine = true)
                OutlinedTextField(subCommunity, { subCommunity = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Sub-community") }, singleLine = true)
                OutlinedTextField(motherTongue, { motherTongue = it.take(80) }, modifier = Modifier.fillMaxWidth(), label = { Text("Mother tongue") }, singleLine = true)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Location", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(city, { city = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Current city") }, singleLine = true)
                OutlinedTextField(state, { state = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("State") }, singleLine = true)
                OutlinedTextField(nativePlace, { nativePlace = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Native place") }, singleLine = true)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Education and work", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(educationLevel, { educationLevel = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Education level") }, singleLine = true)
                OutlinedTextField(educationDetail, { educationDetail = it.take(200) }, modifier = Modifier.fillMaxWidth(), label = { Text("Education details") }, singleLine = true)
                OutlinedTextField(occupation, { occupation = it.take(120) }, modifier = Modifier.fillMaxWidth(), label = { Text("Occupation") }, singleLine = true)
                OutlinedTextField(incomeRange, { incomeRange = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Income range") }, singleLine = true)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("About and family", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(about, { about = it.take(2000) }, modifier = Modifier.fillMaxWidth(), label = { Text("About") }, minLines = 3)
                OutlinedTextField(familySummary, { familySummary = it.take(1500) }, modifier = Modifier.fillMaxWidth(), label = { Text("Family summary") }, minLines = 3)
            }
        }
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val dob = requireNotNull(dateOfBirth) { "Select the profile owner's date of birth." }
                        require(!dob.isAfter(LocalDate.now())) { "Date of birth cannot be in the future." }
                        val ageValue = ageFromDob(dob)
                        val heightValue = height.toIntOrNull()
                        require(displayName.trim().length in 2..120) { "Enter a name between 2 and 120 characters." }
                        require(ageValue in 18..100) { "Profiles are for adults aged 18 to 100." }
                        require(height.isBlank() || (heightValue != null && heightValue in 120..230)) { "Height must be between 120 and 230 cm." }
                        val args = UpdateMyProfileArgs(
                            profileId, displayName.trim(), gender, dob.toString(), heightValue,
                            maritalStatus, subCommunity, motherTongue, city, state, nativePlace,
                            educationLevel, educationDetail, occupation, incomeRange, about, familySummary
                        )
                        SupabaseClientProvider.client.rpcWithParams("update_my_profile", args)
                        message = "Profile saved."
                        onSaved()
                    } catch (error: Exception) {
                        message = error.message ?: "Could not save profile."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !loading && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Saving…" else "Save profile") }
        TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
