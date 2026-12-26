package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
    @SerialName("is_verified") val isVerified: Boolean = false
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
                profile = profiles.firstOrNull()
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
                                androidx.compose.material3.TextButton(onClick = {
                                    scope.launch { SupabaseClientProvider.client.auth.signOut(); refreshAccount() }
                                }) { Text("Sign out") }
                            }
                        }
                    }
                }
            }
        }
    }
}
