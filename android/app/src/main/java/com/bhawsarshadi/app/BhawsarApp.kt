package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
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
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
    @SerialName("is_verified") val isVerified: Boolean = false,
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
    var selectedTab by remember { mutableStateOf(MainTab.DISCOVER) }
    var editingProfile by remember { mutableStateOf(false) }
    var managingPhotos by remember { mutableStateOf(false) }
    var confirmDeleteAccount by remember { mutableStateOf(false) }
    var deletionConfirmation by remember { mutableStateOf("") }
    var deletingAccount by remember { mutableStateOf(false) }
    var conversationId by remember { mutableStateOf("") }
    var conversationName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    suspend fun refreshAccount() {
        loading = true
        try {
            val client = SupabaseClientProvider.client
            signedIn = client.auth.currentUserOrNull() != null
            if (signedIn) {
                val profiles = client.postgrest.rpc("get_my_profiles").decodeList<MyProfileSummary>()
                val first = profiles.firstOrNull()
                profile = if (first == null) {
                    null
                } else {
                    val visibility = client.postgrest["profiles"].select {
                        filter { eq("id", first.profileId) }
                    }.decodeSingle<ProfileVisibility>()
                    first.copy(hiddenFromDiscovery = visibility.hiddenFromDiscovery)
                }
            } else profile = null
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
            onCreated = { scope.launch { refreshAccount() } },
            onSignOut = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
        )
        profile!!.profileStatus == "draft" -> {
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                Text("Profile submitted", style = MaterialTheme.typography.headlineSmall)
                Text("Your profile is awaiting administrator review. Discovery starts after approval.")
                Text("Name: ${profile!!.displayName}")
                Text(message)
                androidx.compose.material3.TextButton(
                    onClick = { scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() } }
                ) { Text("Sign out") }
            }
        }
        profile!!.profileStatus != "active" -> {
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                Text("Profile unavailable", style = MaterialTheme.typography.headlineSmall)
                Text("Current status: ${profile!!.profileStatus}")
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
                                icon = { Text(tab.label.take(1)) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            ) { insets ->
                Column(Modifier.padding(insets)) {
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
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        deletionConfirmation = ""
                                        confirmDeleteAccount = true
                                    }
                                ) { Text("Delete account", color = MaterialTheme.colorScheme.error) }
                                if (confirmDeleteAccount) {
                                    AlertDialog(
                                        onDismissRequest = {
                                            if (!deletingAccount) confirmDeleteAccount = false
                                        },
                                        title = { Text("Permanently delete your account?") },
                                        text = {
                                            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    "This permanently deletes your login, all profiles managed by this account, " +
                                                        "matches, chats, decisions and profile photo records. The server will also remove private photos. " +
                                                        "This cannot be undone."
                                                )
                                                Text("Type DELETE to confirm.")
                                                OutlinedTextField(
                                                    value = deletionConfirmation,
                                                    onValueChange = { deletionConfirmation = it.take(10) },
                                                    label = { Text("Confirmation") },
                                                    singleLine = true,
                                                    enabled = !deletingAccount
                                                )
                                            }
                                        },
                                        confirmButton = {
                                            Button(
                                                enabled = !deletingAccount && deletionConfirmation == "DELETE",
                                                onClick = {
                                                    scope.launch {
                                                        deletingAccount = true
                                                        try {
                                                            SupabaseClientProvider.client.functions.invoke(
                                                                function = "delete-account",
                                                                body = buildJsonObject {
                                                                    put("confirmation", "DELETE")
                                                                }
                                                            )
                                                            confirmDeleteAccount = false
                                                            SupabaseClientProvider.client.auth.signOut()
                                                            signedIn = false
                                                            profile = null
                                                            message = "Your account has been deleted."
                                                        } catch (error: Exception) {
                                                            message = error.message ?: "Account deletion failed. Your session is still active."
                                                        } finally {
                                                            deletingAccount = false
                                                            deletionConfirmation = ""
                                                        }
                                                    }
                                                }
                                            ) { Text(if (deletingAccount) "Deleting…" else "Delete permanently") }
                                        },
                                        dismissButton = {
                                            androidx.compose.material3.TextButton(
                                                enabled = !deletingAccount,
                                                onClick = { confirmDeleteAccount = false }
                                            ) { Text("Cancel") }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
