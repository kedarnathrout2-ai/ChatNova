package com.chatnova.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatnova.app.data.Outcome
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.theme.ChatNovaGradient
import com.chatnova.app.ui.theme.DeepRedDark
import kotlinx.coroutines.launch

/** Shown after email sign-up or sign-in until the member confirms the address from the email link. */
@Composable
fun VerifyEmailScreen(repos: Repositories, email: String?, onVerified: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val address = email?.takeIf { it.isNotBlank() } ?: "your email"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatNovaGradient),
    ) {
        AuthFrame(title = "Confirm your email") {
            Text(
                text = "We sent a link to $address. Open it, then come back here and tap the button below.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF6B6B6B),
                modifier = Modifier.padding(bottom = 16.dp),
            )
            AuthErrorBanner(text = error)
            info?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF1F1F1F),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            ChatNovaButton(
                text = if (busy) "Checking..." else "I have confirmed my email",
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    info = null
                    scope.launch {
                        val verified = repos.auth.isEmailVerifiedNow()
                        busy = false
                        if (verified) {
                            onVerified()
                        } else {
                            error = "Your email is not confirmed yet. Open the link we sent, then try again."
                        }
                    }
                },
                modifier = Modifier.padding(top = 20.dp),
            )
            TextButton(
                onClick = {
                    busy = true
                    error = null
                    info = null
                    scope.launch {
                        val outcome = repos.auth.resendVerification()
                        busy = false
                        when (outcome) {
                            Outcome.Ok -> info = "We sent the link again. Check your inbox and spam folder."
                            is Outcome.Error -> error = outcome.message
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Text(text = "Send the link again", color = DeepRedDark, fontWeight = FontWeight.SemiBold)
            }
            TextButton(
                onClick = { repos.auth.signOut() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Use a different account", color = DeepRedDark)
            }
        }
    }
}
