package com.voltikhealth.app.auth

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import com.voltikhealth.app.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import net.openid.appauth.AppAuthConfiguration
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import java.security.MessageDigest
import java.util.Base64
import kotlin.coroutines.resume

/** Why Microsoft sign-in did not give us a token. */
enum class MicrosoftSignInFailure {
    /** The person closed the browser or said no: not an error, show nothing. */
    Cancelled,
    /** This build has no Microsoft client id (see README, "Microsoft sign-in"). */
    NotConfigured,
    NoBrowser,
    Offline,
    Other,
}

class MicrosoftSignInException(val failure: MicrosoftSignInFailure, cause: Throwable? = null) : Exception(failure.name, cause)

/**
 * Gets a Microsoft ID token, which the API checks with Microsoft (POST /v1/auth/microsoft).
 * The person signs in on Microsoft's own page, in the browser: the app never sees the
 * password. AppAuth (OpenID Foundation) does the authorization code flow with PKCE, and
 * checks the state, the nonce and who the token is for.
 *
 * AppAuth and not MSAL: MSAL brings over 30 libraries and a Maven repository of its own,
 * for features (shared device, broker, token cache) that one ID token does not need.
 *
 * Usage: launch [request], then give the activity result to [idToken]. Call [close] at the end.
 */
class MicrosoftSignIn(
    private val context: Context,
    private val clientId: String = BuildConfig.MICROSOFT_CLIENT_ID,
    private val redirectUri: () -> Uri? = { signingCertificate(context)?.let { microsoftRedirectUri(context.packageName, it) } },
    private val appAuth: AppAuthConfiguration = AppAuthConfiguration.DEFAULT,
) : AutoCloseable {
    private var service: AuthorizationService? = null

    /** The intent that opens Microsoft's sign-in page. */
    fun request(): Result<Intent> {
        if (clientId.isBlank()) return failure(MicrosoftSignInFailure.NotConfigured)
        val redirect = redirectUri() ?: return failure(MicrosoftSignInFailure.Other)
        return try {
            Result.success(service().getAuthorizationRequestIntent(authorizationRequest(redirect)))
        } catch (e: ActivityNotFoundException) {
            failure(MicrosoftSignInFailure.NoBrowser, e)
        }
    }

    internal fun authorizationRequest(redirect: Uri): AuthorizationRequest =
        AuthorizationRequest.Builder(ENDPOINTS, clientId, ResponseTypeValues.CODE, redirect)
            .setScopes("openid", "profile", "email")
            // Always ask which account: the browser may be signed in with a work account.
            .setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
            .build()

    /** Exchanges what the browser brought back for the ID token. */
    suspend fun idToken(result: Intent?): Result<String> {
        if (result == null) return failure(MicrosoftSignInFailure.Cancelled)
        val response = AuthorizationResponse.fromIntent(result)
            ?: return failure(AuthorizationException.fromIntent(result))
        return suspendCancellableCoroutine { next ->
            service().performTokenRequest(response.createTokenExchangeRequest()) { tokens, error ->
                val idToken = tokens?.idToken
                if (next.isActive) next.resume(if (idToken != null) Result.success(idToken) else failure(error))
            }
        }
    }

    override fun close() {
        service?.dispose()
        service = null
    }

    private fun service() = service ?: AuthorizationService(context, appAuth).also { service = it }

    private fun failure(why: MicrosoftSignInFailure, cause: Throwable? = null): Result<Nothing> =
        Result.failure(MicrosoftSignInException(why, cause))

    private fun failure(e: AuthorizationException?): Result<Nothing> {
        // Microsoft's own error code (AADSTS...), to find a wrong registration. Never a token.
        if (BuildConfig.DEBUG && e != null) Log.w("MicrosoftSignIn", "${e.type}/${e.code} ${e.error}: ${e.errorDescription}")
        return failure(
            when (e) {
                null -> MicrosoftSignInFailure.Other
                AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW,
                AuthorizationException.GeneralErrors.PROGRAM_CANCELED_AUTH_FLOW,
                AuthorizationException.AuthorizationRequestErrors.ACCESS_DENIED,
                -> MicrosoftSignInFailure.Cancelled
                AuthorizationException.GeneralErrors.NETWORK_ERROR -> MicrosoftSignInFailure.Offline
                else -> MicrosoftSignInFailure.Other
            },
            e,
        )
    }

    private companion object {
        /** "common": personal accounts and those of any organisation, as the API accepts. */
        val ENDPOINTS = AuthorizationServiceConfiguration(
            "https://login.microsoftonline.com/common/oauth2/v2.0/authorize".toUri(),
            "https://login.microsoftonline.com/common/oauth2/v2.0/token".toUri(),
        )
    }
}

/**
 * Where Microsoft sends the person back to: `msauth://<app id>/<signature hash>`, as the
 * Azure portal writes it. The hash is the SHA-1 of the certificate that signs the build, in
 * Base64, so each signing key has to be in the app registration.
 */
internal fun microsoftRedirectUri(packageName: String, certificate: ByteArray): Uri {
    val hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(certificate))
    return "msauth://$packageName/${Uri.encode(hash)}".toUri()
}

private fun signingCertificate(context: Context): ByteArray? =
    context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        .signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
