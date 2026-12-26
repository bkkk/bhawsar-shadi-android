package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private enum class MainTab(val label: String) {
    DISCOVER("Discover"), DECISIONS("My decisions"), MATCHES("Matches"),
    CHATS("Chats"), PREFERENCES("Preferences"), PROFILE("Profile")
}

@Serializable
private data class MyProfileSummary(
    @SerialName("profile_id") val profileId: String,
    @SerialName("display_name") val displayName: String,
    val gender: String,
    val age: Int,
    @SerialName("profile_status") val profileStatus: String,
    val community: String? = null,
    val city: String? = null,
    @SerialName("profile_for") val profileFor: String = "self",
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    val hiddenFromDiscovery: Boolean = false
)

@Serializable
private data class ProfileVisibility(
    @SerialName("hidden_from_discovery") val hiddenFromDiscovery: Boolean
)

@Serializable
private data class SetProfileVisibilityArgs(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_hidden") val hidden: Boolean
)

@Composable
fun BhawsarApp() {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var signedIn by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<MyProfileSummary?>(null) }
    var managedProfiles by remember { mutableStateOf<List<MyProfileSummary>>(emptyList()) }
    var selectedProfileId by remember { mutableStateOf<String?>(null) }
    var addingProfile by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(MainTab.DISCOVER) }
    var editingProfile by remember { mutableStateOf(false) }
    var managingPhotos by remember { mutableStateOf(false) }
    var changingPassword by remember { mutableStateOf(false) }
    var conversationId by remember { mutableStateOf("") }
    var conversationName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    suspend fun refreshAccount() {
        loading = true
        try {
            val client = SupabaseClientProvider.client
            signedIn = client.auth.currentUserOrNull() != null
            if (signedIn) {
                val fetchedProfiles = client.postgrest.rpc("get_my_profiles").decodeList<MyProfileSummary>()
                val enrichedProfiles = fetchedProfiles.map { item ->
                    try {
                        val visibility = client.postgrest["profiles"].select {
                            filter { eq("id", item.profileId) }
                        }.decodeSingle<ProfileVisibility>()
                        item.copy(hiddenFromDiscovery = visibility.hiddenFromDiscovery)
                    } catch (_: Exception) {
                        item
                    }
                }
                managedProfiles = enrichedProfiles
                val chosen = enrichedProfiles.firstOrNull { it.profileId == selectedProfileId }
                    ?: enrichedProfiles.firstOrNull { it.profileStatus == "active" }
                    ?: enrichedProfiles.firstOrNull()
                profile = chosen
                selectedProfileId = chosen?.profileId
            } else {
                profile = null
                managedProfiles = emptyList()
                selectedProfileId = null
            }
        } catch (e: Exception) { message = e.message ?: "Could not connect to Supabase." }
        finally { loading = false }
    }

    LaunchedEffect(Unit) {
        refreshAccount()
        SupabaseClientProvider.client.auth.sessionStatus.collect { session ->
            when (session) {
                is SessionStatus.Authenticated -> refreshAccount()
                is SessionStatus.NotAuthenticated -> {
                    signedIn = false
                    profile = null
                    loading = false
                }
                else -> Unit
            }
        }
    }

    when {
        loading -> Text("Connecting to Bhawsar Shadi…", modifier = Modifier.padding(24.dp))
        !signedIn -> AuthScreen(onAuthenticated = { scope.launch { refreshAccount() } })
        profile == null -> ProfileSetupScreen(
            onCreated = { newProfileId ->
                selectedProfileId = newProfileId
                scope.launch { refreshAccount() }
            },
            onSignOut = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
        )
        profile!!.profileStatus == "draft" -> if (addingProfile) {
            ProfileSetupScreen(
                onCreated = { newProfileId ->
                    addingProfile = false
                    selectedProfileId = newProfileId
                    scope.launch { refreshAccount() }
                },
                onSignOut = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
            )
        } else {
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                ProfileSwitcher(managedProfiles, profile!!.profileId) { selected ->
                    selectedProfileId = selected.profileId
                    profile = selected
                }
                Text("Profile submitted", style = MaterialTheme.typography.headlineSmall)
                Text("Your profile is awaiting administrator review. Discovery starts after approval.")
                Text("Name: ${profile!!.displayName}")
                Text(message)
                Button(onClick = { addingProfile = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add another family profile")
                }
                AccountDeletionAction(onDeleted = {
                    signedIn = false
                    profile = null
                    managedProfiles = emptyList()
                    selectedProfileId = null
                })
                androidx.compose.material3.TextButton(
                    onClick = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
                ) { Text("Sign out") }
            }
        }
        profile!!.profileStatus != "active" -> if (addingProfile) {
            ProfileSetupScreen(
                onCreated = { newProfileId ->
                    addingProfile = false
                    selectedProfileId = newProfileId
                    scope.launch { refreshAccount() }
                },
                onSignOut = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
            )
        } else {
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                ProfileSwitcher(managedProfiles, profile!!.profileId) { selected ->
                    selectedProfileId = selected.profileId
                    profile = selected
                }
                Text("Profile unavailable", style = MaterialTheme.typography.headlineSmall)
                Text("Current status: ${profile!!.profileStatus}")
                Button(onClick = { addingProfile = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add another family profile")
                }
                AccountDeletionAction(onDeleted = {
                    signedIn = false
                    profile = null
                })
                androidx.compose.material3.TextButton(
                    onClick = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
                ) { Text("Sign out") }
            }
        }
        else -> {
            val current = profile!!
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                bottomBar = {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            MainTab.DISCOVER -> Icons.Filled.Explore
                                            MainTab.DECISIONS -> Icons.Filled.ThumbUp
                                            MainTab.MATCHES -> Icons.Filled.Favorite
                                            MainTab.CHATS -> Icons.Filled.ChatBubble
                                            MainTab.PREFERENCES -> Icons.Filled.Tune
                                            MainTab.PROFILE -> Icons.Filled.Person
                                        },
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        tab.label,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp
                                    )
                                }
                            )
                        }
                    }
                }
            ) { insets ->
                Column(Modifier.padding(insets)) {
                    ProfileSwitcher(managedProfiles, current.profileId) { selected ->
                        selectedProfileId = selected.profileId
                        profile = selected
                    }
                    when (selectedTab) {
                        MainTab.DISCOVER -> LiveDiscoverScreen(current.profileId)
                        MainTab.DECISIONS -> LiveDecisionsScreen(current.profileId)
                        MainTab.MATCHES -> LiveMatchesScreen(current.profileId) { id, name ->
                            conversationId = id; conversationName = name; selectedTab = MainTab.CHATS
                        }
                        MainTab.CHATS -> if (conversationId.isBlank()) {
                            LiveMatchesScreen(current.profileId, "Choose an active match to chat") { id, name ->
                                conversationId = id; conversationName = name
                            }
                        } else LiveChatScreen(current.profileId, conversationId, conversationName) {
                            selectedTab = MainTab.MATCHES
                        }
                        MainTab.PREFERENCES -> PartnerPreferencesScreen(current.profileId)
                        MainTab.PROFILE -> when {
                            addingProfile -> ProfileSetupScreen(
                                onCreated = { newProfileId ->
                                    addingProfile = false
                                    selectedProfileId = newProfileId
                                    scope.launch { refreshAccount() }
                                },
                                onSignOut = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
                            )
                            changingPassword -> ChangePasswordScreen(
                                onSaved = {
                                    changingPassword = false
                                    message = "Your password has been updated."
                                    scope.launch { refreshAccount() }
                                },
                                onCancel = { changingPassword = false }
                            )
                            editingProfile -> ProfileEditorScreen(
                                profileId = current.profileId,
                                onSaved = {
                                    editingProfile = false
                                    scope.launch { refreshAccount() }
                                },
                                onCancel = { editingProfile = false }
                            )
                            managingPhotos -> ProfilePhotosScreen(
                                profileId = current.profileId,
                                onBack = { managingPhotos = false }
                            )
                            else -> Column(Modifier.padding(20.dp)) {
                                Text(current.displayName, style = MaterialTheme.typography.headlineSmall)
                                Text("Profile for: ${current.profileFor}")
                                Button(
                                    onClick = { addingProfile = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Add another family profile") }
                                Text("Age: ${current.age}")
                                Text("Community: ${current.community ?: "Not set"}")
                                Text("City: ${current.city ?: "Not set"}")
                                Text("Status: ${current.profileStatus}")
                                Button(
                                    onClick = { editingProfile = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Edit profile") }
                                Button(
                                    onClick = { managingPhotos = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Manage photos") }
                                Button(
                                    onClick = { changingPassword = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Change password") }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                SupabaseClientProvider.client.rpcWithParams(
                                                    "set_my_profile_discovery_visibility",
                                                    SetProfileVisibilityArgs(current.profileId, !current.hiddenFromDiscovery)
                                                )
                                                message = if (current.hiddenFromDiscovery) {
                                                    "Your profile is visible in discovery again."
                                                } else {
                                                    "Your profile is hidden from discovery. You can still use the app."
                                                }
                                                refreshAccount()
                                            } catch (error: Exception) {
                                                message = error.message ?: "Could not change discovery visibility."
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (current.hiddenFromDiscovery) "Show my profile in discovery" else "Hide my profile")
                                }
                                Text(
                                    if (current.hiddenFromDiscovery) "Your profile is hidden from other members, but your account and chats remain available."
                                    else "Your profile is currently eligible to appear in discovery.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(message, style = MaterialTheme.typography.bodySmall)
                                androidx.compose.material3.TextButton(onClick = {
                                    scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() }
                                }) { Text("Sign out") }
                                AccountDeletionAction(onDeleted = {
                                    signedIn = false
                                    profile = null
                                    managedProfiles = emptyList()
                                    selectedProfileId = null
                                    message = "Your account has been deleted."
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun ProfileSwitcher(
    profiles: List<MyProfileSummary>,
    selectedProfileId: String,
    onSelect: (MyProfileSummary) -> Unit
) {
    if (profiles.size < 2) return
    var expanded by remember { mutableStateOf(false) }
    val selected = profiles.firstOrNull { it.profileId == selectedProfileId } ?: return
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        androidx.compose.material3.TextButton(onClick = { expanded = true }) {
            Text("Managing: ${selected.displayName} · ${selected.profileFor}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            profiles.forEach { item ->
                DropdownMenuItem(
                    text = { Text("${item.displayName} · ${item.profileFor} · ${item.profileStatus}") },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    }
                )
            }
        }
    }
}
