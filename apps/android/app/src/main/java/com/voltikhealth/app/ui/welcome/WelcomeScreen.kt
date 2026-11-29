package com.voltikhealth.app.ui.welcome

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.R
import com.voltikhealth.app.auth.GoogleSignInException
import com.voltikhealth.app.auth.GoogleSignInFailure
import com.voltikhealth.app.auth.requestGoogleIdToken
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.components.AlertBanner
import com.voltikhealth.app.ui.components.BannerKind
import com.voltikhealth.app.ui.components.ButtonSize
import com.voltikhealth.app.ui.components.ButtonVariant
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.root.Notice
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

/** What went wrong with the last sign-in attempt, if anything. */
private enum class SignInProblem { NotConfigured, NoAccount, Offline, AccountDisabled, Failed }

/**
 * First screen when nobody is signed in: logo, one sentence about the app, and
 * "Continuar com Google". The staging app also offers example data, so testers
 * can see every screen before the backend has readings (DVT-79).
 */
@Composable
fun WelcomeScreen(
    notice: Notice?,
    onGoogleToken: suspend (String) -> Result<Unit>,
    onExploreDemo: () -> Unit,
    demoAllowed: Boolean = BuildConfig.DEMO_ALLOWED,
) {
    val c = VoltikTheme.colors
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<SignInProblem?>(null) }

    fun signIn() {
        loading = true
        problem = null
        scope.launch {
            val token = requestGoogleIdToken(context)
            problem = token.fold(
                onSuccess = { idToken ->
                    onGoogleToken(idToken).exceptionOrNull()?.let {
                        when {
                            it is AppError.Offline -> SignInProblem.Offline
                            it is AppError.Rejected && it.code in setOf("account_disabled", "account_pending_deletion") -> SignInProblem.AccountDisabled
                            else -> SignInProblem.Failed
                        }
                    }
                },
                onFailure = {
                    when ((it as? GoogleSignInException)?.failure) {
                        GoogleSignInFailure.Cancelled -> null
                        GoogleSignInFailure.NotConfigured -> SignInProblem.NotConfigured
                        GoogleSignInFailure.NoAccount -> SignInProblem.NoAccount
                        else -> SignInProblem.Failed
                    }
                },
            )
            loading = false
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(32.dp))
            Image(painterResource(R.drawable.voltik_logo), contentDescription = null, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(20.dp))
            Text("Voltik", style = VoltikTheme.type.h2, color = c.textPrimary)
            Spacer(Modifier.height(28.dp))
            Text(
                stringResource(R.string.welcome_title),
                Modifier.semantics { heading() },
                style = VoltikTheme.type.displayHero,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.welcome_body), style = VoltikTheme.type.bodyLg, color = c.textSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(36.dp))

            when (notice) {
                Notice.SessionExpired -> AlertBanner(BannerKind.Info, stringResource(R.string.session_expired))
                Notice.AccountDeleted -> AlertBanner(BannerKind.Success, stringResource(R.string.account_deleted_title), message = stringResource(R.string.account_deleted_body))
                null -> {}
            }
            problem?.let {
                if (notice != null) Spacer(Modifier.height(12.dp))
                val (kind, title, body) = when (it) {
                    SignInProblem.NotConfigured -> Triple(BannerKind.Info, stringResource(R.string.signin_not_configured_title), stringResource(R.string.signin_not_configured_body))
                    SignInProblem.NoAccount -> Triple(BannerKind.Info, stringResource(R.string.signin_no_account_title), stringResource(R.string.signin_no_account_body))
                    SignInProblem.AccountDisabled -> Triple(BannerKind.Warning, stringResource(R.string.signin_disabled_title), stringResource(R.string.signin_disabled_body))
                    SignInProblem.Offline -> errorText(AppError.Offline).let { e -> Triple(BannerKind.Offline, e.title, e.message) }
                    SignInProblem.Failed -> Triple(BannerKind.Warning, stringResource(R.string.signin_failed_title), stringResource(R.string.signin_failed_body))
                }
                AlertBanner(kind, title, message = body)
            }
            if (notice != null || problem != null) Spacer(Modifier.height(20.dp))

            VoltikButton(
                text = stringResource(R.string.signin_google),
                onClick = ::signIn,
                variant = ButtonVariant.OAuth,
                icon = VoltikIcons.User,
                loading = loading,
                loadingLabel = stringResource(R.string.signin_loading),
                fullWidth = true,
            )
            if (demoAllowed) {
                Spacer(Modifier.height(12.dp))
                VoltikButton(
                    text = stringResource(R.string.demo_explore),
                    onClick = onExploreDemo,
                    variant = ButtonVariant.Ghost,
                    size = ButtonSize.Medium,
                    enabled = !loading,
                )
                Text(stringResource(R.string.demo_explore_hint), style = VoltikTheme.type.caption, color = c.textMuted, textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(32.dp))
            Text(stringResource(R.string.welcome_legal), style = VoltikTheme.type.caption, color = c.textMuted, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VoltikButton(stringResource(R.string.link_terms), { uri.openUri(BuildConfig.WEB_BASE_URL + "termos") }, variant = ButtonVariant.Ghost, size = ButtonSize.Medium)
                VoltikButton(stringResource(R.string.link_privacy), { uri.openUri(BuildConfig.WEB_BASE_URL + "privacidade") }, variant = ButtonVariant.Ghost, size = ButtonSize.Medium)
            }
        }
    }
}
