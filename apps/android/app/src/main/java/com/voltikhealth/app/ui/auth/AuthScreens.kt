package com.voltikhealth.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltikhealth.app.BuildConfig
import com.voltikhealth.app.R
import com.voltikhealth.app.auth.GoogleSignInException
import com.voltikhealth.app.auth.GoogleSignInFailure
import com.voltikhealth.app.auth.MicrosoftSignIn
import com.voltikhealth.app.auth.MicrosoftSignInException
import com.voltikhealth.app.auth.MicrosoftSignInFailure
import com.voltikhealth.app.auth.requestGoogleIdToken
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Role as UserRole
import com.voltikhealth.app.ui.common.LanguageChoice
import com.voltikhealth.app.ui.icons.VoltikIcons
import com.voltikhealth.app.ui.icons.VoltikLogo
import com.voltikhealth.app.ui.kit.Body
import com.voltikhealth.app.ui.kit.BtnVariant
import com.voltikhealth.app.ui.kit.ChoiceCard
import com.voltikhealth.app.ui.kit.Display
import com.voltikhealth.app.ui.kit.Field
import com.voltikhealth.app.ui.kit.Gap
import com.voltikhealth.app.ui.kit.IconBadge
import com.voltikhealth.app.ui.kit.LocalToaster
import com.voltikhealth.app.ui.kit.Muted
import com.voltikhealth.app.ui.kit.Note
import com.voltikhealth.app.ui.kit.Sheet
import com.voltikhealth.app.ui.kit.VButton
import com.voltikhealth.app.ui.kit.VCard
import com.voltikhealth.app.ui.kit.richText
import com.voltikhealth.app.ui.kit.s
import com.voltikhealth.app.ui.root.Notice
import com.voltikhealth.app.ui.theme.Brand
import com.voltikhealth.app.ui.theme.Manrope
import com.voltikhealth.app.ui.theme.VoltikTheme
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * The gradient splash of the prototype: logo, "Voltik" and the tagline, in white. The
 * logo grows into place and the words follow; with "remove animations" on, they are
 * simply there. A soft navy shadow keeps the white readable over the light end.
 */
@Composable
fun SplashScreen() {
    val logo = remember { Animatable(0f) }
    val words = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { logo.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        words.animateTo(1f, tween(420, delayMillis = 220))
    }
    val shadow = Shadow(Brand.Navy.copy(alpha = 0.45f), Offset(0f, 2f), 14f)
    Column(
        Modifier.fillMaxSize().background(Brand.Gradient).semantics(mergeDescendants = true) { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.graphicsLayer { val s = 0.86f + 0.14f * logo.value; scaleX = s; scaleY = s; alpha = logo.value }) { VoltikLogo(size = 112.dp) }
        Column(
            Modifier.graphicsLayer { alpha = words.value; translationY = (1f - words.value) * 12.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Voltik", style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, letterSpacing = (-0.8).sp, color = Color.White, shadow = shadow))
            Text(stringResource(R.string.splash_tagline), style = VoltikTheme.type.bodyLg.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, shadow = shadow))
        }
    }
}

/** The same four providers as the website (ADR 0005: external sign-in only). */
private enum class Provider { Google, Microsoft, Apple, Facebook }

/** Sign-up profiles, as on the website's /registar (apps/web/src/features/auth/roles.ts). */
private enum class SignupRole(val demo: UserRole) { Patient(UserRole.Patient), Caregiver(UserRole.Caregiver), Professional(UserRole.Professional) }

/**
 * "Entrar na Voltik" and "Criar conta", with the same choices and words as the website's
 * /entrar and /registar: three profiles, the code each one may have, the professional's
 * licence details, and only external accounts (no passwords). Google and Microsoft work;
 * the other providers say they are not available yet, as on the website. The staging app also
 * offers the prototype's example data, as any of the five profiles.
 */
