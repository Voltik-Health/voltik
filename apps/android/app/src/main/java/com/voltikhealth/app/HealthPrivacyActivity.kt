package com.voltikhealth.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.kit.BackHeader
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.ScrollBody
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme

/**
 * Why Voltik reads health data: Health Connect opens it from its permission dialog,
 * and refuses to ask at all in an app without it. Anyone can open it, also signed
 * out, so it only shows text and the link to the website's policy.
 */
class HealthPrivacyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VoltikTheme(ThemeMode.System) {
                Surface(Modifier.fillMaxSize(), color = VoltikTheme.colors.background, contentColor = VoltikTheme.colors.textPrimary) { HealthPrivacy { finish() } }
            }
        }
    }
}

@Composable
internal fun HealthPrivacy(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    Column(Modifier.safeDrawingPadding()) {
        BackHeader(stringResource(R.string.health_privacy_title)) { onBack() }
        ScrollBody {
            Body(stringResource(R.string.health_privacy_what), Modifier.padding(bottom = 14.dp))
            Body(stringResource(R.string.health_privacy_why), Modifier.padding(bottom = 14.dp))
            Body(stringResource(R.string.health_privacy_choice), Modifier.padding(bottom = 14.dp))
            Note(VoltikIcons.Lock, stringResource(R.string.health_privacy_company))
            VButton(
                stringResource(R.string.auth_privacy), { uri.openUri(BuildConfig.WEB_BASE_URL + "privacidade") },
                variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Shield,
            )
        }
    }
}
