package com.chatnova.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatnova.app.data.Country
import com.chatnova.app.data.Countries
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.components.ChatNovaLogo
import com.chatnova.app.ui.theme.ChatNovaGradient
import com.chatnova.app.ui.theme.DeepRedDark
import com.chatnova.app.util.findActivity

private val TextDark = Color(0xFF1F1F1F)
private val TextMuted = Color(0xFF6B6B6B)

@Composable
fun AuthScreen(repos: Repositories) {
    val vm: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(repos) }
        },
    )
    val state by vm.state.collectAsState()
    val accountVm: AccountSignInViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AccountSignInViewModel(repos) }
        },
    )
    val accountState by accountVm.state.collectAsState()
    val activity = LocalContext.current.findActivity()
    var page by rememberSaveable { mutableStateOf(AuthPage.WELCOME) }
    var pickingCountry by remember { mutableStateOf(false) }

    // In the phone code step, back goes to the number step first.
    BackHandler(enabled = page == AuthPage.PHONE && state.step == AuthStep.CODE) {
        vm.backToPhone()
    }
    // Every other page goes back one step: phone and email to the chooser, the chooser to the welcome screen.
    BackHandler(enabled = page != AuthPage.WELCOME && !(page == AuthPage.PHONE && state.step == AuthStep.CODE)) {
        page = if (page == AuthPage.CHOOSE) AuthPage.WELCOME else AuthPage.CHOOSE
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatNovaGradient),
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                fadeIn(animationSpec = tween(450)) togetherWith fadeOut(animationSpec = tween(300))
            },
            label = "auth-page",
            modifier = Modifier.fillMaxSize(),
        ) { current ->
            when (current) {
                AuthPage.WELCOME -> WelcomeScreen(onStart = { page = AuthPage.CHOOSE })
                AuthPage.CHOOSE -> ChooserScreen(
                    state = accountState,
                    onGoogle = { if (activity != null) accountVm.signInWithGoogle(activity) },
                    onEmail = {
                        accountVm.setMode(EmailMode.SIGN_IN)
                        page = AuthPage.EMAIL
                    },
                    onPhone = { page = AuthPage.PHONE },
                )
                AuthPage.EMAIL -> EmailSignInScreen(
                    state = accountState,
                    onEmailChange = accountVm::onEmailChange,
                    onPasswordChange = accountVm::onPasswordChange,
                    onModeChange = accountVm::setMode,
                    onSubmit = accountVm::submitEmail,
                    onBack = { page = AuthPage.CHOOSE },
                )
                AuthPage.PHONE -> if (activity == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AuthErrorBanner(text = "This screen cannot open right now. Please close the app and open it again.")
                    }
                } else {
                    AuthForm(
                        state = state,
                        onOpenCountries = { pickingCountry = true },
                        onNationalChange = vm::onNationalChange,
                        onSend = { vm.sendCode(activity) },
                        onCodeChange = vm::onCodeChange,
                        onVerify = vm::verifyCode,
                        onResend = { vm.resendCode(activity) },
                        onChangeNumber = vm::backToPhone,
                    )
                }
            }
        }
    }

    if (pickingCountry) {
        CountryPickerDialog(
            onPick = {
                vm.onCountryChange(it)
                pickingCountry = false
            },
            onDismiss = { pickingCountry = false },
        )
    }
}