@Composable
fun SignInScreen(
    notice: Notice?,
    onGoogleToken: suspend (String) -> Result<Unit>,
    onMicrosoftToken: suspend (String) -> Result<Unit>,
    onDemo: (UserRole) -> Unit,
) {
    var register by rememberSaveable { mutableStateOf(false) }
    var demoRole by rememberSaveable { mutableStateOf(UserRole.Patient) }
    var role by rememberSaveable { mutableStateOf(SignupRole.Patient) }
    var code by rememberSaveable { mutableStateOf("") }
    var proName by rememberSaveable { mutableStateOf("") }
    var licence by rememberSaveable { mutableStateOf("") }
    var specialty by rememberSaveable { mutableStateOf("") }
    var workplace by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf<Provider?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<Pair<String, String>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val toaster = LocalToaster.current
    val unavailableSignup = stringResource(R.string.auth_unavailable_signup)
    val unavailableSignin = stringResource(R.string.auth_unavailable_signin)
    val roleSoon = stringResource(R.string.register_role_soon)
    val codeLater = stringResource(R.string.register_code_later)
    val texts = SignInTexts.current()

    BackHandler(register) { register = false; status = null; problem = null }

    fun finish(result: Result<Unit>) {
        result.onFailure { e -> problem = texts.forError(e) }
        result.onSuccess { if (register && code.isNotBlank()) toaster.show(codeLater) }
        busy = null
    }

    val microsoft = remember { MicrosoftSignIn(context.applicationContext) }
    DisposableEffect(microsoft) { onDispose(microsoft::close) }
    val microsoftPage = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        busy = Provider.Microsoft
        scope.launch { finish(microsoft.idToken(result.data).fold({ onMicrosoftToken(it) }, { Result.failure(it) })) }
    }

    fun signIn(provider: Provider) {
        if (busy != null) return
        problem = null
        if (provider != Provider.Google && provider != Provider.Microsoft) {
            status = (if (register) unavailableSignup else unavailableSignin).format(provider.name)
            return
        }
        if (register && role != SignupRole.Patient) { status = roleSoon; return }
        status = null
        busy = provider
        if (provider == Provider.Microsoft) {
            microsoft.request().fold(microsoftPage::launch) { finish(Result.failure(it)) }
        } else {
            scope.launch { finish(requestGoogleIdToken(context).fold({ onGoogleToken(it) }, { Result.failure(it) })) }
        }
    }

    Column(
        Modifier.fillMaxSize().background(VoltikTheme.colors.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            if (!register) {
                VButton(s(R.string.language_name), { language = true }, variant = BtnVariant.Soft, small = true, icon = VoltikIcons.Globe)
                Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    VoltikLogo(size = 72.dp)
                    Display(stringResource(R.string.signin_title), 28, Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, align = TextAlign.Center)
                    Muted(stringResource(R.string.signin_subtitle), size = 17)
                }
                notice?.let {
                    Note(VoltikIcons.Info, stringResource(if (it == Notice.AccountDeleted) R.string.notice_deleted else R.string.notice_expired), Modifier.padding(bottom = 14.dp))
                }
                if (BuildConfig.DEMO_ALLOWED) {
                    DemoBox(demoRole, { demoRole = it }) { onDemo(demoRole) }
                }
                Body(stringResource(R.string.auth_providers_signin), Modifier.padding(bottom = 10.dp), size = 16, bold = true)
                SocialButtons(busy, ::signIn)
                if (BuildConfig.MOCK) {
                    // The Prism mock accepts any token: sign in without a Google account.
                    VButton(stringResource(R.string.mock_sign_in), {
                        busy = Provider.Google
                        scope.launch { finish(onGoogleToken("mock-google-id-token")) }
                    }, Modifier.padding(top = 10.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Key)
                }
                AuthStatus(status, problem)
                Note(VoltikIcons.Lock, stringResource(R.string.signin_no_passwords), Modifier.padding(top = 16.dp))
                SwitchLine(stringResource(R.string.signin_first_time), stringResource(R.string.signin_create_account)) { register = true; status = null; problem = null }
            } else {
                VButton(stringResource(R.string.action_back), { register = false; status = null; problem = null }, variant = BtnVariant.Ghost, small = true, icon = VoltikIcons.Back)
                Display(stringResource(R.string.register_title), 28, Modifier.padding(top = 6.dp, bottom = 4.dp).semantics { heading() })
                Muted(stringResource(R.string.register_lede), Modifier.padding(bottom = 16.dp), size = 17)

                Body(stringResource(R.string.register_subtitle), Modifier.padding(bottom = 10.dp), size = 18, bold = true)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                    SignupRole.entries.forEach { r ->
                        ChoiceCard(role == r, { role = r; status = null; code = "" }) {
                            IconBadge(roleIcon(r), size = 48.dp, iconSize = 26.dp)
                            Column {
                                Body(stringResource(roleTitle(r)), size = 18, bold = true)
                                Muted(stringResource(roleSummary(r)))
                            }
                        }
                    }
                }
                RoleDetails(role)
                when (role) {
                    SignupRole.Patient -> Field(stringResource(R.string.register_code), code, { code = it.uppercase().take(12) }, placeholder = stringResource(R.string.register_code_hint), hint = stringResource(R.string.register_code_why))
                    SignupRole.Caregiver -> Field(stringResource(R.string.register_invite), code, { code = it.uppercase().take(12) }, placeholder = stringResource(R.string.register_invite_hint), hint = stringResource(R.string.register_invite_why))
                    SignupRole.Professional -> {
                        Field(stringResource(R.string.pro_name), proName, { proName = it.take(80) }, placeholder = stringResource(R.string.pro_name_hint))
                        Field(stringResource(R.string.pro_licence), licence, { licence = it.filter(Char::isDigit).take(10) }, placeholder = "12345", keyboard = KeyboardType.Number, hint = stringResource(R.string.pro_licence_why))
                        Field(stringResource(R.string.pro_specialty), specialty, { specialty = it.take(60) }, placeholder = stringResource(R.string.pro_specialty_hint))
                        Field(stringResource(R.string.pro_workplace), workplace, { workplace = it.take(80) }, placeholder = stringResource(R.string.pro_workplace_hint))
                        Note(VoltikIcons.Shield, stringResource(R.string.pro_verify), Modifier.padding(bottom = 14.dp))
                    }
                }
                Body(stringResource(R.string.auth_providers_signup), Modifier.padding(bottom = 10.dp), size = 16, bold = true)
                SocialButtons(busy, ::signIn)
                AuthStatus(status, problem)
                if (BuildConfig.DEMO_ALLOWED) {
                    VButton(stringResource(R.string.demo_enter), { onDemo(role.demo) }, Modifier.padding(top = 12.dp), variant = BtnVariant.Soft, full = true, icon = VoltikIcons.Users)
                }
                SwitchLine(stringResource(R.string.auth_have_account), stringResource(R.string.auth_sign_in)) { register = false; status = null; problem = null }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Muted(stringResource(R.string.auth_business_ask), size = 15)
                    VButton(stringResource(R.string.auth_business_link), { uri.openUri(BuildConfig.WEB_BASE_URL + "empresas") }, variant = BtnVariant.Ghost, small = true)
                }
                Legal { uri.openUri(BuildConfig.WEB_BASE_URL + it) }
                CareCircle()
            }
            Gap(24.dp)
        }
    }
    if (language) Sheet({ language = false }, s(R.string.profile_language)) {
        Gap(6.dp)
        LanguageChoice { language = false }
    }
}

