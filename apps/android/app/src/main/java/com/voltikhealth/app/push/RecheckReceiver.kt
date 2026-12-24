package com.voltikhealth.app.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.voltikhealth.app.R

/** Fifteen minutes after treating a low: time to measure again. It rings like a critical alert. */
class RecheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifications.showAlert(
            context, Notifications.RECHECK_ID,
            context.getString(R.string.recheck_push_title), context.getString(R.string.recheck_push_body), critical = true,
        )
    }
}
