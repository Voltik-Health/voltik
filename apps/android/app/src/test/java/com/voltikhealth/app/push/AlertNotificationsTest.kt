package com.voltikhealth.app.push

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.UserPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The critical alert path on the phone: channels, the notification and "Já vi". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "pt-rPT", application = Application::class)
class AlertNotificationsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @After fun tearDown() { AppLanguage.english = false }

    @Test fun `the critical channel rings with the alarm sound and asks to bypass Do Not Disturb`() {
        Notifications.createChannels(app)
        val channel = manager.getNotificationChannel(Notifications.CHANNEL_CRITICAL)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(AudioAttributes.USAGE_ALARM, channel.audioAttributes.usage)
        assertNotNull(channel.sound)
        assertTrue(channel.canBypassDnd())
    }

    @Test fun `the old critical channel, with the default sound, is deleted`() {
        manager.createNotificationChannel(NotificationChannel("critical_alerts", "Alertas críticos", NotificationManager.IMPORTANCE_HIGH))
        Notifications.createChannels(app)
        assertNull(manager.getNotificationChannel("critical_alerts"))
        assertNotNull(manager.getNotificationChannel(Notifications.CHANNEL_CRITICAL))
    }

    @Test fun `a critical alert is an alarm on the critical channel, with a Confirmar action`() {
        Notifications.createChannels(app)
        Notifications.showAlert(app, "a1", "Glicemia muito baixa", "52 mg/dL", critical = true)

        val posted = shadowOf(manager).allNotifications.single()
        assertEquals(Notifications.CHANNEL_CRITICAL, posted.channelId)
        assertEquals(android.app.Notification.CATEGORY_ALARM, posted.category)
        assertEquals(android.app.Notification.VISIBILITY_PRIVATE, posted.visibility)

        val confirm = posted.actions.single()
        assertEquals("Já vi", confirm.title.toString())
        val sent = shadowOf(confirm.actionIntent)
        assertTrue(sent.isBroadcast)
        assertTrue(sent.isImmutable)
        assertEquals(AlertActionReceiver::class.java.name, sent.savedIntent.component?.className)
        assertEquals(AlertActionReceiver.ACTION_CONFIRM, sent.savedIntent.action)
        assertEquals("a1", sent.savedIntent.getStringExtra(Notifications.EXTRA_ALERT_ID))
    }

    @Test fun `a message or an appointment is a quiet notice with no names, no text and nothing to confirm`() {
        val message = CareNotice.of(mapOf("type" to "chat_message", "conversation_id" to "a1"))!!
        assertEquals(CareNotice("chat:a1", "Nova mensagem", "Abra a Voltik para a ler."), message)
        assertEquals("Consulta marcada", CareNotice.of(mapOf("type" to "teleconsultation_changed", "event" to "booked", "teleconsultation_id" to "v1"))!!.title)
        assertEquals("Consulta desmarcada", CareNotice.of(mapOf("type" to "teleconsultation_changed", "event" to "cancelled", "teleconsultation_id" to "v1"))!!.title)
        assertNull(CareNotice.of(mapOf("type" to "alert", "alert_id" to "a1")))
        // For a professional both are on the web portal.
        val professional = CareNotice.of(mapOf("type" to "chat_message", "conversation_id" to "a1", "recipient_role" to "professional"))!!
        assertEquals(CareNotice("pro:chat:a1", "Nova mensagem", "Veja no portal web da Voltik."), professional)
        assertTrue(CareNotice.isOne(professional.id))
        assertEquals(message, CareNotice.of(mapOf("type" to "chat_message", "conversation_id" to "a1", "recipient_role" to "patient")))

        Notifications.createChannels(app)
        Notifications.showAlert(app, message.id, message.title, message.body, critical = false)
        val posted = shadowOf(manager).allNotifications.single()
        assertEquals(Notifications.CHANNEL_OTHER, posted.channelId)
        assertNull(posted.actions)
        assertEquals("chat:a1", shadowOf(posted.contentIntent).savedIntent.getStringExtra(Notifications.EXTRA_ALERT_ID))
    }

    @Test fun `Confirmar closes the notification and queues one acknowledgement that waits for a network`() {
        Notifications.createChannels(app)
        Notifications.showAlert(app, "a1", "Glicemia muito baixa", "52 mg/dL", critical = true)
        val tap = Intent(app, AlertActionReceiver::class.java)
            .setAction(AlertActionReceiver.ACTION_CONFIRM)
            .putExtra(Notifications.EXTRA_ALERT_ID, "a1")

        AlertActionReceiver().onReceive(app, tap)
        AlertActionReceiver().onReceive(app, tap) // a second tap does not send it twice

        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork("ack-a1").get()
        assertEquals(1, work.size)
        assertEquals(NetworkType.CONNECTED, work.single().constraints.requiredNetworkType)
    }

    // ---------- whose alert it is ----------

    @Test fun `tapping the notification says which alert it was, and whose, only once`() {
        Notifications.createChannels(app)
        Notifications.showAlert(app, "a1", "Glicemia muito baixa", "Maria Santos: A glicemia está em 52 mg/dL.", critical = true, personId = "p2")
        val tap = shadowOf(shadowOf(manager).allNotifications.single().contentIntent).savedIntent
        assertEquals(OpenAlert("a1", "p2"), Notifications.tapped(tap))
        assertNull("Android gives the same intent to a rebuilt activity", Notifications.tapped(tap))

        Notifications.showAlert(app, "a1", "Glicemia muito baixa", "52 mg/dL", critical = true)
        val own = shadowOf(shadowOf(manager).allNotifications.single().contentIntent).savedIntent
        assertEquals("the one before was about someone else", OpenAlert("a1"), Notifications.tapped(own))
        assertNull("the app was opened from its icon", Notifications.tapped(Intent(Intent.ACTION_MAIN)))
        assertNull(Notifications.tapped(null))
    }

    private val mine = UserPrefs(patientId = "p1")
    private fun push(type: String, severity: String = "critical", patient: String? = "p1", body: String = "A glicemia está em 52 mg/dL.", prefs: UserPrefs = mine) =
        pushedAlert(listOfNotNull("alert_type" to type, "severity" to severity, patient?.let { "patient_id" to it }).toMap(), prefs, "Glicemia muito baixa", body)

    @Test fun `an alert of their own names no one`() {
        assertEquals(PushedAlert("Glicemia muito baixa", "A glicemia está em 52 mg/dL.", loud = true, personId = null), push("critical_low"))
        assertNull("an older server does not say whose it is", push("critical_low", patient = null)?.personId)
        assertNull(push("critical_low", patient = "")?.personId)
    }

    @Test fun `an alert about someone they follow says who, in both languages`() {
        val body = "Maria Santos: A glicemia está em 52 mg/dL."
        assertEquals(PushedAlert("Glicemia muito baixa", body, loud = true, personId = "p2"), push("critical_low", patient = "p2", body = body))
        assertEquals("a caregiver has no patient profile", "p2", push("critical_low", patient = "p2", body = body, prefs = UserPrefs())?.personId)
        AppLanguage.english = true
        val english = push("critical_low", patient = "p2", body = body)!!
        assertEquals("Very low glucose", english.title)
        assertTrue(english.body, english.body.startsWith("Maria Santos: ") && "52" in english.body && "glicemia" !in english.body)
        // Who only gets the alerts gets no value, and still the name.
        val only = push("critical_low", patient = "p2", body = "Maria Santos: A glicemia está muito baixa.")!!
        assertTrue(only.body, only.body.startsWith("Maria Santos: ") && only.body.none { it.isDigit() } && "glicemia" !in only.body)
    }

    @Test fun `what each one turned off, and never the critical ones`() {
        val prefs = mine.copy(warnFalling = false, warnSensor = false, followedOff = setOf("p2:low"))
        assertNull(push("predicted_low", "warning", prefs = prefs))
        assertNull(push("sensor_disconnected", "warning", prefs = prefs))
        assertNull(push("predicted_low", "warning", patient = "p2", prefs = prefs))
        assertNotNull("only their own forecast is off", push("predicted_low", "warning", patient = "p3", prefs = prefs))
        listOf("p1", "p2").forEach { assertNotNull(push("critical_low", patient = it, prefs = prefs)) }
        // The other way round: what is off for someone else does not silence their own.
        assertNotNull(push("predicted_low", "warning", prefs = mine.copy(followedOff = setOf("p1:low", "p2:low"))))
    }

    /** Until the app is opened after the update, the phone does not know which patient its owner is. */
    @Test fun `what they turned off stays off before the app is opened after the update`() {
        val before = UserPrefs(warnFalling = false, warnSensor = false)
        assertNull(push("predicted_low", "warning", body = "A glicemia pode baixar para 66 mg/dL.", prefs = before))
        assertNull(push("sensor_disconnected", "warning", body = "O sensor não envia leituras há 30 minutos.", prefs = before))
        assertNull("their own alert names no one, and opens their own values", push("critical_low", prefs = before)?.personId)
        // About someone they follow the API always writes the name first.
        val other = push("predicted_low", "warning", patient = "p2", body = "Maria Santos: A glicemia pode baixar para 66 mg/dL.", prefs = before)
        assertEquals("p2", other?.personId)
        assertNull("and that one can be off too", push("predicted_low", "warning", patient = "p2", body = "Maria Santos: A glicemia pode baixar.", prefs = before.copy(followedOff = setOf("p2:low"))))
    }

    @Test fun `a predicted low rings like a critical alert, and the others do not`() {
        assertTrue(push("predicted_low", "warning")!!.loud)
        assertTrue(push("predicted_low", "warning", patient = "p2")!!.loud)
        assertFalse(push("sensor_disconnected", "warning")!!.loud)
    }

    @Test fun `the acknowledgement is retried offline and dropped once there is nothing to confirm`() {
        assertEquals(ListenableWorker.Result.success(), AcknowledgeAlertWorker.outcome(null))
        assertEquals(ListenableWorker.Result.retry(), AcknowledgeAlertWorker.outcome(AppError.Offline))
        assertEquals(ListenableWorker.Result.retry(), AcknowledgeAlertWorker.outcome(AppError.Server))
        assertEquals(ListenableWorker.Result.success(), AcknowledgeAlertWorker.outcome(AppError.NotFound))
        assertEquals(ListenableWorker.Result.success(), AcknowledgeAlertWorker.outcome(AppError.Rejected(409, "already_resolved")))
        assertEquals(ListenableWorker.Result.failure(), AcknowledgeAlertWorker.outcome(AppError.SignedOut))
    }
}
