package com.voltikhealth.app.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.voltikhealth.app.MainActivity
import com.voltikhealth.app.R

/**
 * The two notification channels. People can mute "Outros avisos" and keep
 * "Alertas críticos" (very low glucose, predicted lows) loud.
 */
object Notifications {
    const val CHANNEL_CRITICAL = "critical_alerts"
    const val CHANNEL_OTHER = "other_alerts"
    const val EXTRA_ALERT_ID = "voltik_alert_id"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_CRITICAL, context.getString(R.string.channel_critical), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.channel_critical_desc)
                    enableVibration(true)
                },
                NotificationChannel(CHANNEL_OTHER, context.getString(R.string.channel_other), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = context.getString(R.string.channel_other_desc)
                },
            ),
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Shows an alert from a push message. Tapping it opens the app on the alerts screen. */
    fun showAlert(context: Context, id: String, title: String, body: String, critical: Boolean) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(
            context, id.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ALERT_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, if (critical) CHANNEL_CRITICAL else CHANNEL_OTHER)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_aqua_deep))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (critical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (critical) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            // Health data stays off the lock screen unless the phone is unlocked.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, if (critical) CHANNEL_CRITICAL else CHANNEL_OTHER)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.notification_public_title))
                    .build(),
            )
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, 0, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call: nothing to show.
        }
    }
}
