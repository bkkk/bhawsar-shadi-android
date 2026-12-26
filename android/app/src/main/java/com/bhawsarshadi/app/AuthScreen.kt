package com.bhawsarshadi.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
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
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.launch

@Composable
internal fun AuthScreen(onAuthenticated: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isSignUp by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Sign in or create an account to continue.") }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Bhawsar Shadi", style = MaterialTheme.typography.headlineMedium)
        Text("Find your match within the Bhawsar community.")
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Email address") },
            singleLine = true
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Password (minimum 8 characters)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = ""
                    try {
                        val client = SupabaseClientProvider.client
                        if (isSignUp) {
                            require(password.length >= 8) { "Use a password with at least 8 characters." }
                            client.auth.signUpWith(Email, redirectUrl = SupabaseClientProvider.AUTH_REDIRECT_URL) {
                                this.email = email.trim()
                                this.password = password
                            }
                            if (client.auth.currentUserOrNull() != null) {
                                onAuthenticated()
                            } else {
                                status = "Account created. Check your email to confirm it, then return here and sign in."
                            }
                        } else {
                            client.auth.signInWith(Email) {
                                this.email = email.trim()
                                this.password = password
                            }
                            onAuthenticated()
                        }
                    } catch (error: Exception) {
                        status = error.message ?: "Authentication failed. Please try again."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && email.contains("@") && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (busy) "Please wait…" else if (isSignUp) "Create account" else "Sign in")
        }
        OutlinedButton(
            onClick = { isSignUp = !isSignUp },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isSignUp) "I already have an account" else "Create a new account")
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        SupabaseClientProvider.client.auth.signInWith(
                            Google,
                            redirectUrl = SupabaseClientProvider.AUTH_REDIRECT_URL
                        )
                    } catch (error: Exception) {
                        status = error.message ?: "Google sign-in is not configured yet."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Continue with Google")
        }
        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "Google sign-in requires the Google OAuth provider to be enabled in Supabase. Email confirmation may also need to be completed before first sign-in.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
