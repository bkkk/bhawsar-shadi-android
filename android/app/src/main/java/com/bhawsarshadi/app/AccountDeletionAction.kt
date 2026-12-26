package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
internal fun AccountDeletionAction(
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    TextButton(
        onClick = {
            confirmation = ""
            error = ""
            open = true
        },
        modifier = modifier
    ) {
        Text("Delete account", color = MaterialTheme.colorScheme.error)
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { if (!busy) open = false },
            title = { Text("Permanently delete your account?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This permanently deletes your login, every profile managed by this account, " +
                            "matches, chats, decisions and profile photo records. The server will also remove private photos. " +
                            "This cannot be undone."
                    )
                    Text("Type DELETE to confirm.")
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it.take(10) },
                        label = { Text("Confirmation") },
                        singleLine = true,
                        enabled = !busy
                    )
                    if (error.isNotBlank()) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && confirmation == "DELETE",
                    onClick = {
                        scope.launch {
                            busy = true
                            error = ""
                            try {
                                SupabaseClientProvider.client.functions.invoke(
                                    function = "delete-account",
                                    body = buildJsonObject { put("confirmation", "DELETE") }
                                )
                                SupabaseClientProvider.client.auth.signOut()
                                open = false
                                onDeleted()
                            } catch (exception: Exception) {
                                error = exception.message ?: "Account deletion failed. Your session remains active."
                            } finally {
                                busy = false
                                confirmation = ""
                            }
                        }
                    }
                ) { Text(if (busy) "Deleting…" else "Delete permanently") }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { open = false }
                ) { Text("Cancel") }
            }
        )
    }
}
