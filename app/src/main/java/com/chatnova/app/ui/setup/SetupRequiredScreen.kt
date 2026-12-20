package com.chatnova.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chatnova.app.ui.components.ChatNovaLogo

/**
 * Shown when the app was built without app/google-services.json.
 * It says what is missing and does not let anyone past this screen.
 */
@Composable
fun SetupRequiredScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ChatNovaLogo(logoSize = 72.dp)
        Text(
            text = "Firebase setup is not finished",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 16.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = "To use login, chat and profiles, ChatNova must be connected to your Firebase project.\n\n" +
                "What you need:\n" +
                "1. A Firebase project (in the Firebase console)\n" +
                "2. Register an Android app and download the google-services.json file\n" +
                "3. Put this file in the app folder: app/google-services.json\n" +
                "4. In Authentication, turn on Phone sign-in, and turn on Firestore Database and Storage\n" +
                "5. Build the project again",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
