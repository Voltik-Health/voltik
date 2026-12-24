package com.voltikhealth.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.voltikhealth.app.push.Notifications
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
private const val ASKED = "asked_notifications"

class MainActivity : AppCompatActivity() {
    private val root: RootViewModel by viewModels {
        viewModelFactory { initializer { RootViewModel((application as VoltikApplication).container) } }
    }
    private var pendingAlertId by mutableStateOf<String?>(null)
    private var askedNotifications = false
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(ASKED, askedNotifications)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { root.state.value == RootState.Loading && !root.hasShownContent }
        super.onCreate(savedInstanceState)
        askedNotifications = savedInstanceState?.getBoolean(ASKED) == true
        consumeIntent(intent)
        setContent {
            val state by root.state.collectAsStateWithLifecycle()
            val theme = root.theme.collectAsStateWithLifecycle().value
            val dark = when (theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // Request POST_NOTIFICATIONS at runtime on Android 13+ once signed in so critical alerts can be shown.
            LaunchedEffect(state is RootState.Ready) {
                if (state is RootState.Ready && !askedNotifications && Build.VERSION.SDK_INT >= 33) {
                    askedNotifications = true
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            // Draw behind the status and navigation bars, with icons that stay readable
            // when the in-app theme differs from the phone's.
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            VoltikTheme(theme) {
                VoltikApp(
                    root = root,
                    container = (application as VoltikApplication).container,
                    openAlertId = pendingAlertId,
                    onAlertOpened = { pendingAlertId = null },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        root.syncDevices()
    }

    override fun onResume() {
        super.onResume()
        // Re-submits the channels: once the person grants "Não incomodar" access in the
        // system settings, Android applies the critical channel's bypass on this call.
        Notifications.createChannels(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        intent?.getStringExtra(Notifications.EXTRA_ALERT_ID)?.takeIf { it.isNotBlank() }?.let {
            pendingAlertId = it
            intent.removeExtra(Notifications.EXTRA_ALERT_ID)
        }
    }
}
