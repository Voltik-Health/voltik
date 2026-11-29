# Voltik for Android

The Voltik app, screen for screen as in the Android prototype
([voltik-mobile-app.netlify.app](https://voltik-mobile-app.netlify.app/), copy in
`_docs/_Documentação/Protótipo`), with the design system in [`docs/design`](../../docs/design).
Kotlin + Jetpack Compose (Material 3).

| Profile | Bottom bar | Inner screens |
|---|---|---|
| Patient | Início · Diário · Histórico · Médico · Iris | Perfil (dados pessoais, intervalo alvo, contactos de emergência, cuidadores, dispositivos, subscrição), adicionar refeição, insulina, atividade, relatório, marcar consulta, mensagens, teleconsulta, alerta de risco |
| Caregiver | Acompanhados · Alertas · Mensagens · Perfil | Ficha de cada pessoa acompanhada |
| Health professional | Pacientes · Consultas · Mensagens · Perfil | Ficha do paciente (período, relatório técnico da Iris, diário, alertas), teleconsulta |
| Company manager | Painel · Códigos · Perfil | |
| Administrator | Utilizadores · Organizações · Perfil | |

The glucose gauge on the home screen is drawn like the Iris avatar: an open ring whose
colour follows the value (the screen refreshes every minute): dark red when very low
(≤ 55), red when low, the brand gradient when in range, amber when high and deep orange
when very high (≥ 250), with the patient's own limits; a grey dashed ring when the data
is more than 10 minutes old. The chip under it says the same in words.

Sign-in and "Criar conta" use the same profiles, codes, professional details and texts
as the website's `/entrar` and `/registar` (`apps/web/src/pages/AuthPage.tsx`).

## Requirements

- A current Android Studio (it must support Android Gradle Plugin 9.4) or the command line with **JDK 21**
- Android SDK Platform **37.1** (`platforms;android-37.1`) and Build-Tools 37
- A phone or emulator with **Android 9 (API 28)** or newer and Google Play services (as in the prototype)

Open the `apps/android` folder (not the repository root) in Android Studio.

## Build variants

| Variant | App id | API | Example data |
|---|---|---|---|
| `stagingDebug` | `com.voltikhealth.app.staging` | `https://voltik-cgm-staging.duckdns.org/` | yes |
| `productionDebug` / `productionRelease` | `com.voltikhealth.app` | `https://voltik-cgm.duckdns.org/` | no |

Both can be installed side by side ("Voltik Staging" and "Voltik").

```sh
./gradlew assembleStagingDebug          # APK in app/build/outputs/apk/staging/debug/
./gradlew testStagingDebugUnitTest      # unit tests (JVM, no phone needed)
./gradlew recordRoborazziStagingDebug   # screenshots of every screen in app/build/outputs/roborazzi/
./gradlew lintStagingDebug
```

## Example data (staging only)

The staging app's sign-in screen has the prototype's dashed box **Dados de exemplo ·
escolha o perfil a testar**: pick Paciente, Cuidador, Profissional de saúde, Gestor de
empresa or Administrador and tap **Entrar com dados de exemplo**. It is the prototype's
data (Manuel Sousa, 58, serralheiro, tipo 1; his diary, reports, doctors and Iris; Inês,
Dra. Ana Ribeiro, Luís Teixeira…), kept in memory on the phone. Nothing is sent to the
server. As a patient, the predicted-low alert arrives by itself 15 seconds after entering,
as in the prototype. The production app does not have this option
(`BuildConfig.DEMO_ALLOWED = false`).

## What comes from the API

Signed in with Google, the patient screens use the API (`api/openapi.yaml`, with the
DVT-79 health data endpoints): account and patient profile (and `PATCH` of the target
range), readings, stats, alerts and acknowledgement, devices, meals and food search,
insulin, activities, reports and their PDF. What the API does not have yet shows
**Disponível em breve** instead of made-up data: the 30-minute forecast (DVT-81), the
Iris chat, teleconsultations and messages, emergency contacts, caregivers, subscription,
and the other four profiles (the app says they come later).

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

Give the build the Web client id (it is not a secret, but it is per environment,
so it is not in Git):

```properties
# ~/.gradle/gradle.properties (your machine) or a Jenkins credential
voltikGoogleWebClientId=1234567890-abc.apps.googleusercontent.com
```

Without it, the button shows "Início de sessão ainda não configurado".

## Push notifications (Firebase)

Optional. Download `google-services.json` from the Firebase console (project
settings, Android apps, both app ids) and put it in `app/`. The file is in
`.gitignore`. The build turns Firebase on only when the file is there
(`BuildConfig.FIREBASE_CONFIGURED`). The API sends the pushes with the service
account in `FIREBASE_CREDENTIALS_BASE64` (kept in Bitwarden, never in Git).

Two notification channels: **Alertas críticos** (high importance) and **Outros
avisos**. Health details are hidden on the lock screen.

## Layout of the code

```
app/src/main/java/com/voltikhealth/app/
├── VoltikApplication.kt, AppContainer.kt, MainActivity.kt   start-up and wiring (no DI framework)
├── domain/        app types and clinical rules (thresholds, stale after 10 min, time in range), Features.kt
├── data/api/      Retrofit interface and JSON models from api/openapi.yaml, error mapping
├── data/session/  session token (encrypted with the Android Keystore), settings, demo profile
├── data/repo/     repositories: Remote* (the API) and Demo* (the prototype's example data)
├── auth/          Google sign-in with Credential Manager
├── push/          Firebase messaging service, channels, token registration
└── ui/
    ├── theme/       colours, type, spacing from docs/design/tokens.json
    ├── icons/       the prototype's line icons and the Voltik and Iris marks
    ├── kit/         the prototype's building blocks (card, list row, chip, seg, stepper,
    │                gauge, chart, sheets, header, bottom bar, loading/error/coming soon)
    ├── root/        RootViewModel (session → screen), AppShell (bottom bar per profile, routes)
    ├── auth/        splash, sign-in, create account, onboarding with consents
    ├── patient/     Início, Diário, Histórico, Médico, Iris, Perfil and their inner screens
    ├── caregiver/ pro/ company/ admin/   the other four profiles
    └── common/      alert sheet, teleconsultation, conversations, profile card
```

## Privacy and safety choices

- The session token is encrypted with an AES key that never leaves the Android
  Keystore. Android backup and device transfer are off for the app's data.
- HTTPS only; user-installed certificate authorities are not trusted.
- A reading older than 10 minutes is shown as "Dados desatualizados" in grey,
  never as "Tudo bem".
- Every glucose state is shown with colour, an icon and words.
- Iris never suggests insulin doses; the alert sheet suggests carbohydrates, never a dose.
- Meals, insulin and activities carry an idempotency key, so a retry never stores them twice.

## Not done yet

- The API parts listed in "What comes from the API" as coming soon.
- Sign-in with Microsoft, Apple and Facebook: the buttons are there (as on the website) and
  say they are not available yet; Google works. The company code, the caregiver's invite
  code and the professional's licence details of "Criar conta" are not sent yet (DVT-87).
- Bluetooth pairing of the sensor and Health Connect (DVT-82): "Ligar novo dispositivo"
  only searches in the example data.
- Jenkins: `deploy_config.json` has the Android module disabled. Enabling it needs
  the Android SDK on the Jenkins agent and the flavour task names
  (`testStagingDebugUnitTest`, `lintStagingDebug`, `assembleStagingDebug`).
