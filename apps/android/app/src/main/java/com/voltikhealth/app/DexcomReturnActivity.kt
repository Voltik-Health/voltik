package com.voltikhealth.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.voltikhealth.app.domain.DexcomAnswer

/**
 * Where the browser comes back after the Dexcom sign-in. It shows nothing: it takes the answer
 * to the app that was already open, which also closes the browser tab that was over it.
 */
class DexcomReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java).setData(intent.data)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}

/**
 * The answer of Dexcom that opened the app, once: [intent] stays with the activity when Android
 * rebuilds it. Any app or page can send one, so it is never trusted here: the API only accepts
 * the answer to a sign-in that this same person started.
 */
internal fun dexcomAnswer(intent: Intent?): DexcomAnswer? {
    val uri = intent?.data?.takeIf { it.isHierarchical && it.host == "dexcom" } ?: return null
    intent.data = null
    return DexcomAnswer(uri.getQueryParameter("code"), uri.getQueryParameter("state"))
}
