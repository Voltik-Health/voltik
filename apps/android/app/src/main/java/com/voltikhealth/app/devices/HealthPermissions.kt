package com.voltikhealth.app.devices

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.health.connect.HealthConnectManager
import android.os.Build
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import com.voltikhealth.app.data.healthconnect.AndroidHealthConnectSource
import com.voltikhealth.app.data.healthconnect.HealthAccess
import com.voltikhealth.app.domain.ShareKind

/**
 * What changes together with [kind]. The API only takes the steps of an exercise
 * session, so steps need the sessions, and without the sessions there are no steps.
 */
fun linkedShares(kind: ShareKind, on: Boolean): Set<ShareKind> = when {
    kind == ShareKind.Steps && on -> setOf(ShareKind.Steps, ShareKind.Effort)
    kind == ShareKind.Effort && !on -> setOf(ShareKind.Effort, ShareKind.Steps)
    else -> setOf(kind)
}

/** The Health Connect permissions to ask for [kinds]: only what they need. [background] where the phone offers it. */
fun permissionsFor(kinds: Set<ShareKind>, background: Boolean): Set<String> {
    val access = kinds.flatMap {
        when (it) {
            ShareKind.HeartRate -> listOf(HealthAccess.HeartRate)
            ShareKind.Steps -> listOf(HealthAccess.Steps)
            ShareKind.Effort -> listOf(HealthAccess.Exercise, HealthAccess.Calories)
            ShareKind.Glucose -> listOf(HealthAccess.Glucose)
            ShareKind.Sleep -> emptyList()
        }
    } + if (background) listOf(HealthAccess.Background) else emptyList()
    return access.map(AndroidHealthConnectSource.PERMISSIONS::getValue).toSet()
}

/** Opens what this app may read in Health Connect, where a refused permission can be given. False when nothing opens. */
fun openHealthConnect(context: Context): Boolean = context.open(
    if (Build.VERSION.SDK_INT >= 34) {
        Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS).putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
    } else {
        Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
    },
)

/** Up to Android 13: installs or updates the Health Connect app. */
fun openHealthConnectInStore(context: Context): Boolean {
    val id = "com.google.android.apps.healthdata"
    return context.open(Intent(Intent.ACTION_VIEW, "market://details?id=$id&url=healthconnect%3A%2F%2Fonboarding".toUri()).setPackage("com.android.vending")) ||
        context.open(Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$id".toUri()))
}

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
}
