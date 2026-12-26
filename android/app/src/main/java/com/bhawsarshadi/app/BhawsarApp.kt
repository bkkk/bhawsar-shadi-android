package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private enum class MainTab(val label: String) {
    DISCOVER("Discover"),
    DECISIONS("My decisions"),
    MATCHES("Matches"),
    CHATS("Chats"),
    PROFILE("Profile")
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
    var message by remember { mutableStateOf("") }

    suspend fun refreshAccount() {
        loading = true
        try {
            val client = SupabaseClientProvider.client
            signedIn = client.auth.currentUserOrNull() != null
            if (signedIn) {
                val profiles = client.postgrest.rpc("get_my_profiles").decodeList<MyProfileSummary>()
                profile = profiles.firstOrNull()
            } else {
                profile = null
            }
        } catch (error: Exception) {
            message = error.message ?: "Could not connect to Supabase."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { refreshAccount() }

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
                Text("Your profile is awaiting administrator review. Discovery becomes available after approval.")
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
            val currentProfile = profile!!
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
            ) { innerPadding ->
                Column(modifier = Modifier.padding(innerPadding)) {
                    when (selectedTab) {
                        MainTab.DISCOVER -> LiveDiscoverScreen(currentProfile.profileId)
                        MainTab.DECISIONS -> PlaceholderScreen("Your own decisions will appear here. One-sided likes are private.")
                        MainTab.MATCHES -> PlaceholderScreen("Active reciprocal matches will appear here.")
                        MainTab.CHATS -> PlaceholderScreen("Chat is enabled only for active mutual matches.")
                        MainTab.PROFILE -> Column(Modifier.padding(20.dp)) {
                            Text(currentProfile.displayName, style = MaterialTheme.typography.headlineSmall)
                            Text("Age: ${currentProfile.age}")
                            Text("Community: ${currentProfile.community ?: "Not set"}")
                            Text("City: ${currentProfile.city ?: "Not set"}")
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    scope.launch {
                                        SupabaseClientProvider.client.auth.signOut()
                                        refreshAccount()
                                    }
                                }
                            ) { Text("Sign out") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaceholderScreen(message: String) {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Text(message)
    }
}