@Composable
private fun SwitchLine(question: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Body(question, size = 17)
        VButton(action, onClick, variant = BtnVariant.Ghost, small = true)
    }
}

/** Under the provider buttons: why a provider did nothing, or why sign-in failed (role="status" on the web). */
@Composable
private fun AuthStatus(status: String?, problem: Pair<String, String>?) {
    status?.let { Note(VoltikIcons.Info, "**$it** ${stringResource(R.string.auth_opens_soon)}", Modifier.padding(top = 14.dp)) }
    problem?.let { (t, b) -> Note(VoltikIcons.Warn, "**$t** $b", Modifier.padding(top = 14.dp), risk = true) }
}

private fun roleIcon(r: SignupRole) = when (r) {
    SignupRole.Patient -> VoltikIcons.Heart
    SignupRole.Caregiver -> VoltikIcons.Users
    SignupRole.Professional -> VoltikIcons.Doctor
}

private fun roleTitle(r: SignupRole) = when (r) {
    SignupRole.Patient -> R.string.signup_patient_title
    SignupRole.Caregiver -> R.string.signup_caregiver_title
    SignupRole.Professional -> R.string.signup_professional_title
}

private fun roleSummary(r: SignupRole) = when (r) {
    SignupRole.Patient -> R.string.signup_patient_summary
    SignupRole.Caregiver -> R.string.signup_caregiver_summary
    SignupRole.Professional -> R.string.signup_professional_summary
}

