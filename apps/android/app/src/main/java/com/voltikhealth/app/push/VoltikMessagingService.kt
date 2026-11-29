package com.voltikhealth.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.voltikhealth.app.VoltikApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Receives Firebase Cloud Messaging pushes. The API (DVT-79) sends data messages
 * with: type, alert_id, title, body, severity. Data messages always reach this
 * method, also with the app closed, so the app decides how loud to be.
 */
class VoltikMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val title = data["title"] ?: message.notification?.title ?: return
        val body = data["body"] ?: message.notification?.body ?: ""
        val id = data["alert_id"] ?: message.messageId ?: title
        Notifications.showAlert(this, id, title, body, critical = data["severity"] == "critical")
    }

    /** Firebase rotated this phone's token: tell the API, if someone is signed in. See PushRegistrar on why tokens, not FIDs. */
    @Deprecated("FCM registration tokens until the API supports Firebase Installation IDs")
    override fun onNewToken(token: String) {
        val container = (application as VoltikApplication).container
        // Use a process-lived scope so Android destroying the service does not cancel the HTTP call.
        tokenScope.launch { PushRegistrar(container).register(token) }
    }

    companion object {
        private val tokenScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
