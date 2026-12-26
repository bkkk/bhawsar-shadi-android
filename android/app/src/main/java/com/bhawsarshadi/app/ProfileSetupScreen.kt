package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import java.time.LocalDate

@Serializable
private data class CreateMyProfileParams(
    @SerialName("p_display_name") val displayName: String,
    @SerialName("p_gender") val gender: String,
    @SerialName("p_date_of_birth") val dateOfBirth: String,
    @SerialName("p_height_cm") val heightCm: Int?,
    @SerialName("p_community") val community: String,
    @SerialName("p_city") val city: String?,
    @SerialName("p_state") val state: String?,
    @SerialName("p_profile_for") val profileFor: String,
    @SerialName("p_family_member_consent") val familyMemberConsent: Boolean
)

@Composable
internal fun ProfileSetupScreen(
    onCreated: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf("") }
    var profileFor by remember { mutableStateOf("self") }
    var profileForMenu by remember { mutableStateOf(false) }
    var familyMemberConsent by remember { mutableStateOf(false) }
    var gender by remember { mutableStateOf("woman") }
    var genderMenu by remember { mutableStateOf(false) }
    var dateOfBirth by remember { mutableStateOf<LocalDate?>(null) }
    var height by remember { mutableStateOf("") }
    var community by remember { mutableStateOf("Bhawsar") }
    var city by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("Maharashtra") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Verify your account with Google or email first. Eligible adult Bhawsar profiles become active automatically after submission.") }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Create your matrimonial profile", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(displayName, { displayName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Full name") }, singleLine = true)
        Column {
            TextButton(onClick = { profileForMenu = true }) { Text("Profile created for: $profileFor") }
            DropdownMenu(expanded = profileForMenu, onDismissRequest = { profileForMenu = false }) {
                listOf("self", "son", "daughter", "brother", "sister", "relative").forEach { value ->
                    DropdownMenuItem(text = { Text(value) }, onClick = {
                        profileFor = value
                        profileForMenu = false
                        if (value == "self") familyMemberConsent = false
                    })
                }
            }
        }
        if (profileFor != "self") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = familyMemberConsent,
                    onCheckedChange = { familyMemberConsent = it },
                    enabled = !busy
                )
                Text(
                    "I am authorized to create this profile for an adult family member and have their permission."
                )
            }
        }
        Column {
            TextButton(onClick = { genderMenu = true }) { Text("Gender: $gender") }
            DropdownMenu(expanded = genderMenu, onDismissRequest = { genderMenu = false }) {
                listOf("woman", "man", "non_binary", "prefer_not_to_say").forEach { value ->
                    DropdownMenuItem(text = { Text(value) }, onClick = { gender = value; genderMenu = false })
                }
            }
        }
        DateOfBirthField(
            dateOfBirth = dateOfBirth,
            onDateSelected = { dateOfBirth = it },
            enabled = !busy
        )
        OutlinedTextField(height, { height = it.filter(Char::isDigit).take(3) }, modifier = Modifier.fillMaxWidth(), label = { Text("Height in cm (optional)") }, singleLine = true)
        OutlinedTextField(community, { community = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Community") }, singleLine = true)
        OutlinedTextField(city, { city = it }, modifier = Modifier.fillMaxWidth(), label = { Text("City") }, singleLine = true)
        OutlinedTextField(state, { state = it }, modifier = Modifier.fillMaxWidth(), label = { Text("State") }, singleLine = true)
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val dob = requireNotNull(dateOfBirth) { "Select the profile owner's date of birth." }
                        require(!dob.isAfter(LocalDate.now())) { "Date of birth cannot be in the future." }
                        val parsedAge = ageFromDob(dob)
                        require(parsedAge in 18..100) { "Profiles are for adults aged 18 to 100." }
                        val parsedHeight = height.toIntOrNull()
                        require(parsedHeight == null || parsedHeight in 120..230) { "Enter a height between 120 and 230 cm." }
                        require(displayName.trim().length >= 2) { "Enter your full name." }
                        require(profileFor == "self" || familyMemberConsent) {
                            "Confirm that the adult family member has given permission."
                        }
                        val newProfileId = SupabaseClientProvider.client.rpcWithParams(
                            "create_my_profile",
                            CreateMyProfileParams(
                                displayName = displayName.trim(),
                                gender = gender,
                                dateOfBirth = dob.toString(),
                                heightCm = parsedHeight,
                                community = community.trim().ifBlank { "Bhawsar" },
                                city = city.trim().ifBlank { null },
                                state = state.trim().ifBlank { null },
                                profileFor = profileFor,
                                familyMemberConsent = familyMemberConsent
                            )
                        ).decodeAs<String>()
                        message = "Profile created successfully. Opening Discover…"
                        onCreated(newProfileId)
                    } catch (error: Exception) {
                        message = error.message ?: "Could not create profile."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && displayName.trim().length >= 2 && dateOfBirth != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (busy) "Saving…" else "Submit profile")
        }
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AccountDeletionAction(onDeleted = {})
        TextButton(onClick = onSignOut) { Text("Sign out") }
    }
}