@Composable
private fun WelcomeScreen(onStart: () -> Unit) {
    val progress = remember { Animatable(0f) }
    var ready by remember { mutableStateOf(false) }
    val pulseTransition = rememberInfiniteTransition(label = "logo-pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logo-pulse-scale",
    )

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        )
        ready = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ChatNovaLogo(
            logoSize = 120.dp,
            modifier = Modifier.graphicsLayer {
                val scale = (0.6f + 0.4f * progress.value) * pulse
                scaleX = scale
                scaleY = scale
                alpha = progress.value
            },
        )
        Text(
            text = "ChatNova",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier
                .padding(top = 28.dp)
                .graphicsLayer { alpha = progress.value },
        )
        Text(
            text = "Chat, share and stay close to the people who matter.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.92f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 12.dp)
                .graphicsLayer { alpha = progress.value },
        )
        AnimatedVisibility(
            visible = ready,
            enter = fadeIn(animationSpec = tween(400)) +
                slideInVertically(animationSpec = tween(400)) { it / 3 },
            modifier = Modifier.padding(top = 56.dp),
        ) {
            Button(
                onClick = onStart,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = DeepRedDark,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) {
                Text(
                    text = "Get started",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun AuthForm(
    state: AuthUiState,
    onOpenCountries: () -> Unit,
    onNationalChange: (String) -> Unit,
    onSend: () -> Unit,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onChangeNumber: () -> Unit,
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
                text = "Welcome to ChatNova",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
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
        ) {
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    if (targetState == AuthStep.CODE) {
                        (slideInHorizontally(animationSpec = tween(350)) { it / 3 } + fadeIn(tween(350))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(350)) { -it / 3 } + fadeOut(tween(250)))
                    } else {
                        (slideInHorizontally(animationSpec = tween(350)) { -it / 3 } + fadeIn(tween(350))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(350)) { it / 3 } + fadeOut(tween(250)))
                    }
                },
                label = "auth-step",
            ) { step ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (step) {
                        AuthStep.PHONE -> PhoneStepContent(
                            state = state,
                            onOpenCountries = onOpenCountries,
                            onNationalChange = onNationalChange,
                            onSend = onSend,
                        )
                        AuthStep.CODE -> CodeStepContent(
                            state = state,
                            onCodeChange = onCodeChange,
                            onVerify = onVerify,
                            onResend = onResend,
                            onChangeNumber = onChangeNumber,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneStepContent(
    state: AuthUiState,
    onOpenCountries: () -> Unit,
    onNationalChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    Text(
        text = "Enter your mobile number",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = TextDark,
    )
    Text(
        text = "Tap Get OTP and we will send a 6-digit OTP to this number by SMS.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextMuted,
        modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CountryCodeField(
            dialCode = state.country.dialCode,
            iso = state.country.iso,
            enabled = !state.busy,
            onClick = onOpenCountries,
        )
        PhoneNumberField(
            value = state.nationalInput,
            enabled = !state.busy,
            onValueChange = onNationalChange,
            modifier = Modifier.weight(1f),
        )
    }
    state.numberHint?.let { hint ->
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        )
    }
    AuthErrorBanner(text = state.error, modifier = Modifier.padding(top = 14.dp))
    ChatNovaButton(
        text = if (state.busy) "Getting OTP..." else "Get OTP",
        onClick = onSend,
        enabled = !state.busy && state.canSendCode,
        modifier = Modifier.padding(top = 20.dp),
    )
}

@Composable
private fun CodeStepContent(
    state: AuthUiState,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onChangeNumber: () -> Unit,
) {
    // Verify as soon as the sixth digit is typed. The busy check stops a second attempt.
    LaunchedEffect(state.codeInput) {
        if (state.codeInput.length == 6 && !state.busy) {
            onVerify()
        }
    }

    Text(
        text = "Enter the OTP",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = TextDark,
    )
    Text(
        text = state.info.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        color = TextMuted,
        textAlign = TextAlign.Start,
        modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
    )
    OtpCodeInput(
        code = state.codeInput,
        enabled = !state.busy,
        onCodeChange = onCodeChange,
    )
    AuthErrorBanner(text = state.error, modifier = Modifier.padding(top = 14.dp))
    ChatNovaButton(
        text = if (state.busy) "Verifying..." else "Verify OTP",
        onClick = onVerify,
        enabled = !state.busy && state.codeInput.length == 6,
        modifier = Modifier.padding(top = 20.dp),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextButton(onClick = onChangeNumber, enabled = !state.busy) {
            Text(text = "Change number", color = DeepRedDark)
        }
        TextButton(
            onClick = onResend,
            enabled = !state.busy && state.resendSecondsLeft == 0,
        ) {
            val wait = state.resendSecondsLeft
            Text(
                text = if (wait > 0) "Resend in ${wait}s" else "Resend OTP",
                color = DeepRedDark,
            )
        }
    }
}

@Composable
private fun CountryPickerDialog(onPick: (Country) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Choose a country") },
        text = {
            LazyColumn(modifier = Modifier.height(360.dp)) {
                items(Countries.all) { country ->
                    Text(
                        text = "${country.name}  +${country.dialCode}",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(country) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
    )
}
