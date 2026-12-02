package com.voltikhealth.app.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.voltikhealth.app.MainActivity
import com.voltikhealth.app.R

/**
 * The two notification channels. People can mute "Outros avisos" and keep
 * "Alertas críticos" (very low glucose, predicted lows) loud.
 *
 * A hypo during sleep is the case Voltik exists for, and most phones are on
 * "Não incomodar" (Do Not Disturb) or bedtime mode at night. So the critical
 * channel rings with the alarm sound and the alarm audio usage, which Do Not
 * Disturb lets through by default, and it also asks to bypass Do Not Disturb,
 * which Android honours once the person grants the app that access.
 */
object Notifications {
    /**
     * A channel's sound can't change once it exists, so the alarm sound needed a
     * new id. [LEGACY_CRITICAL] is deleted when the channels are created.
     */
    const val CHANNEL_CRITICAL = "critical_alerts_v2"
    const val CHANNEL_OTHER = "other_alerts"
    private const val LEGACY_CRITICAL = "critical_alerts"
    const val EXTRA_ALERT_ID = "voltik_alert_id"

    /**
     * Creates the channels, or refreshes them. Called at start-up and whenever the
     * app comes back to the front: after the person grants Do Not Disturb access
     * in the system settings, Android only applies "bypass Do Not Disturb" to the
     * existing channel when the app submits it again.
     */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.deleteNotificationChannel(LEGACY_CRITICAL)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_CRITICAL, context.getString(R.string.channel_critical), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.channel_critical_desc)
                    enableVibration(true)
                    setSound(alarmSound(), ALARM_AUDIO)
                    setBypassDnd(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                },
                NotificationChannel(CHANNEL_OTHER, context.getString(R.string.channel_other), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = context.getString(R.string.channel_other_desc)
                },
            ),
        )
    }

    private val ALARM_AUDIO: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun alarmSound() =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: Settings.System.DEFAULT_NOTIFICATION_URI

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Whether critical alerts may ring through "Não incomodar" (the person granted the access). */
    fun canBypassDnd(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    /** The system screen where the person grants "Não incomodar" access to the app. */
    fun dndAccessSettings(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Shows an alert from a push message. Tapping it opens the app on the alerts
     * screen; "Confirmar" acknowledges it without opening the app ([AlertActionReceiver]),
     * so the SMS escalation to caregivers (from minute 3) stops.
     */
    fun showAlert(context: Context, id: String, title: String, body: String, critical: Boolean) {
        if (!canPost(context)) return
        val channel = if (critical) CHANNEL_CRITICAL else CHANNEL_OTHER
        val open = PendingIntent.getActivity(
            context, id.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ALERT_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_aqua_deep))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (critical) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (critical) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            // Health data stays off the lock screen unless the phone is unlocked.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.notification_public_title))
                    .build(),
            )
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    context.getString(R.string.alert_confirm),
                    AlertActionReceiver.confirmIntent(context, id),
                ).build(),
            )
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call: nothing to show.
        }
    }

    /** Takes an alert's notification away (it was confirmed). */
    fun cancel(context: Context, id: String) = NotificationManagerCompat.from(context).cancel(id, NOTIFICATION_ID)

    private const val NOTIFICATION_ID = 0
}
