package com.chatnova.app.messaging

import com.chatnova.app.ChatNovaApp
import com.chatnova.app.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ChatNovaMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        val repos = (application as ChatNovaApp).repos ?: return
        val uid = repos.auth.currentUid ?: return
        scope.launch {
            try {
                repos.users.saveFcmToken(uid, token)
            } catch (e: Exception) {
                // Saved again on the next sign-in, so nothing to do here.
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = message.notification?.body ?: message.data["body"] ?: return
        Notifications.show(this, title, body)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
