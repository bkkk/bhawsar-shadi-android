package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

private enum class MainTab(val label: String) {
    DISCOVER("Discover"),
    DECISIONS("My decisions"),
    MATCHES("Matches"),
    CHATS("Chats"),
    PROFILE("Profile")
}

@Composable
fun BhawsarApp() {
    var selectedTab by remember { mutableStateOf(MainTab.DISCOVER) }
    val decisions = remember { mutableStateListOf<SwipeDecisionRecord>() }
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
                MainTab.DISCOVER -> DiscoverScreen(
                    decisions = decisions,
                    onDecision = { record ->
                        val index = decisions.indexOfFirst { it.profileId == record.profileId }
                        if (index >= 0) decisions[index] = record else decisions.add(record)
                    }
                )
                MainTab.DECISIONS -> DecisionsScreen(
                    decisions = decisions,
                    onChangeDecision = { changed ->
                        val index = decisions.indexOfFirst { it.profileId == changed.profileId }
                        if (index >= 0) decisions[index] = changed
                    }
                )
                MainTab.MATCHES -> PlaceholderScreen("Mutual matches appear here")
                MainTab.CHATS -> PlaceholderScreen("Chat opens only for active mutual matches")
                MainTab.PROFILE -> PlaceholderScreen("Create and manage your matrimonial profile")
            }
        }
    }
}
