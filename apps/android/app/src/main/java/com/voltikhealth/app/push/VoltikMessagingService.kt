package com.voltikhealth.app.push

import androidx.appcompat.app.AppCompatDelegate
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.voltikhealth.app.VoltikApplication
import com.voltikhealth.app.data.repo.alertMessage
import com.voltikhealth.app.data.repo.alertTitle
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.UserPrefs
import com.voltikhealth.app.domain.inText
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** What a push told the open app to ask for again. */
enum class Pushed { Alerts, CareTeam }

/** What an alert push shows on this phone. [personId]: whose it is, when it is someone the person follows. */
internal data class PushedAlert(val title: String, val body: String, val loud: Boolean, val personId: String?)

/** What follows the name of the person an alert is about. No message of the API has it otherwise. */
private const val NAMED = ": "

/** The alert in [data], in the app's language; null when the person turned that kind off. The critical ones cannot be turned off. */
internal fun pushedAlert(data: Map<String, String>, prefs: UserPrefs, title: String, body: String): PushedAlert? {
    val type = data["alert_type"].orEmpty()
    // An older server does not say whose alert it is: then it is the person's own. After an update, and until the app is
    // opened, the phone does not know their own id: only the alerts about someone else start with a name.
    val about = data["patient_id"]?.takeIf { it.isNotBlank() && it != prefs.patientId && (prefs.patientId != null || NAMED in body) }
    val off = if (about != null) type == "predicted_low" && "$about:low" in prefs.followedOff
    else type == "predicted_low" && !prefs.warnFalling || type == "sensor_disconnected" && !prefs.warnSensor
    if (off) return null
    // About someone else the API puts the name first ("Maria Santos: A glicemia está em 52 mg/dL."): it stays, in both languages.
    val name = if (about == null) "" else body.substringBefore(NAMED, "").let { if (it.isEmpty()) it else it + NAMED }
    return PushedAlert(
        alertTitle(type, title), name + alertMessage(type, body.removePrefix(name), own = about == null),
        // A predicted low comes before the low, often at night: it rings like a critical alert.
        loud = data["severity"] == "critical" || type == "predicted_low", personId = about,
    )
}

/**
 * Receives Firebase Cloud Messaging pushes. The API sends data messages with: type
 * ("alert", "alert_closed" or "care_team_changed"), alert_id, patient_id, alert_type,
 * title, body, severity. Messages and appointments have their own types, with ids only
 * ([CareNotice]). Data messages always reach this method, also with the app closed, so
 * the app decides how loud to be.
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
        when (data["type"]) {
            // Who follows whom changed. The app shows it where it matters, without a notification.
            "care_team_changed" -> return container.onPushed(Pushed.CareTeam)
            // Someone acknowledged or closed the alert on another phone: take it away here too.
            "alert_closed" -> {
                data["alert_id"]?.let { Notifications.cancel(this, it) }
                return container.onPushed(Pushed.Alerts)
            }
        }
        container.onPushed(Pushed.Alerts) // the screen that is open loads again
        // The API writes in Portuguese; with the app in English the notification is in English too.
        val chosen = AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0) ?: resources.configuration.locales[0]
        AppLanguage.english = chosen?.language == "en"
        val prefs = runBlocking { withTimeoutOrNull(1_000) { container.session.prefs.first() } } ?: UserPrefs()
        val hour = LocalTime.now(container.clock).hour
        val quiet = prefs.quietNights && (hour >= 23 || hour < 7)
        CareNotice.of(data)?.let {
            if (OpenConversation.shows(it)) return // onPushed already asked for the new messages
            return Notifications.showAlert(this, it.id, it.title, it.body, critical = false, hideOnLockScreen = prefs.hideOnLockScreen, quiet = quiet)
        }
        val title = data["title"] ?: message.notification?.title ?: return
        // Turned off by the person ("Avisos"): the alert is still in the app.
        val alert = pushedAlert(data, prefs, title, data["body"] ?: message.notification?.body ?: "") ?: return
        Notifications.showAlert(
            this, data["alert_id"] ?: message.messageId ?: title, prefs.units.glucose.inText(alert.title), prefs.units.glucose.inText(alert.body), critical = alert.loud,
            hideOnLockScreen = prefs.hideOnLockScreen, quiet = quiet, personId = alert.personId,
        )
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