/** "Com esta conta:" and what the chosen profile can do. */
@Composable
private fun RoleDetails(r: SignupRole) {
    val c = VoltikTheme.colors
    val items = stringArrayResource(
        when (r) {
            SignupRole.Patient -> R.array.signup_patient_details
            SignupRole.Caregiver -> R.array.signup_caregiver_details
            SignupRole.Professional -> R.array.signup_professional_details
        },
    )
    VCard(Modifier.padding(bottom = 14.dp), color = c.background) {
        Body(stringResource(R.string.signup_details_title), Modifier.padding(bottom = 8.dp), size = 16, bold = true)
        items.forEach { d ->
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.Icon(VoltikIcons.Check, null, Modifier.size(18.dp).padding(top = 2.dp), tint = c.inRange.fg)
                Body(d, size = 16, lineHeight = 1.4)
            }
        }
    }
}

/** "Ao criar conta, aceita os Termos e condições e a Política de privacidade." */
@Composable
private fun Legal(open: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Muted(stringResource(R.string.auth_legal), size = 14)
        Row {
            VButton(stringResource(R.string.auth_terms), { open("termos") }, variant = BtnVariant.Ghost, small = true)
            VButton(stringResource(R.string.auth_privacy), { open("privacidade") }, variant = BtnVariant.Ghost, small = true)
        }
    }
}

/** The website's "Como funciona o círculo de cuidado", so the codes make sense. */
@Composable
private fun CareCircle() {
    VCard(Modifier.padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            VoltikLogo(size = 36.dp)
            Display(stringResource(R.string.care_title), 19)
        }
        Muted(stringResource(R.string.care_lede), Modifier.padding(bottom = 10.dp), size = 15)
        stringArrayResource(R.array.care_steps).forEachIndexed { i, step ->
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Body("${i + 1}.", size = 16, bold = true)
                Body(richText(step), size = 16, lineHeight = 1.4)
            }
        }
        Muted(stringResource(R.string.care_business), Modifier.padding(top = 8.dp), size = 15)
        Body(richText(stringResource(R.string.care_device)), Modifier.padding(top = 8.dp), size = 15, color = VoltikTheme.colors.textSecondary)
    }
}

@Composable
private fun SocialButtons(busy: Provider?, onClick: (Provider) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Provider.entries.forEach { p ->
            VButton(
                stringResource(R.string.signin_continue_with, p.name),
                { onClick(p) },
                variant = BtnVariant.Oauth,
                full = true,
                loading = busy == p,
                leading = { ProviderLogo(p) },
            )
        }
    }
}

