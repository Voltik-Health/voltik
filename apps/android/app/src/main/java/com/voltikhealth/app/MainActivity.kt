package com.voltikhealth.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.RootViewModel
import com.voltikhealth.app.ui.root.VoltikApp
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * The only Activity. It shows the splash screen until the session is known,
 * then hands over to Compose (VoltikApp). AppCompatActivity (not
 * ComponentActivity) so the in-app language choice also works on Android 8–12.
 */
class MainActivity : AppCompatActivity() {
    private val root: RootViewModel by viewModels {
        viewModelFactory { initializer { RootViewModel((application as VoltikApplication).container) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { root.state.value == RootState.Loading && !root.hasShownContent }
        super.onCreate(savedInstanceState)
        setContent {
            val theme = root.theme.collectAsStateWithLifecycle().value
            val dark = when (theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // Draw behind the status and navigation bars, with icons that stay readable
            // when the in-app theme differs from the phone's.
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            VoltikTheme(theme) { VoltikApp(root, (application as VoltikApplication).container) }
        }
    }
}
