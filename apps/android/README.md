# Voltik for Android

The Voltik app, screen for screen as in the Android prototype
([voltik-mobile-app.netlify.app](https://voltik-mobile-app.netlify.app/), copy in
`_docs/_Documentação/Protótipo`), with the design system in [`docs/design`](../../docs/design).
Kotlin + Jetpack Compose (Material 3).

| Profile | Bottom bar | Inner screens |
|---|---|---|
| Patient | Início · Diário · Histórico · Médico · Iris | Perfil (dados pessoais, intervalo alvo, contactos de emergência, quem vê os meus dados, dispositivos, subscrição), adicionar refeição, insulina, atividade, relatório, marcar consulta, mensagens, teleconsulta, alerta de risco |
| Caregiver | Família · Alertas · Perfil (and Mensagens in the example data) | Página de cada pessoa acompanhada, alertas por pessoa, acompanhar alguém com um código |
| Health professional | Doentes · Consultas · Mensagens · Perfil | Ficha do doente (período, relatório técnico da Iris, diário, alertas), juntar doente com um código, teleconsulta |

The app is for patients, caregivers and health professionals. Company managers and
administrators use the web portal (`apps/web`), not the app.

The glucose gauge on the home screen is drawn like the Iris avatar: an open ring whose
colour follows the value (the screen refreshes every minute): dark red when very low
(≤ 55), red when low, the brand gradient when in range, amber when high and deep orange
when very high (≥ 250), with the patient's own limits; a grey dashed ring when the data
is more than 10 minutes old. The chip under it says the same in words. Under the
forecast, **Últimas 3 h / Últimas 24 h** switches the chart between the prototype's
3-hour view (with the 30-minute forecast) and the whole day.

Sign-in and "Criar conta" use the same profiles and codes as the website's `/entrar` and
`/registar` (`apps/web/src/pages/AuthPage.tsx`). A health professional's licence is the
exception: the app does not ask for it, it goes to the team by email (see "Profiles").

## Requirements

- A current Android Studio (it must support Android Gradle Plugin 9.4) or the command line with **JDK 21**
- Android SDK Platform **37.1** (`platforms;android-37.1`) and Build-Tools 37
- A phone or emulator with **Android 9 (API 28)** or newer and Google Play services (as in the prototype)

Open the `apps/android` folder (not the repository root) in Android Studio.

## Build variants

| Variant | App id | API | Example data |
|---|---|---|---|
| `mockDebug` | `com.voltikhealth.app.mock` | `http://10.0.2.2:4010/` (the Prism mock on your computer) | yes |
| `stagingDebug` | `com.voltikhealth.app.staging` | `https://voltik-cgm-staging.duckdns.org/` | yes |
| `productionDebug` / `productionRelease` | `com.voltikhealth.app` | `https://voltik-cgm.duckdns.org/` | no |

All three can be installed side by side ("Voltik Mock", "Voltik Staging" and "Voltik").

**Debug or release.** Debug builds are for developing (debugger, logs, fast to build) and
are several times slower than the real app, because Compose is not optimised in them. To
judge how smooth the app feels, run `stagingRelease` (or `mockRelease`): minified with R8,
with the baseline profiles, and signed with the debug key so Android Studio installs it.
`productionRelease` stays unsigned until the Voltik upload key exists (Play Store).

**Mock.** Start the mock of `api/openapi.yaml` on your computer (see `api/README.md`,
port 4010) and run `mockDebug` on the emulator, which reaches your computer at
`10.0.2.2`. On a phone over USB, run `adb reverse tcp:4010 tcp:4010` first. The sign-in
screen has **Entrar no servidor de testes (mock)**, which signs in without a Google
account (Prism accepts any token). Plain HTTP is allowed only to `10.0.2.2` and
`localhost`, and only in this variant.

```sh
./gradlew assembleStagingDebug          # APK in app/build/outputs/apk/staging/debug/
./gradlew assembleMockDebug             # APK against the Prism mock
./gradlew testStagingDebugUnitTest      # unit tests (JVM, no phone needed)
./gradlew recordRoborazziStagingDebug   # screenshots of every screen in app/build/outputs/roborazzi/
./gradlew lintStagingDebug
```

## Example data (staging only)

The staging app's sign-in screen has the prototype's dashed box **Dados de exemplo ·
escolha o perfil a testar**: pick Paciente, Cuidador or Profissional de saúde and tap
**Entrar com dados de exemplo**. It is the prototype's
data (Manuel Sousa, 58, serralheiro, tipo 1; his diary, reports, doctors and Iris; Inês,
Dra. Ana Ribeiro, Luís Teixeira…), kept in memory on the phone. Nothing is sent to the
server. As a patient, the predicted-low alert arrives by itself 15 seconds after entering,
as in the prototype. The production app does not have this option
(`BuildConfig.DEMO_ALLOWED = false`).

## What comes from the API

Signed in, the app uses the API (`api/openapi.yaml`):

- **Patient:** account and patient profile, readings, stats, alerts and acknowledgement,
  devices, meals and food search, insulin, activities, reports and their PDF, the 30-minute
  forecast, who sees their data (invite, change, take away), emergency contacts, the plan
  and company code, and the messages and teleconsultations of the **Médico** tab (DVT-89,
  `RemoteTelemedicine.kt`). Iris (DVT-84, `RemoteIris.kt`): the chat, its ratings, the tip on Início
  and the plain summary of a report. It asks for the `external_ai_processing` consent the first
  time; the shield at the top of its screen takes it back.
- **Caregiver:** the people they follow, the page of each one as far as the level allows
  (`alerts_only`, `alerts_and_values`, `full_access`), and the alerts of all of them.
- **Health professional:** their patients with filters and search, and each one's clinical
  record: the last 24 hours, the days they choose (14 by default), diary, alerts and reports.

What the API does not have yet shows **Disponível em breve** instead of made-up data:
the professional's agenda and messages, which they have on the web portal.

The screens do not call the API themselves. Each one asks a repository
(`data/repo/Repositories.kt`), and `RemoteRepositories.kt` decides where the data comes
from. Where an endpoint does not exist yet, the remote repository answers "not found"
(`notYet()`) and the screen shows **Disponível em breve**. When the endpoint arrives
only that repository function changes: the screens and the example data stay as they are. About someone else, a 404 means
there is no access (any more): their data leaves the screen.

## Profiles

`GET /v1/me` says which profiles the account has. They come from the data, not from a choice:
`patient` once there is a patient profile, `caregiver` while the account follows someone, and
`health_professional` once the Voltik team activated it.

- **One profile** opens by itself. **Several** are asked for at sign-in (SRS UC007), and the
  answer is kept on the phone; Perfil → "Mudar de perfil" changes it. A profile that is gone
  gives way to the next one.
- **None** (a new account): the person says how they will use the app. Their own values create
  the patient profile; following someone asks for the code; a health professional is told to
  send their licence by email, and "Verificar se já está ativo" asks the API again. To make one
  on staging, see [`database/README.md`](../../database/README.md#a-health-professionals-account).
- **A code** typed in "Criar conta" is used once, after signing in: the invitation
  (`POST /v1/care-invites/accept`) or the company's (`POST /v1/me/license`). An invitation
  whose answer got lost answers `invite_not_found` to the next try, so before saying that a
  code is wrong the app asks `GET /v1/me` whether it brought a profile.
- **An alert** opens the person it is about, whatever profile was open (`patient_id` in the
  push), also when a code used on another phone brought that profile: the app asks
  `GET /v1/me` again before giving up. The person's own alerts show over every profile, and
  over someone else's values they say "Este alerta é sobre si".
- **Whose alerts this phone gets:** its push token goes to the API as soon as `GET /v1/me`
  answers, also without a profile. Until then the alerts of the account before still arrive.
- **Refreshing:** the lists and the professional's page of a patient every 5 minutes, the
  caregiver's page of one person every minute (that person only, never everyone), only while
  in front; and all of them after a push.
- **When a request fails:** without network or server the last answer stays, with the hour it
  came, and the screen no longer says that there are no alerts; it does not say it from an
  answer older than 10 minutes either. When the access ends, the data goes away and does not
  come back, whatever fails next (`rememberLoad(keepLast = …)` in `ui/kit/States.kt`).
- **Alerts still to confirm** are asked for apart (`ack_status=pending`), all of them however
  old, because the API counts them all.
- **A PDF of someone else's report** comes only from the API, which checks the access and
  writes down the export. The person's own can also be made on the phone.
- **Emergency contacts** typed before they were kept in the account stay on the phone until the
  person sends them, because the API texts each new contact.

### Messages and teleconsultations

- An open conversation asks for new messages every 10 seconds. Tapping the notification of a
  message opens the conversation; the notification has no name and no text. With that
  conversation on screen there is no notification: the message shows at once.
- **Entrar na consulta** works from 10 minutes before and opens the Jitsi link of the API in
  the browser. The example data keeps its own call screen.
- A report made in **Histórico** lives on the phone. Sending it to the doctor makes the same
  report on the server first (`POST /v1/me/reports`), so the doctor can open it. Sent again,
  the one already there is used, unless it was made before its last day ended.
- Rescheduling books the new hour and then cancels the old one: the API has no single step for it.
  If the old one could not be cancelled, the app says that both are booked.
- The reason of the appointment is only asked for in the example data: the API does not keep it.
- Health professionals use the web portal for this: here *Consultas* and *Mensagens* say so, and
  the notifications open them.

## Google sign-in

The app signs in with Google through Android's Credential Manager and sends the
Google ID token to `POST /v1/auth/google`. It needs two OAuth clients in the same
Google Cloud project:

1. A **Web application** client. Its id is what the app asks Google for (the
   token's audience) and what the API checks, so it goes in the API's
   `GOOGLE_CLIENT_IDS` (Portainer, staging and production stacks).
2. An **Android** client for each app id (`com.voltikhealth.app.staging`,
   `com.voltikhealth.app`) with the SHA-1 of the key that signs the build
   (`./gradlew signingReport` shows the debug key's SHA-1).

The Web client id is in `app/build.gradle.kts`: it is public, every installed app
carries it. To use another Google project, set `voltikGoogleWebClientId` in
`~/.gradle/gradle.properties` or with `-P`. The **mock** flavour has none and shows
"Início de sessão ainda não configurado": use its own button.

A computer whose debug key is not registered gets an error from Google: add an
Android client with its SHA-1. Any Google account can sign in, even while the Google
project is in testing: its list of test users is for apps that ask for more than the
name, the email and the profile
([Google's help](https://support.google.com/cloud/answer/15549945)).

## Microsoft sign-in

The app opens Microsoft's page in the browser with AppAuth (authorization code with
PKCE) and sends the ID token to `POST /v1/auth/microsoft`. It needs one app
registration in Microsoft Entra ("Voltik"), for accounts of **any organisation and
personal accounts**, with no client secret:

1. Its **Application (client) id** is in `app/build.gradle.kts` (public, like
   Google's; `voltikMicrosoftClientId` replaces it) and in the API's
   `MICROSOFT_CLIENT_ID` (Portainer, staging and production stacks).
2. **Authentication → Android** has each app id with the signature hash of the key
   that signs the build, the SHA-1 of the certificate in Base64:

```bash
keytool -exportcert -alias androiddebugkey -keystore ~/.android/debug.keystore -storepass android | openssl sha1 -binary | openssl base64
```

The app works out its own hash, so a computer whose key is not registered gets
Microsoft's "redirect URI" error (AADSTS50011): add its hash. Moving to another
registration changes how Microsoft identifies people, and existing Microsoft
accounts would no longer open: do it before there are real users.

## Push notifications (Firebase)

Optional. Download `google-services.json` from the Firebase console (project
settings, Android apps, both app ids) and put it in `app/`. The file is in
`.gitignore`. The build turns Firebase on only when the file is there
(`BuildConfig.FIREBASE_CONFIGURED`). The API sends the pushes with the service
account in `FIREBASE_CREDENTIALS_BASE64` (kept in Bitwarden, never in Git).

Two notification channels: **Alertas críticos** (`critical_alerts_v2`) and **Outros
avisos**. Health details are hidden on the lock screen.

- Critical alerts ring with the **alarm** sound (`USAGE_ALARM`), which "Não
  incomodar" lets through by default. The profile explains why and opens the
  system screen to grant Do Not Disturb access; once granted, the critical
  channel also bypasses stricter Do Not Disturb settings.
- Every alert notification has **Já vi**: it acknowledges the alert
  (`POST /v1/me/alerts/{id}/acknowledge`) through WorkManager, which waits for a
  network, so the SMS escalation to caregivers stops without opening the app.
- A caregiver gets the alerts of the people they follow, and tapping one opens that person.
  In Perfil they choose, for each person, whether the app warns about the risk of a low; a very
  low or very high glucose always rings.
- On **sign-out** and **account deletion** the app tells the API to drop the
  push token and deletes the FCM token, and pushes that still arrive with no one
  signed in are dropped. When a session only **expires**, alerts keep arriving:
  the phone still belongs to the same person.

## Watches and bands (Health Connect)

The brand's app (Samsung Health, Fitbit, Garmin Connect…) writes to Health Connect on the
phone, and `devices/HealthSync.kt` sends it to the API: about every 15 minutes with
WorkManager, and when the app comes to the front.

| Health Connect | API | Idempotency key |
|---|---|---|
| Heart rate | `heart-rate/batch` | `hc-<record id>-<sample time>` |
| Exercise session, with its steps, average heart rate and active calories | `activities/batch` | `hc-exercise-<record id>` |
| Blood glucose | `glucose-readings/batch` | `hc-glucose-<record id>` |

- Nothing is shared until the person turns it on, and the choice belongs to the account:
  signing out stops the sync and forgets it.
- The switches are in Perfil → Dispositivos. Turning one on asks for its permissions only
  (`devices/HealthPermissions.kt`); a permission taken away later shows as off. Health
  Connect does not ask at all in an app without a page that explains why: that page is
  `HealthPrivacyActivity`.
- The API takes steps only as part of an exercise session, so steps turn on the sessions too.
- With the app closed it needs one more permission, which not every Health Connect version
  offers; the screen says so when data only goes with the app open.
- A disconnected watch is not registered again by itself: the person connects it again.
- The first sync sends the last 7 days. After that a changes token says what is new, so
  data the watch delivers hours late is not missed. The token only moves after the API
  answered; Health Connect itself is the queue.
- Glucose is `health_connect_sync` only when the record says it was measured under the skin;
  anything else is `manual_fingerstick`, which the forecast does not use.
- The intensity of a session is an estimate (`estimateIntensity`): Health Connect has none.
- Glucose follows the meter's rules: below 20 goes as 20, above 550 as 550, and 0 stays out.
  Heart rate outside 25–250 is not sent.
- Some apps add to the same heart rate record all day. The app notes how far the latest records
  were sent, so only the new samples go.
- A session is sent 20 minutes after it ends, because its steps and heart rate often come later.
- Once sent, a session is not corrected: if its steps or heart rate reach Health Connect
  later, or the session is edited or deleted there, the API keeps the first version.

## Glucose meter (Bluetooth)

Perfil → Dispositivos → "Ligar medidor de glicemia" finds meters with the standard Bluetooth
Glucose Profile (service `0x1808`), pairs, reads every stored record and disconnects. The
person reads it again with "Ler medições"; nothing connects in the background.

- `data/ble/` talks to the meter with Nordic's BLE library: measurements (`0x2A18`), the record
  access control point (`0x2A52`), and serial number, model and battery when it has them.
- `devices/MeterSync.kt` keeps what is new on the phone, encrypted, before sending it. Without
  a network `MeterUploadWorker` sends it later, also with the app closed.
- A reading goes as `manual_fingerstick`, without a device. Its idempotency key is
  `<serial>-<sequence number>-<time in the meter>`: the numbers start again when a meter is reset.
- The first reading sends the last 7 days.
- LO and HI go as 20 and 550 mg/dL, as the API asks: a severe low must raise its alert. The bits
  are read in `GlucoseRecords.kt` because the BLE library (2.11.0) has the two swapped.
- Never sent, and the person is told why: control solution tests, readings with an error or
  without a value, records that cannot be read, and a wrong clock. A reading in the future
  proves the clock wrong for every reading before it, so those stay out too.
- A meter whose clock is behind cannot be detected: its readings get the wrong time. So do
  readings taken in another time zone, because the meter does not say which one it is in.
- The first time the app asks if the meter is only theirs, and can start with nothing from before.
  What the meter has at that moment is noted by its keys, not by the time, so a clock that is behind
  does not keep out what is measured next.
- Up to Android 11 searching needs location; reading a meter that is already paired does not.
- If the meter's own app also writes to Health Connect and "Glicemia" is on there, the same
  reading arrives twice, with two different keys.

## Dexcom account

*Dispositivos → Ligar novo dispositivo → Conta Dexcom* (DVT-85,
[ADR 0015](../../docs/adr/0015-dexcom-accounts.md)). The person signs in on Dexcom's page in a Custom
Tab; the password and the tokens never reach the app.

- The way back is `GET /v1/integrations/dexcom/callback` of the API, which opens
  `<scheme>://dexcom?code=…&state=…`. The scheme is of each flavor (`appScheme` in
  `app/build.gradle.kts`): `voltik`, `voltik-staging` and `voltik-mock`. It has to be the same as in
  `backend/internal/handler/dexcom.go`.
- `DexcomReturnActivity` takes that address to the app that was open, `RootViewModel.openDexcom` keeps
  it until the account is loaded (Android may have closed the app), and "Dispositivos" sends it to the API.
- Any app can open that address. It is not trusted: the API only accepts the answer to a sign-in that
  the same person started, in the last 10 minutes.
- The values are about 3 hours old, so the sensor has its own states (`SensorState.Delayed` and
  `SignIn` in `ui/patient/Sensor.kt`) and never looks lost. The alerts come from the Dexcom app.
- The example data and a server without Dexcom keys say that it is not available.

## Differences from the SRS and the tickets

| In the SRS or the ticket | In the app |
|---|---|
| UC055 and UC059: the invitation also has a QR code to read | Not done: the code is shown, shared as text and typed |
| DVT-88: the clinician's page of a patient has what the caregiver's has | No forecast and no heart rate: the API's clinical record has neither |
| The prototype: a button to call the person | Only in the example data: the API gives no phone number |
| UC089 (A1): an activity that overlaps another gives a warning and a question | Not done: both are kept |
| DVT-82: the activity shows on the web portal ("Done when") | Waits for DVT-83 |
| The meter's readings belong to a `glucometer` device | The meter is registered, but its readings go without `device_id`: the contract only takes it for `cgm_sensor` |
| UC090: the Health Connect session is the key of the activity | Done, but a session edited or deleted in Health Connect does not change in Voltik |
| UC087: the heart rate comes from the watch | An app that does not say which device it used counts too, registered as a watch |

## Layout of the code

```
app/src/main/java/com/voltikhealth/app/
├── VoltikApplication.kt, AppContainer.kt, MainActivity.kt   start-up and wiring (by hand: no DI framework)
├── domain/        app types and clinical rules (thresholds, stale after 10 min, time in range), Features.kt
├── data/api/      Retrofit interface and JSON models from api/openapi.yaml, error mapping
├── data/session/  session token (encrypted with the Android Keystore), settings, demo profile
├── data/repo/     repositories: Remote* (the API) and Demo* (the prototype's example data)
├── data/healthconnect/   reads Health Connect; outside it only the permission screens use its SDK
├── data/ble/      finds and reads the Bluetooth glucose meter; the BLE library is not used anywhere else
├── devices/       what is shared, how far it was sent, the 15-minute sync, and the meter's readings to send
├── auth/          Google sign-in (Credential Manager) and Microsoft sign-in (AppAuth)
├── push/          Firebase messaging service, channels, token registration
└── ui/
    ├── theme/       colours, type, spacing from docs/design/tokens.json
    ├── icons/       the prototype's line icons and the Voltik and Iris marks
    ├── kit/         the prototype's building blocks (card, list row, chip, seg, stepper,
    │                gauge, chart, sheets, header, bottom bar, loading/error/coming soon)
    │                and LoadViewModel: every screen loads through a ViewModel, so the
    │                data survives rotation and the load is cancelled when the screen goes
    ├── root/        RootViewModel (session → screen), AppShell (bottom bar per profile, routes)
    ├── auth/        splash, sign-in, create account, choice of profile, onboarding with consents
    ├── patient/     Início, Diário, Histórico, Médico, Iris, Perfil and their inner screens
    ├── caregiver/ pro/   the caregiver and health professional profiles
    └── common/      alert sheet, teleconsultation, conversations, profile card
```

## Privacy and safety choices

- The session token is encrypted with an AES key that never leaves the Android
  Keystore. Android backup and device transfer are off for the app's data.
- HTTPS only (except the mock variant, to the computer); user-installed certificate
  authorities are not trusted.
- A reading older than 10 minutes is shown as "Dados desatualizados" in grey,
  never as "Tudo bem".
- Every glucose state is shown with colour, an icon and words.
- Iris never suggests insulin doses; the alert sheet suggests carbohydrates, never a dose.
- Meals, insulin and activities carry an idempotency key, so a retry never stores them twice.

## Not done yet

- The API parts listed in "What comes from the API" as coming soon.
- Sign-in with Apple and Facebook: the buttons are there (as on the website) and say they are
  not available yet; Google and Microsoft work.
- An account that has no profile yet can sign out but not delete itself: that is in Perfil.
- The glucose meter was tested with a simulated one, not yet with a physical meter.
- Health Connect in production needs Google Play's health apps declaration and a public
  privacy policy that covers this data.
- Hilt and Vico, named in DVT-80, are not used: the wiring is by hand in
  `AppContainer.kt` and the charts are drawn in `ui/kit/Charts.kt` to match the prototype.
  Either can be added later without changing the screens.

## Continuous integration

`.github/workflows/android.yml` runs on every push or pull request that touches
`apps/android/`: unit, API and screenshot tests, lint, then the `productionDebug`,
`stagingDebug` and `mockDebug` APKs, which are kept for 14 days as the run's artifact. It
runs on GitHub Actions and not on Jenkins because the Oracle server is ARM and the Android
build tools do not run well there (DVT-80). Jenkins' `deploy_config.json` keeps the Android
module off.

**To put Voltik on a phone**, use the APK of the last run of `main` (Actions → Android →
the run → Artifacts; the file `app-production-debug.apk` is the real app). Every run signs
with the same key, already registered at Google and Microsoft for `com.voltikhealth.app` and
`com.voltikhealth.app.staging`, so the sign-in works and the next version installs over the
one before. An APK built on your computer has your own key and, without
`google-services.json`, no notifications.

The registered key is this one (it is public: every APK carries it), and the run fails if an
APK has another. The APKs from before 30 December 2026 do: uninstall them first.

| Where | Asks for | Value |
|---|---|---|
| Google Cloud, client of type Android | SHA-1 | `C3:27:53:E4:28:21:08:D4:9A:CE:F1:D4:24:A7:74:67:20:1D:60:3A` |
| Microsoft Entra, Authentication → Android | Signature hash | `wydT5CghCNSazvHUJKd0ZyAdYDo=` |
