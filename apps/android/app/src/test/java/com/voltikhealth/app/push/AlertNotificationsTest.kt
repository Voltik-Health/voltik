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
import org.junit.Assert.assertEquals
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

    @Test fun `the acknowledgement is retried offline and dropped once there is nothing to confirm`() {
        assertEquals(ListenableWorker.Result.success(), AcknowledgeAlertWorker.outcome(null))
        assertEquals(ListenableWorker.Result.retry(), AcknowledgeAlertWorker.outcome(AppError.Offline))
        assertEquals(ListenableWorker.Result.retry(), AcknowledgeAlertWorker.outcome(AppError.Server))
        assertEquals(ListenableWorker.Result.success(), AcknowledgeAlertWorker.outcome(AppError.NotFound))
        assertEquals(ListenableWorker.Result.success(), AcknowledgeAlertWorker.outcome(AppError.Rejected(409, "already_resolved")))
        assertEquals(ListenableWorker.Result.failure(), AcknowledgeAlertWorker.outcome(AppError.SignedOut))
    }
}
