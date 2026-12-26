package com.chatnova.app.ui.root

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import androidx.compose.material3.MaterialTheme
import com.chatnova.app.ChatNovaApp
import com.chatnova.app.data.Repositories
import com.chatnova.app.prefs.OnboardingPrefs
import com.chatnova.app.ui.auth.AuthScreen
import com.chatnova.app.ui.auth.VerifyEmailScreen
import com.chatnova.app.ui.components.ChatNovaLogo
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.ui.main.MainScaffold
import com.chatnova.app.ui.onboarding.OnboardingTour
import com.chatnova.app.ui.profile.ProfileEditorMode
import com.chatnova.app.ui.profile.ProfileEditorScreen
import com.chatnova.app.ui.setup.SetupRequiredScreen

@Composable
fun RootScreen() {
    val app = LocalContext.current.applicationContext as ChatNovaApp
    val repos: Repositories? = app.repos
    val vm: RootViewModel = viewModel(
        factory = viewModelFactory {
            initializer { RootViewModel(repos) }
        },
    )
    val state by vm.state.collectAsState()
    val showTour by OnboardingPrefs.showTour.collectAsState()

    if (repos == null) {
        SetupRequiredScreen()
        return
    }

    when (val s = state) {
        SessionState.Loading -> FullScreenLoading()
        SessionState.NotConfigured -> SetupRequiredScreen()
        SessionState.SignedOut -> AuthScreen(repos = repos)
        SessionState.NeedsProfile -> ProfileEditorScreen(
            repos = repos,
            mode = ProfileEditorMode.SETUP,
            initial = null,
            onDone = { vm.refresh() },
        )
        is SessionState.NeedsVerification -> VerifyEmailScreen(
            repos = repos,
            email = s.email,
            onVerified = { vm.refresh() },
        )
        is SessionState.Ready -> {
            MainScaffold(
                repos = repos,
                account = s.account,
                onRefresh = { vm.refresh() },
            )
            // First-launch tour, drawn over the main screens. Settings can open it again.
            if (showTour) {
                OnboardingTour(onFinish = { OnboardingPrefs.finish() })
            }
        }
        is SessionState.LoadFailed -> LoadFailedScreen(
            message = s.message,
            onRetry = { vm.refresh() },
        )
    }
}

@Composable
private fun LoadFailedScreen(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ChatNovaLogo(logoSize = 72.dp)
        Text(
            text = "Your account could not be loaded",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
        ErrorLine(text = message, modifier = Modifier.padding(top = 8.dp))
        Button(onClick = onRetry, modifier = Modifier.padding(top = 24.dp)) {
            Text("Try again")
        }
    }
}
