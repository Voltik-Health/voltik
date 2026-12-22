package com.voltikhealth.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.voltikhealth.app.VoltikApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives Firebase Cloud Messaging pushes. The API sends data messages with: type
 * ("alert" or "alert_closed"), alert_id, alert_type, title, body, severity. Data
 * messages always reach this method, also with the app closed, so the app decides
 * how loud to be.
 */
class VoltikMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        // No one signed in (sign-out, account deletion, example data): a push that
        // still arrives belongs to the previous account. Drop it, so a shared or
        // handed-over phone never shows that person's alerts. This runs on a
        // background thread, so a short blocking read of the session is fine.
        val container = (application as VoltikApplication).container
        val allowed = runBlocking { withTimeoutOrNull(2_000) { container.session.receivesAlerts() } ?: false }
        if (!allowed) return
        val data = message.data
        // Someone acknowledged or closed the alert on another phone: take it away here too.
        if (data["type"] == "alert_closed") {
            data["alert_id"]?.let { Notifications.cancel(this, it) }
            return
        }
        val title = data["title"] ?: message.notification?.title ?: return
        val body = data["body"] ?: message.notification?.body ?: ""
        val id = data["alert_id"] ?: message.messageId ?: title
        // A predicted low comes before the low, often at night: it rings like a critical alert.
        val loud = data["severity"] == "critical" || data["alert_type"] == "predicted_low"
        Notifications.showAlert(this, id, title, body, critical = loud)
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
