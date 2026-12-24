package com.voltikhealth.app.ui.root

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.ui.auth.OnboardingScreen
import com.voltikhealth.app.ui.auth.SignInScreen
import com.voltikhealth.app.ui.auth.SplashScreen
import com.voltikhealth.app.ui.common.firstName
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.EmptyState
import com.voltikhealth.app.ui.kit.ErrorState
import com.voltikhealth.app.ui.kit.ToastHost
import com.voltikhealth.app.ui.kit.Toaster
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.currentLocale
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

/** Picks the part of the app that matches [RootViewModel.state]. */
@Composable
fun VoltikApp(
    root: RootViewModel,
    container: AppContainer,
    openAlertId: String? = null,
    onAlertOpened: () -> Unit = {},
) {
    AppLanguage.english = currentLocale().language == "en"
    val state by root.state.collectAsStateWithLifecycle()
    val toaster = remember { Toaster() }
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize(), color = VoltikTheme.colors.background, contentColor = VoltikTheme.colors.textPrimary) {
        AnimatedContent(
            targetState = state,
            contentKey = { if (it is RootState.Ready) "ready-${it.role}-${it.mode}" else it::class },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "root",
        ) { s ->
            when (s) {
                RootState.Loading -> SplashScreen()
                is RootState.SignedOut -> ToastHost(toaster, bottom = 32.dp) {
                    SignInScreen(notice = s.notice, onGoogleToken = root::signInWithGoogle, onMicrosoftToken = root::signInWithMicrosoft, onDemo = root::startDemo)
                }
                is RootState.LoadFailed -> Box(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
                    ErrorState(s.error, root::retry)
                }
                is RootState.Onboarding -> OnboardingScreen(firstName = s.user.firstName, onSubmit = root::completeOnboarding, onSignOut = root::signOut,
                    onPlan = { plan -> scope.launch { container.session.updatePrefs { it.copy(planLow = plan) } } })
                is RootState.RoleNotAvailable -> Box(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.role_soon_title), stringResource(R.string.role_soon_body), icon = VoltikIcons.Users) {
                        VButton(stringResource(R.string.action_sign_out), root::signOut, variant = BtnVariant.Soft, icon = VoltikIcons.Logout)
                    }
                }
                is RootState.Ready -> {
                    val online by container.connectivity.online.collectAsStateWithLifecycle(initialValue = true)
                    val theme by root.theme.collectAsStateWithLifecycle()
                    // Null until the first read: the app waits a moment instead of showing the wrong choices.
                    val prefs by container.session.prefs.collectAsStateWithLifecycle(initialValue = null)
                    prefs?.let { p ->
                        AppShell(
                            s, root, container.clock, online, theme, openAlertId = openAlertId, onAlertOpened = onAlertOpened,
                            prefs = p, onPrefs = { change -> scope.launch { container.session.updatePrefs(change) } },
                        )
                    }
                }
            }
        }
    }
}
