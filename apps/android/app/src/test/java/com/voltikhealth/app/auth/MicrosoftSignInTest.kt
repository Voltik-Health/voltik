package com.voltikhealth.app.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import net.openid.appauth.AppAuthConfiguration
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.RedirectUriReceiverActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MicrosoftSignInTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val server = MockWebServer()
    private val redirect = microsoftRedirectUri("com.voltikhealth.app.staging", byteArrayOf(1, 2, 3))
    private val signIn by lazy {
        // AppAuth's address is Microsoft's; only the connection goes to the mock server.
        val toMock = AppAuthConfiguration.Builder()
            .setConnectionBuilder { uri -> URL(server.url(uri.path!!).toString()).openConnection() as HttpURLConnection }
            .build()
        MicrosoftSignIn(context, "client", { redirect }, toMock)
    }

    @Before fun start() = server.start()
    @After fun stop() { signIn.close(); server.close() }

    private fun failureOf(result: Result<*>) = (result.exceptionOrNull() as MicrosoftSignInException).failure

    /** AppAuth answers on the main looper, so the test has to turn it. */
    private fun idToken(result: Intent?): Result<String> {
        val answer = CoroutineScope(Dispatchers.Unconfined).async { signIn.idToken(result) }
        val end = System.currentTimeMillis() + 10_000
        while (!answer.isCompleted && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
        return answer.getCompleted()
    }

    private fun jwt(request: AuthorizationRequest, nonce: String? = request.nonce, audience: String = "client"): String {
        val now = System.currentTimeMillis() / 1000
        fun part(s: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
        return part("""{"alg":"RS256","typ":"JWT"}""") + "." +
            part("""{"iss":"https://login.microsoftonline.com/t/v2.0","sub":"s","aud":"$audience","iat":$now,"exp":${now + 3600},"nonce":"$nonce"}""") + ".sig"
    }

    private fun tokens(idToken: String) = MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
        .body("""{"token_type":"Bearer","access_token":"a","expires_in":3600,"id_token":"$idToken"}""").build()

    private fun answered(request: AuthorizationRequest): Intent =
        AuthorizationResponse.Builder(request).setState(request.state).setAuthorizationCode("the-code").build().toIntent()

    @Test fun `asks Microsoft for a code with PKCE, state and nonce`() {
        val uri = signIn.authorizationRequest(redirect).toUri()
        assertEquals("login.microsoftonline.com", uri.host)
        assertEquals("/common/oauth2/v2.0/authorize", uri.path)
        assertEquals("code", uri.getQueryParameter("response_type"))
        assertEquals("client", uri.getQueryParameter("client_id"))
        assertEquals("openid profile email", uri.getQueryParameter("scope"))
        assertEquals("select_account", uri.getQueryParameter("prompt"))
        assertEquals("S256", uri.getQueryParameter("code_challenge_method"))
        assertEquals(redirect.toString(), uri.getQueryParameter("redirect_uri"))
        listOf("code_challenge", "state", "nonce").forEach { assertNotNull(it, uri.getQueryParameter(it)) }
    }

    @Test fun `the redirect is the one the Azure portal shows for the signature hash`() {
        // SHA-1 of "abc" in Base64 is qZk+NkcGgWq6PiVxeFDCbJzQ2J0=
        assertEquals(
            "msauth://com.voltikhealth.app/qZk%2BNkcGgWq6PiVxeFDCbJzQ2J0%3D",
            microsoftRedirectUri("com.voltikhealth.app", "abc".toByteArray()).toString(),
        )
    }

    @Test fun `Microsoft's answer comes back to this app`() {
        val back = Intent(Intent.ACTION_VIEW, Uri.parse("msauth://${context.packageName}/hash%3D?code=c&state=s"))
            .addCategory(Intent.CATEGORY_BROWSABLE).addCategory(Intent.CATEGORY_DEFAULT)
        val found = context.packageManager.queryIntentActivities(back, 0).map { it.activityInfo.name }
        assertEquals(listOf(RedirectUriReceiverActivity::class.java.name), found)
        val other = Intent(back).setData(Uri.parse("msauth://com.another.app/hash"))
        assertTrue(context.packageManager.queryIntentActivities(other, 0).isEmpty())
    }

    @Test fun `exchanges the code for the ID token, without a secret`() {
        val request = signIn.authorizationRequest(redirect)
        val token = jwt(request)
        server.enqueue(tokens(token))
        assertEquals(token, idToken(answered(request)).getOrThrow())
        val sent = server.takeRequest()
        assertEquals("/common/oauth2/v2.0/token", sent.url.encodedPath)
        val body = sent.body!!.utf8()
        listOf("grant_type=authorization_code", "code=the-code", "code_verifier=${request.codeVerifier}", "client_id=client").forEach { assertTrue("$it in $body", body.contains(it)) }
        assertTrue(!body.contains("client_secret"))
    }

    @Test fun `refuses a token of another sign-in or another app`() {
        val request = signIn.authorizationRequest(redirect)
        server.enqueue(tokens(jwt(request, nonce = "another")))
        assertEquals(MicrosoftSignInFailure.Other, failureOf(idToken(answered(request))))
        server.enqueue(tokens(jwt(request, audience = "another-app")))
        assertEquals(MicrosoftSignInFailure.Other, failureOf(idToken(answered(request))))
    }

    @Test fun `tells a wrong registration from no network`() {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"invalid_grant","error_description":"AADSTS70008"}""").build())
        assertEquals(MicrosoftSignInFailure.Other, failureOf(idToken(answered(signIn.authorizationRequest(redirect)))))
        val offline = signIn.authorizationRequest(redirect)
        server.close()
        assertEquals(MicrosoftSignInFailure.Offline, failureOf(idToken(answered(offline))))
    }

    @Test fun `closing the browser or refusing is not an error`() {
        listOf(
            null,
            AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW.toIntent(),
            AuthorizationException.AuthorizationRequestErrors.ACCESS_DENIED.toIntent(),
        ).forEach { assertEquals(MicrosoftSignInFailure.Cancelled, failureOf(idToken(it))) }
        assertEquals(MicrosoftSignInFailure.Other, failureOf(idToken(AuthorizationException.AuthorizationRequestErrors.STATE_MISMATCH.toIntent())))
    }

    @Test fun `says why it cannot open the page`() {
        assertEquals(MicrosoftSignInFailure.NotConfigured, failureOf(MicrosoftSignIn(context, "", { redirect }).request()))
        assertEquals(MicrosoftSignInFailure.Other, failureOf(MicrosoftSignIn(context, "client", { null }).request()))
        assertEquals(MicrosoftSignInFailure.NoBrowser, failureOf(signIn.request()))
        assertNull(server.takeRequest(10, java.util.concurrent.TimeUnit.MILLISECONDS))
    }
}
