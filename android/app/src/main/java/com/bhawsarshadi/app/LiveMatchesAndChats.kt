package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class ProfileIdArgs(@SerialName("p_profile_id") val profileId: String)

@Serializable
private data class MatchItem(
    @SerialName("match_id") val matchId: String,
    @SerialName("other_profile_id") val otherProfileId: String,
    @SerialName("other_display_name") val otherName: String,
    @SerialName("other_age") val otherAge: Int? = null,
    @SerialName("other_city") val otherCity: String? = null,
    @SerialName("other_community") val otherCommunity: String? = null,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("match_status") val matchStatus: String,
    @SerialName("matched_at") val matchedAt: String,
    @SerialName("ended_at") val endedAt: String? = null
)

@Serializable
private data class SwipeItem(
    @SerialName("target_profile_id") val targetProfileId: String,
    @SerialName("target_display_name") val targetName: String,
    @SerialName("target_age") val targetAge: Int? = null,
    @SerialName("target_community") val targetCommunity: String? = null,
    @SerialName("target_city") val targetCity: String? = null,
    val decision: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("active_match_id") val activeMatchId: String? = null,
    @SerialName("match_status") val matchStatus: String? = null
)

@Serializable
private data class SwipeArgs(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_target_profile_id") val targetProfileId: String,
    @SerialName("p_decision") val decision: String
)

@Serializable
private data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_profile_id") val senderProfileId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null
)

@Serializable
private data class SendMessageArgs(
    @SerialName("p_profile_id") val profileId: String,
    @SerialName("p_conversation_id") val conversationId: String,
    @SerialName("p_body") val body: String
)

@Composable
internal fun LiveDecisionsScreen(profileId: String) {
    val scope = rememberCoroutineScope()
    var items by remember(profileId) { mutableStateOf<List<SwipeItem>>(emptyList()) }
    var info by remember(profileId) { mutableStateOf("Loading your decisions…") }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        try {
            items = SupabaseClientProvider.client.rpcWithParams(
                "get_my_swipes", ProfileIdArgs(profileId)
            ).decodeList<SwipeItem>()
            info = if (items.isEmpty()) "You have not made any decisions yet." else
                "Only decisions made by your profile are shown. Incoming likes are private."
        } catch (e: Exception) { info = e.message ?: "Could not load decisions." }
    }
    LaunchedEffect(profileId) { load() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("My decisions", style = MaterialTheme.typography.headlineSmall)
        Text("One-sided Interested decisions remain private. You can change a decision at any time.")
        OutlinedButton(onClick = { scope.launch { load() } }, enabled = !busy) { Text("Refresh") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.targetProfileId }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.targetName, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(item.targetAge?.let { "Age $it" }, item.targetCommunity, item.targetCity).joinToString(" • "))
                            Text(if (item.decision == "interested") "Interested" else "Uninterested")
                            if (item.matchStatus == "active") Text("Active mutual match", color = MaterialTheme.colorScheme.primary)
                        }
                        OutlinedButton(enabled = !busy, onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val next = if (item.decision == "interested") "uninterested" else "interested"
                                    SupabaseClientProvider.client.rpcWithParams("record_swipe", SwipeArgs(profileId, item.targetProfileId, next))
                                    load()
                                } catch (e: Exception) { info = e.message ?: "Could not update decision." }
                                finally { busy = false }
                            }
                        }) { Text(if (item.decision == "interested") "Withdraw" else "Like") }
                    }
                }
            }
        }
        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LiveMatchesScreen(
    profileId: String,
    title: String = "Your matches",
    onOpenChat: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var matches by remember(profileId) { mutableStateOf<List<MatchItem>>(emptyList()) }
    var info by remember(profileId) { mutableStateOf("Loading matches…") }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        try {
            matches = SupabaseClientProvider.client.rpcWithParams(
                "get_my_matches", ProfileIdArgs(profileId)
            ).decodeList<MatchItem>().filter { it.matchStatus == "active" }
            info = if (matches.isEmpty()) "No active mutual matches yet. A match is created only when both people choose Interested."
            else "${matches.size} active mutual match(es)."
        } catch (e: Exception) { info = e.message ?: "Could not load matches." }
    }
    LaunchedEffect(profileId) { load() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        OutlinedButton(onClick = { scope.launch { load() } }, enabled = !busy) { Text("Refresh") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(matches, key = { it.matchId }) { match ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(match.otherName, style = MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull(match.otherAge?.let { "Age $it" }, match.otherCommunity, match.otherCity).joinToString(" • "))
                        Button(onClick = { onOpenChat(match.conversationId, match.otherName) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Open chat")
                        }
                    }
                }
            }
        }
        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LiveChatScreen(profileId: String, conversationId: String, otherName: String, onBackToMatches: () -> Unit) {
    val scope = rememberCoroutineScope()
    var messages by remember(conversationId) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var draft by remember(conversationId) { mutableStateOf("") }
    var info by remember(conversationId) { mutableStateOf("Loading messages…") }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        try {
            messages = SupabaseClientProvider.client.postgrest["messages"].select {
                filter { eq("conversation_id", conversationId) }
            }.decodeList<ChatMessage>().sortedBy { it.createdAt }
            info = if (messages.isEmpty()) "No messages yet. Say hello." else
                "Messages are visible only while this mutual match is active."
        } catch (e: Exception) {
            messages = emptyList()
            info = e.message ?: "Conversation unavailable. The match may have ended."
        }
    }
    LaunchedEffect(conversationId) {
        load()
        val client = SupabaseClientProvider.client
        val channel = client.channel("chat-$conversationId")
        val changes = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"
            filter = "conversation_id=eq.$conversationId"
        }
        try {
            channel.subscribe()
            changes.collect {
                load()
            }
        } catch (error: Exception) {
            info = "Live updates unavailable. Use Refresh messages. " +
                (error.message ?: "")
        } finally {
            try { client.realtime.removeChannel(channel) } catch (_: Exception) { }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(otherName, style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = onBackToMatches) { Text("Matches") }
        }
        OutlinedButton(onClick = { scope.launch { load() } }, enabled = !busy) { Text("Refresh messages") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(if (item.senderProfileId == profileId) "You" else otherName,
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(item.body)
                        Text(item.createdAt, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        OutlinedTextField(value = draft, onValueChange = { draft = it.take(4000) },
            modifier = Modifier.fillMaxWidth(), label = { Text("Message") }, maxLines = 4)
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && draft.trim().isNotEmpty(),
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        SupabaseClientProvider.client.rpcWithParams(
                            "send_match_message", SendMessageArgs(profileId, conversationId, draft.trim())
                        )
                        draft = ""
                        load()
                    } catch (e: Exception) { info = e.message ?: "Message could not be sent." }
                    finally { busy = false }
                }
            }
        ) { Text(if (busy) "Sending…" else "Send message") }
        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Uninterested or blocking the other profile ends chat access.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
