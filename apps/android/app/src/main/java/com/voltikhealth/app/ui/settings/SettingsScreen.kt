package com.voltikhealth.app.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.voltikhealth.app.AppContainer
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.R
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.ui.common.ScreenHeader
import com.voltikhealth.app.ui.common.SelectableOption
import com.voltikhealth.app.ui.common.errorText
import com.voltikhealth.app.ui.components.AlertBanner
import com.voltikhealth.app.ui.components.BannerKind
import com.voltikhealth.app.ui.components.ButtonSize
import com.voltikhealth.app.ui.components.ButtonVariant
import com.voltikhealth.app.ui.components.VoltikButton
import com.voltikhealth.app.ui.components.VoltikCard
import com.voltikhealth.app.ui.components.VoltikListRow
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.onboarding.diabetesLabel
import com.voltikhealth.app.ui.onboarding.therapyLabel
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.RootViewModel
import com.voltikhealth.app.ui.theme.ThemeMode
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(ready: RootState.Ready, root: RootViewModel, container: AppContainer) {
    val context = LocalContext.current
    val theme by root.theme.collectAsStateWithLifecycle()
    var devices by remember { mutableStateOf<List<Device>>(emptyList()) }
    var notificationsOn by remember { mutableStateOf(Notifications.canPost(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ready.repos) { devices = ready.repos.devices.devices().getOrNull().orEmpty() }
    // The person may change notifications in Android settings and come back.
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { notificationsOn = Notifications.canPost(context) } }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsOn = Notifications.canPost(context) }
    val currentLanguage = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').ifBlank { null }

    SettingsContent(
        user = ready.user,
        patient = ready.patient,
        mode = ready.mode,
        devices = devices,
        theme = theme,
        language = currentLanguage,
        notificationsOn = notificationsOn,
        onTheme = root::setTheme,
        onLanguage = { tag ->
            AppCompatDelegate.setApplicationLocales(if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
        },
        onEnableNotifications = {
            if (Build.VERSION.SDK_INT >= 33 && !notificationsOn &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        },
        onSignOut = root::signOut,
        onDeleteAccount = root::deleteAccount,
    )
}

@Composable
fun SettingsContent(
    user: User,
    patient: Patient,
    mode: SessionMode,
    devices: List<Device>,
    theme: ThemeMode,
    language: String?,
    notificationsOn: Boolean,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (String?) -> Unit,
    onEnableNotifications: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: suspend () -> Result<Unit>,
) {
    val c = VoltikTheme.colors
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<Throwable?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ScreenHeader(stringResource(R.string.tab_profile), mode)

            VoltikCard {
                VoltikListRow(title = user.fullName, subtitle = user.email, icon = VoltikIcons.User)
            }

            Section(stringResource(R.string.settings_health)) {
                VoltikListRow(stringResource(R.string.field_diabetes_type), subtitle = patient.diabetesType?.let { diabetesLabel(it) } ?: "—", icon = VoltikIcons.Drop, divider = true)
                VoltikListRow(stringResource(R.string.field_therapy), subtitle = patient.therapy?.let { therapyLabel(it) } ?: stringResource(R.string.not_set), icon = VoltikIcons.Heart, divider = true)
                VoltikListRow(
                    stringResource(R.string.settings_target),
                    subtitle = stringResource(R.string.settings_target_value, patient.thresholds.targetMin, patient.thresholds.targetMax),
                    icon = VoltikIcons.Target,
                )
                Text(stringResource(R.string.settings_target_note), style = VoltikTheme.type.caption, color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
            }

            Section(stringResource(R.string.devices_title)) {
                if (devices.isEmpty()) {
                    Text(stringResource(R.string.devices_none), style = VoltikTheme.type.bodyMd, color = c.textSecondary, modifier = Modifier.padding(vertical = 8.dp))
                }
                devices.forEachIndexed { i, d ->
                    VoltikListRow(d.model, subtitle = deviceStatusLabel(d.status), icon = deviceIcon(d.kind), divider = i < devices.lastIndex)
                }
            }

            Section(stringResource(R.string.settings_notifications)) {
                VoltikListRow(
                    stringResource(R.string.settings_alerts),
                    subtitle = stringResource(if (notificationsOn) R.string.settings_alerts_on else R.string.settings_alerts_off),
                    icon = VoltikIcons.Bell,
                    onClick = onEnableNotifications,
                )
                if (!notificationsOn) {
                    AlertBanner(BannerKind.Warning, stringResource(R.string.settings_alerts_warning))
                }
            }

            Section(stringResource(R.string.settings_appearance)) {
                SelectableOption(stringResource(R.string.theme_system), theme == ThemeMode.System, { onTheme(ThemeMode.System) }, icon = VoltikIcons.Refresh)
                SelectableOption(stringResource(R.string.theme_light), theme == ThemeMode.Light, { onTheme(ThemeMode.Light) }, icon = VoltikIcons.Sun)
                SelectableOption(stringResource(R.string.theme_dark), theme == ThemeMode.Dark, { onTheme(ThemeMode.Dark) }, icon = VoltikIcons.Moon)
            }

            Section(stringResource(R.string.settings_language)) {
                SelectableOption(stringResource(R.string.language_system), language == null, { onLanguage(null) }, icon = VoltikIcons.Globe)
                SelectableOption("Português", language == "pt", { onLanguage("pt-PT") })
                SelectableOption("English", language == "en", { onLanguage("en") })
            }

            Section(stringResource(R.string.settings_privacy)) {
                VoltikListRow(stringResource(R.string.link_terms), icon = VoltikIcons.Doc, onClick = { uri.openUri(BuildConfig.WEB_BASE_URL + "termos") }, divider = true)
                VoltikListRow(stringResource(R.string.link_privacy), icon = VoltikIcons.Shield, onClick = { uri.openUri(BuildConfig.WEB_BASE_URL + "privacidade") })
            }

            VoltikCard {
                VoltikListRow(stringResource(R.string.action_sign_out), icon = VoltikIcons.Logout, onClick = onSignOut, divider = mode == SessionMode.Api)
                if (mode == SessionMode.Api) {
                    VoltikListRow(stringResource(R.string.delete_account), subtitle = stringResource(R.string.delete_account_sub), icon = VoltikIcons.Trash, destructive = true, onClick = { confirmDelete = true })
                }
            }
            deleteError?.let { val t = errorText(it); AlertBanner(BannerKind.Warning, t.title, message = t.message) }

            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = VoltikTheme.type.caption,
                color = c.textMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            icon = { androidx.compose.material3.Icon(VoltikIcons.Trash, null, tint = c.low.fg) },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                VoltikButton(
                    stringResource(R.string.delete_confirm_action),
                    {
                        deleting = true
                        deleteError = null
                        scope.launch {
                            onDeleteAccount().onFailure { deleteError = it }
                            deleting = false
                            confirmDelete = false
                        }
                    },
                    variant = ButtonVariant.Danger,
                    size = ButtonSize.Medium,
                    loading = deleting,
                )
            },
            dismissButton = { TextButton({ confirmDelete = false }, enabled = !deleting) { Text(stringResource(R.string.action_cancel)) } },
            containerColor = c.surface,
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    VoltikCard {
        Text(title, Modifier.semantics { heading() }.padding(bottom = 4.dp), style = VoltikTheme.type.h3, color = VoltikTheme.colors.textPrimary)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

fun deviceIcon(kind: DeviceKind): ImageVector = when (kind) {
    DeviceKind.Smartwatch, DeviceKind.Smartband -> VoltikIcons.Watch
    DeviceKind.Glucometer -> VoltikIcons.Drop
    else -> VoltikIcons.Sensor
}

@Composable
fun deviceStatusLabel(status: DeviceStatus): String = stringResource(
    when (status) {
        DeviceStatus.Active -> R.string.device_active
        DeviceStatus.Disconnected -> R.string.device_disconnected
        DeviceStatus.WarmingUp -> R.string.device_warming_up
        DeviceStatus.Expired -> R.string.device_expired
        DeviceStatus.Replaced -> R.string.device_replaced
        DeviceStatus.Unknown -> R.string.device_unknown
    },
)
