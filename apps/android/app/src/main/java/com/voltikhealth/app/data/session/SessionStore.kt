package com.voltikhealth.app.data.session

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant

/** How the app is being used: with the real API or with the built-in example data. */
enum class SessionMode { Api, Demo }

/** [demoRole] is the profile picked on the sign-in screen for the example data. */
data class Session(val token: String?, val mode: SessionMode, val expiresAt: Instant?, val demoRole: Role = Role.Patient) {
    fun isValid(now: Instant): Boolean = when (mode) {
        SessionMode.Demo -> true
        SessionMode.Api -> token != null && (expiresAt == null || expiresAt.isAfter(now))
    }
}

/**
 * The few things the app remembers between launches: the session (token encrypted
 * with [TokenCipher]), the theme, and this phone's push token id. Kept in DataStore,
 * which writes atomically and never blocks the UI thread.
 */
class SessionStore(private val store: DataStore<Preferences>, private val cipher: TokenCipher) {
    /** Kept in memory so the HTTP interceptor can read it without touching the disk. */
    @Volatile var currentToken: String? = null
        private set

    val session: Flow<Session?> = store.data.map { p ->
        val mode = p[MODE]?.let { runCatching { SessionMode.valueOf(it) }.getOrNull() } ?: return@map null
        val token = p[TOKEN]?.let(cipher::decrypt)
        if (mode == SessionMode.Api && token == null) return@map null
        currentToken = token
        val role = p[DEMO_ROLE]?.let { runCatching { Role.valueOf(it) }.getOrNull() } ?: Role.Patient
        Session(token, mode, p[EXPIRES]?.let { runCatching { Instant.parse(it) }.getOrNull() }, role)
    }

    val themeMode: Flow<ThemeMode> = store.data.map { p ->
        p[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System
    }

    /** Throws [AppError.Server] if the Keystore cannot encrypt (rare, broken devices): sign-in then fails visibly. */
    suspend fun saveApiSession(token: String, expiresAt: Instant?) {
        val sealed = try {
            cipher.encrypt(token)
        } catch (e: Exception) {
            throw AppError.Server
        }
        currentToken = token
        store.edit {
            it[MODE] = SessionMode.Api.name
            it[TOKEN] = sealed
            if (expiresAt != null) it[EXPIRES] = expiresAt.toString() else it.remove(EXPIRES)
        }
    }

    suspend fun startDemo(role: Role = Role.Patient) {
        currentToken = null
        store.edit {
            it[MODE] = SessionMode.Demo.name
            it[DEMO_ROLE] = role.name
            it.remove(TOKEN)
            it.remove(EXPIRES)
        }
    }

    suspend fun clear() {
        currentToken = null
        store.edit {
            it.remove(MODE)
            it.remove(TOKEN)
            it.remove(EXPIRES)
            it.remove(DEMO_ROLE)
            it.remove(PUSH_TOKEN_ID)
        }
    }

    suspend fun setTheme(mode: ThemeMode) = store.edit { it[THEME] = mode.name }

    suspend fun pushTokenId(): String? = store.data.first()[PUSH_TOKEN_ID]

    suspend fun setPushTokenId(id: String?) = store.edit {
        if (id == null) it.remove(PUSH_TOKEN_ID) else it[PUSH_TOKEN_ID] = id
    }

    private companion object {
        val MODE = stringPreferencesKey("session_mode")
        val TOKEN = stringPreferencesKey("session_token")
        val EXPIRES = stringPreferencesKey("session_expires_at")
        val THEME = stringPreferencesKey("theme_mode")
        val PUSH_TOKEN_ID = stringPreferencesKey("push_token_id")
        val DEMO_ROLE = stringPreferencesKey("demo_role")
    }
}
