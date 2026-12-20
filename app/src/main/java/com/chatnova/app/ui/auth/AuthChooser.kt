package com.chatnova.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.chatnova.app.ui.components.ChatNovaLogo
import com.chatnova.app.ui.theme.DeepRedDark

/** Pages of the sign-in flow, in the order a member moves through them. */
enum class AuthPage { WELCOME, CHOOSE, EMAIL, PHONE }

private val AuthTextDark = Color(0xFF1F1F1F)
private val AuthTextMuted = Color(0xFF6B6B6B)

/** Logo header on the gradient and a white sheet below it. Shared by the sign-in pages. */
@Composable
fun AuthFrame(
    title: String = "Welcome to ChatNova",
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ChatNovaLogo(logoSize = 56.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            content = content,
        )
    }
}

/** Main choice: Google first, then email, with the phone option kept below. */
@Composable
fun ChooserScreen(
    state: AccountSignInState,
    onGoogle: () -> Unit,
    onEmail: () -> Unit,
    onPhone: () -> Unit,
) {
    AuthFrame {
        Text(
            text = "Sign in to ChatNova",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = AuthTextDark,
        )
        Text(
            text = "Pick how you want to continue.",
            style = MaterialTheme.typography.bodyMedium,
            color = AuthTextMuted,
            modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
        )
        ChatNovaButton(
            text = if (state.busy) "Opening Google..." else "Continue with Google",
            onClick = onGoogle,
            enabled = !state.busy,
        )
        OutlinedButton(
            onClick = onEmail,
            enabled = !state.busy,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(top = 12.dp),
        ) {
            Text(
                text = "Continue with email",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = DeepRedDark,
            )
        }
        AuthErrorBanner(text = state.error, modifier = Modifier.padding(top = 14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f))
            Text(text = "or", style = MaterialTheme.typography.bodySmall, color = AuthTextMuted)
            HorizontalDivider(modifier = Modifier.weight(1f))
        }
        TextButton(
            onClick = onPhone,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "Use phone number", color = DeepRedDark, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Email page for sign in, create account and forgot password. */
@Composable
fun EmailSignInScreen(
    state: AccountSignInState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onModeChange: (EmailMode) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
) {
    val title = when (state.mode) {
        EmailMode.SIGN_IN -> "Sign in with email"
        EmailMode.SIGN_UP -> "Create your account"
        EmailMode.RESET -> "Reset your password"
    }
    val subtitle = when (state.mode) {
        EmailMode.SIGN_IN -> "Use the email and password you signed up with."
        EmailMode.SIGN_UP -> "We will send a link to your email to confirm it is you."
        EmailMode.RESET -> "We will send a link to your email to set a new password."
    }
    val buttonText = when {
        state.busy -> "Please wait..."
        state.mode == EmailMode.SIGN_IN -> "Sign in"
        state.mode == EmailMode.SIGN_UP -> "Create account"
        else -> "Send reset link"
    }

    AuthFrame {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = AuthTextDark,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = AuthTextMuted,
            modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
        )
        OutlinedTextField(
            value = state.email,
            onValueChange = onEmailChange,
            enabled = !state.busy,
            singleLine = true,
            label = { Text("Email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.mode != EmailMode.RESET) {
            OutlinedTextField(
                value = state.password,
                onValueChange = onPasswordChange,
                enabled = !state.busy,
                singleLine = true,
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
            if (state.mode == EmailMode.SIGN_UP) {
                Text(
                    text = "At least 8 characters, with a letter and a number.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuthTextMuted,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                )
            }
        }
        AuthErrorBanner(text = state.error, modifier = Modifier.padding(top = 14.dp))
        state.info?.let { info ->
            Text(
                text = info,
                style = MaterialTheme.typography.bodyMedium,
                color = AuthTextDark,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
        ChatNovaButton(
            text = buttonText,
            onClick = onSubmit,
            enabled = !state.busy,
            modifier = Modifier.padding(top = 20.dp),
        )
        when (state.mode) {
            EmailMode.SIGN_IN -> Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { onModeChange(EmailMode.RESET) }, enabled = !state.busy) {
                    Text(text = "Forgot password?", color = DeepRedDark)
                }
                TextButton(onClick = { onModeChange(EmailMode.SIGN_UP) }, enabled = !state.busy) {
                    Text(text = "Create account", color = DeepRedDark)
                }
            }
            EmailMode.SIGN_UP -> TextButton(
                onClick = { onModeChange(EmailMode.SIGN_IN) },
                enabled = !state.busy,
            ) {
                Text(text = "I already have an account", color = DeepRedDark)
            }
            EmailMode.RESET -> TextButton(
                onClick = { onModeChange(EmailMode.SIGN_IN) },
                enabled = !state.busy,
            ) {
                Text(text = "Back to sign in", color = DeepRedDark)
            }
        }
        TextButton(onClick = onBack, enabled = !state.busy) {
            Text(text = "Back", color = DeepRedDark)
        }
    }
}
