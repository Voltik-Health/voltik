package com.voltikhealth.app.ui.root

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.R
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.components.ButtonVariant
import com.voltikhealth.app.ui.components.EmptyState
import com.voltikhealth.app.ui.components.ErrorState
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.onboarding.OnboardingScreen
import com.voltikhealth.app.ui.theme.VoltikTheme
import com.voltikhealth.app.ui.welcome.WelcomeScreen

/** Picks the part of the app that matches [RootViewModel.state]. */
@Composable
fun VoltikApp(root: RootViewModel, container: AppContainer) {
    val state by root.state.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = VoltikTheme.colors.background, contentColor = VoltikTheme.colors.textPrimary) {
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "root",
        ) { s ->
            when (s) {
                RootState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = VoltikTheme.colors.interactive)
                }
                is RootState.SignedOut -> WelcomeScreen(
                    notice = s.notice,
                    onGoogleToken = root::signInWithGoogle,
                    onExploreDemo = root::startDemo,
                )
                is RootState.LoadFailed -> Box(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
                    val text = errorText(s.error)
                    ErrorState(text.title, text.message) {
                        VoltikButton(stringResource(R.string.action_retry), root::retry, icon = VoltikIcons.Refresh)
                    }
                }
                is RootState.Onboarding -> OnboardingScreen(
                    firstName = s.user.firstName,
                    onSubmit = root::completeOnboarding,
                    onSignOut = root::signOut,
                )
                is RootState.RoleNotAvailable -> Box(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
                    EmptyState(
                        title = stringResource(R.string.role_soon_title),
                        message = stringResource(R.string.role_soon_body),
                        icon = VoltikIcons.Users,
                    ) {
                        VoltikButton(stringResource(R.string.action_sign_out), root::signOut, variant = ButtonVariant.Secondary, icon = VoltikIcons.Logout)
                    }
                }
                is RootState.Ready -> MainScaffold(s, root, container)
            }
        }
    }
}