/** The providers' own marks, as their brand guidelines ask for sign-in buttons. */
@Composable
private fun ProviderLogo(p: Provider) {
    val darkMark = VoltikTheme.colors.isDark
    androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
        val s = size.width
        when (p) {
            Provider.Microsoft -> {
                val q = s * 10 / 22
                val g = s * 12 / 22
                drawRect(Color(0xFFF25022), topLeft = androidx.compose.ui.geometry.Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(q, q))
                drawRect(Color(0xFF7FBA00), topLeft = androidx.compose.ui.geometry.Offset(g, 0f), size = androidx.compose.ui.geometry.Size(q, q))
                drawRect(Color(0xFF00A4EF), topLeft = androidx.compose.ui.geometry.Offset(0f, g), size = androidx.compose.ui.geometry.Size(q, q))
                drawRect(Color(0xFFFFB900), topLeft = androidx.compose.ui.geometry.Offset(g, g), size = androidx.compose.ui.geometry.Size(q, q))
            }
            Provider.Facebook -> {
                drawCircle(Color(0xFF1877F2), s / 2 * 11 / 12)
                val k = s / 24
                val f = androidx.compose.ui.graphics.Path().apply {
                    moveTo(13.4f * k, 22f * k); lineTo(13.4f * k, 14.8f * k); lineTo(15.8f * k, 14.8f * k); lineTo(16.2f * k, 12f * k)
                    lineTo(13.4f * k, 12f * k); lineTo(13.4f * k, 10.2f * k); cubicTo(13.4f * k, 9.4f * k, 13.6f * k, 8.8f * k, 14.8f * k, 8.8f * k)
                    lineTo(16.3f * k, 8.8f * k); lineTo(16.3f * k, 6.3f * k); cubicTo(15.6f * k, 6.2f * k, 14.8f * k, 6.2f * k, 14.1f * k, 6.2f * k)
                    cubicTo(11.9f * k, 6.2f * k, 10.4f * k, 7.5f * k, 10.4f * k, 10f * k); lineTo(10.4f * k, 12f * k); lineTo(8f * k, 12f * k)
                    lineTo(8f * k, 14.8f * k); lineTo(10.4f * k, 14.8f * k); lineTo(10.4f * k, 22f * k); close()
                }
                drawPath(f, Color.White)
            }
            Provider.Apple -> {
                val k = s / 24
                val apple = androidx.compose.ui.graphics.Path().apply {
                    moveTo(16.4f * k, 12.6f * k); cubicTo(16.4f * k, 10f * k, 18.5f * k, 8.8f * k, 18.6f * k, 8.7f * k)
                    cubicTo(17.4f * k, 7f * k, 15.6f * k, 6.7f * k, 14.8f * k, 6.7f * k)
                    cubicTo(13.2f * k, 6.5f * k, 11.7f * k, 7.6f * k, 10.9f * k, 7.6f * k)
                    cubicTo(10.1f * k, 7.6f * k, 8.9f * k, 6.7f * k, 7.5f * k, 6.7f * k)
                    cubicTo(5.6f * k, 6.8f * k, 4f * k, 7.8f * k, 3.3f * k, 9.3f * k)
                    cubicTo(1.5f * k, 12.4f * k, 2.8f * k, 17f * k, 4.6f * k, 19.5f * k)
                    cubicTo(5.5f * k, 20.7f * k, 6.5f * k, 22.1f * k, 7.8f * k, 22.1f * k)
                    cubicTo(9.1f * k, 22.1f * k, 9.6f * k, 21.3f * k, 11.1f * k, 21.3f * k)
                    cubicTo(12.6f * k, 21.3f * k, 13.1f * k, 22.1f * k, 14.5f * k, 22.1f * k)
                    cubicTo(15.9f * k, 22.1f * k, 16.7f * k, 20.8f * k, 17.6f * k, 19.6f * k)
                    cubicTo(18.6f * k, 18.2f * k, 19f * k, 16.8f * k, 19f * k, 16.7f * k)
                    cubicTo(19f * k, 16.7f * k, 16.4f * k, 15.7f * k, 16.4f * k, 12.6f * k); close()
                    moveTo(13.9f * k, 5f * k); cubicTo(14.6f * k, 4.1f * k, 15f * k, 3f * k, 14.9f * k, 1.8f * k)
                    cubicTo(13.9f * k, 1.9f * k, 12.7f * k, 2.5f * k, 11.9f * k, 3.3f * k)
                    cubicTo(11.3f * k, 4.1f * k, 10.7f * k, 5.2f * k, 10.9f * k, 6.4f * k)
                    cubicTo(12f * k, 6.5f * k, 13.2f * k, 5.8f * k, 13.9f * k, 5f * k); close()
                }
                drawPath(apple, if (darkMark) Color.White else Color(0xFF0B2545))
            }
            Provider.Google -> {
                val stroke = s * 0.2f
                val inset = stroke / 2 + s * 0.04f
                val tl = androidx.compose.ui.geometry.Offset(inset, inset)
                val sz = androidx.compose.ui.geometry.Size(s - 2 * inset, s - 2 * inset)
                drawArc(Color(0xFFEA4335), 200f, 115f, false, tl, sz, style = Stroke(stroke))
                drawArc(Color(0xFFFBBC05), 135f, 70f, false, tl, sz, style = Stroke(stroke))
                drawArc(Color(0xFF34A853), 40f, 98f, false, tl, sz, style = Stroke(stroke))
                drawArc(Color(0xFF4285F4), -15f, 58f, false, tl, sz, style = Stroke(stroke))
                drawRect(Color(0xFF4285F4), topLeft = androidx.compose.ui.geometry.Offset(s / 2, s / 2 - stroke / 2), size = androidx.compose.ui.geometry.Size(s / 2 - inset + stroke / 2, stroke))
            }
        }
    }
}

