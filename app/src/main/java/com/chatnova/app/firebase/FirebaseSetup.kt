package com.chatnova.app.firebase

import android.content.Context
import com.google.firebase.FirebaseApp

object FirebaseSetup {
    /**
     * True only when app/google-services.json was included at build time and Firebase started.
     * When false, the app shows the setup screen and never touches Firebase.
     */
    fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()
}
