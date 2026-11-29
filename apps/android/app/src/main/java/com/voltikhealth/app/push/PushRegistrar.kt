package com.voltikhealth.app.push

import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.data.session.SessionMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Keeps the API told about this phone's push token: after sign-in, when Firebase
 * rotates it, and (unregister) before sign-out. Does nothing in demo sessions or
 * in builds without google-services.json.
 */
class PushRegistrar(private val container: AppContainer) {
    private val firebaseReady: Boolean
        get() = BuildConfig.FIREBASE_CONFIGURED && FirebaseApp.getApps(container.appContext).isNotEmpty()

    /** Registers the current token. Failures are ignored: the next launch tries again. */
    suspend fun sync() {
        if (!firebaseReady) return
        currentToken()?.let { register(it) }
    }

    suspend fun register(token: String) {
        val session = container.session.session.first() ?: return
        if (session.mode != SessionMode.Api) return
        container.repositories(SessionMode.Api).push.register(token).onSuccess { container.session.setPushTokenId(it) }
    }

    /** Called before sign-out so the old account stops getting this phone's alerts. */
    suspend fun unregister() {
        val id = container.session.pushTokenId() ?: return
        container.repositories(SessionMode.Api).push.unregister(id)
        container.session.setPushTokenId(null)
    }

    // FCM 26 prefers register()/onRegistered with Firebase Installation IDs, but the
    // API (DVT-79) sends to FCM registration tokens. Moving to FIDs needs both sides
    // to change together, so we keep the token API until then.
    @Suppress("DEPRECATION")
    private suspend fun currentToken(): String? = suspendCancellableCoroutine { cont ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            cont.resume(if (task.isSuccessful) task.result else null)
        }
    }
}
