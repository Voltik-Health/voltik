package com.voltikhealth.app.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.voltikhealth.app.BuildConfig

/** Why Google sign-in did not give us a token. */
enum class GoogleSignInFailure {
    /** The person closed the Google sheet: not an error, show nothing. */
    Cancelled,
    /** No Google account on the phone, or Google Play services missing. */
    NoAccount,
    /** This build has no OAuth client id (see README, "Google sign-in"). */
    NotConfigured,
    Other,
}

class GoogleSignInException(val failure: GoogleSignInFailure, cause: Throwable? = null) : Exception(failure.name, cause)

/**
 * Asks Android's Credential Manager for a Google ID token, which the API checks
 * with Google (POST /v1/auth/google). The token's audience is our "Web
 * application" OAuth client id, the one the API lists in GOOGLE_CLIENT_IDS.
 * Needs an Activity context: the Google sheet is shown over it.
 */
suspend fun requestGoogleIdToken(activityContext: Context, serverClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID): Result<String> {
    if (serverClientId.isBlank()) return Result.failure(GoogleSignInException(GoogleSignInFailure.NotConfigured))
    val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            Result.success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            Result.failure(GoogleSignInException(GoogleSignInFailure.Other))
        }
    } catch (e: GetCredentialCancellationException) {
        Result.failure(GoogleSignInException(GoogleSignInFailure.Cancelled, e))
    } catch (e: NoCredentialException) {
        Result.failure(GoogleSignInException(GoogleSignInFailure.NoAccount, e))
    } catch (e: GetCredentialException) {
        Result.failure(GoogleSignInException(GoogleSignInFailure.Other, e))
    }
}