/** The prototype's dashed box to pick the profile to test (staging builds only). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DemoBox(role: UserRole, onRole: (UserRole) -> Unit, onEnter: () -> Unit) {
    val c = VoltikTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .drawBehind {
                drawRoundRect(
                    c.borderStrong, cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .padding(12.dp),
    ) {
        Text(
            stringResource(R.string.demo_label).uppercase(),
            style = VoltikTheme.type.caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = c.textMuted),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            UserRole.entries.forEach { r ->
                val on = r == role
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (on) c.actionPrimaryBg else c.background)
                        .border(1.5.dp, if (on) c.actionPrimaryBg else c.border, CircleShape)
                        .selectable(on, role = Role.RadioButton) { onRole(r) }
                        .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(roleName(r), style = VoltikTheme.type.label.copy(fontSize = 14.sp, color = if (on) c.actionPrimaryFg else c.textSecondary)) }
            }
        }
        Text(s(R.string.demo_lost), style = VoltikTheme.type.caption.copy(fontSize = 14.sp, color = c.textMuted), modifier = Modifier.padding(top = 8.dp))
        VButton(stringResource(R.string.demo_enter), onEnter, Modifier.padding(top = 10.dp), variant = BtnVariant.Soft, small = true, full = true, icon = VoltikIcons.Users)
    }
}

@Composable
fun roleName(r: UserRole): String = stringResource(
    when (r) {
        UserRole.Patient -> R.string.role_name_patient
        UserRole.Caregiver -> R.string.role_name_caregiver
        UserRole.Professional -> R.string.role_name_professional
    },
)

/** Texts for the sign-in failures. */
private class SignInTexts(
    val notConfigured: Pair<String, String>,
    val noAccount: Pair<String, String>,
    val noBrowser: Pair<String, String>,
    val emailInUse: Pair<String, String>,
    val disabled: Pair<String, String>,
    val offline: Pair<String, String>,
    val failed: Pair<String, String>,
) {
    fun forError(e: Throwable): Pair<String, String>? = when {
        e is GoogleSignInException && e.failure == GoogleSignInFailure.Cancelled -> null
        e is GoogleSignInException && e.failure == GoogleSignInFailure.NotConfigured -> notConfigured
        e is GoogleSignInException && e.failure == GoogleSignInFailure.NoAccount -> noAccount
        e is MicrosoftSignInException -> when (e.failure) {
            MicrosoftSignInFailure.Cancelled -> null
            MicrosoftSignInFailure.NotConfigured -> notConfigured
            MicrosoftSignInFailure.NoBrowser -> noBrowser
            MicrosoftSignInFailure.Offline -> offline
            MicrosoftSignInFailure.Other -> failed
        }
        e is AppError.Rejected && e.code == "email_in_use" -> emailInUse
        e is AppError.Rejected && (e.code == "account_disabled" || e.code == "account_pending_deletion") -> disabled
        e is AppError.Offline -> offline
        else -> failed
    }

    companion object {
        @Composable
        fun current() = SignInTexts(
            stringResource(R.string.signin_not_configured_title) to stringResource(R.string.signin_not_configured_body),
            stringResource(R.string.signin_no_account_title) to stringResource(R.string.signin_no_account_body),
            stringResource(R.string.signin_no_browser_title) to stringResource(R.string.signin_no_browser_body),
            stringResource(R.string.signin_email_in_use_title) to stringResource(R.string.signin_email_in_use_body),
            stringResource(R.string.signin_disabled_title) to stringResource(R.string.signin_disabled_body),
            stringResource(R.string.error_offline_title) to stringResource(R.string.error_offline_body),
            stringResource(R.string.signin_failed_title) to stringResource(R.string.signin_failed_body),
        )
    }
}
