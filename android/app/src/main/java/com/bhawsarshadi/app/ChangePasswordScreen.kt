package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.launch

@Composable
internal fun ChangePasswordScreen(
    onSaved: () -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val userEmail = remember { SupabaseClientProvider.client.auth.currentUserOrNull()?.email.orEmpty() }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Use your current email/password to confirm this change. Google-only accounts manage their password with Google.") }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Change password", style = MaterialTheme.typography.headlineSmall)
        Text("Account: $userEmail")
        OutlinedTextField(
            value = currentPassword,
            onValueChange = { currentPassword = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Current password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("New password (12+ characters)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Confirm new password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        Button(
            enabled = !busy && userEmail.isNotBlank() && currentPassword.isNotBlank()
                && newPassword.length >= 12 && confirmPassword.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    busy = true
                    message = ""
                    try {
                        require(newPassword.length >= 12) { "Use at least 12 characters for the new password." }
                        require(newPassword == confirmPassword) { "New password and confirmation do not match." }
                        require(newPassword != currentPassword) { "Choose a password different from the current password." }

                        val client = SupabaseClientProvider.client
                        client.auth.signInWith(Email) {
                            email = userEmail
                            password = currentPassword
                        }
                        client.auth.modifyUser {
                            password = newPassword
                        }
                        currentPassword = ""
                        newPassword = ""
                        confirmPassword = ""
                        message = "Password changed successfully."
                        onSaved()
                    } catch (error: Exception) {
                        message = error.message ?: "Could not change password. Check your current password and try again."
                    } finally {
                        busy = false
                    }
                }
            }
        ) { Text(if (busy) "Updating…" else "Save new password") }
        TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
