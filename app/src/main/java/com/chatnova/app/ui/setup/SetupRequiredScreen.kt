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
            text = "Firebase setup baaki hai",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 16.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Login, chat aur profile ke liye ChatNova ko aapke Firebase project se judna hoga.\n\n" +
                "Zaroori cheez:\n" +
                "1. Firebase project (Firebase console mein)\n" +
                "2. Android app register karke google-services.json file download karein\n" +
                "3. Ye file app folder mein rakhein: app/google-services.json\n" +
                "4. Authentication mein Phone sign-in, Firestore Database aur Storage enable karein\n" +
                "5. Project dobara build karein",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
