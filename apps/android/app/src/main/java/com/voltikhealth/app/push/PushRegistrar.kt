package com.voltikhealth.app.push

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.data.session.SessionMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** The address pushes are sent to on this phone. The tests have their own, as Firebase does not run there. */
interface PushTokens {
    /** Null when there is none: also in builds without google-services.json. */
    suspend fun current(): String?
    suspend fun delete()
}

/**
 * Keeps the API told about this phone's push token: after sign-in, when Firebase
 * rotates it, and ([forgetPhone]) on sign-out and account deletion. Does nothing
 * in demo sessions or without a token.
 */
class PushRegistrar(private val container: AppContainer) {
    /** Registers the current token. Failures are ignored: the next launch tries again. */
    suspend fun sync() {
        container.pushTokens.current()?.let { register(it) }
    }

    suspend fun register(token: String) {
        val session = container.session.session.first() ?: return
        if (session.mode != SessionMode.Api) return
        container.repositories(SessionMode.Api).push.register(token).onSuccess { container.session.setPushTokenId(it) }
    }

    /**
     * Sign-out or account deletion: this phone must stop getting the account's
     * alerts. [tellApi] (sign-out, while the session still works) also asks the
     * API to drop the token; that call can fail offline, so the FCM token itself
     * is deleted too. Firebase retries the deletion when the network returns, and
     * the API then gets UNREGISTERED from FCM and deactivates the token (DVT-79).
     * Not used when a session only expires: see SessionStore.clear.
     */
    suspend fun forgetPhone(tellApi: Boolean) {
        val id = container.session.pushTokenId()
        if (tellApi && id != null) container.repositories(SessionMode.Api).push.unregister(id)
        container.session.setPushTokenId(null)
        container.pushTokens.delete()
    }
}

/**
 * The FCM registration token. FCM 26 prefers register()/onRegistered with Firebase
 * Installation IDs, but the API (DVT-79) sends to registration tokens. Moving to FIDs
 * needs both sides to change together, so we keep the token API until then.
 */
@Suppress("DEPRECATION")
class FirebaseTokens(private val context: Context) : PushTokens {
    private val ready: Boolean get() = BuildConfig.FIREBASE_CONFIGURED && FirebaseApp.getApps(context).isNotEmpty()

    override suspend fun current(): String? = if (!ready) null else suspendCancellableCoroutine { cont ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            cont.resume(if (task.isSuccessful) task.result else null)
        }
    }

    /** Waits a few seconds at most: offline, Firebase finishes the deletion later by itself. */
    override suspend fun delete() {
        if (!ready) return
        withTimeoutOrNull(DELETE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                FirebaseMessaging.getInstance().deleteToken().addOnCompleteListener { if (cont.isActive) cont.resume(Unit) }
            }
        }
    }

    private companion object {
        const val DELETE_TIMEOUT_MS = 5_000L
    }
}
