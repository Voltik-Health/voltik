# Voltik for Android

The patient app: current glucose with trend, alerts, history with time in range,
manual fingerstick readings, and profile settings. Kotlin + Jetpack Compose,
built from the design system in [`docs/design`](../../docs/design).

## Requirements

- A current Android Studio (it must support Android Gradle Plugin 9.4) or the command line with **JDK 21**
- Android SDK Platform **37.1** (`platforms;android-37.1`) and Build-Tools 37
- A phone or emulator with **Android 8.0 (API 26)** or newer and Google Play services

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

The staging app's welcome screen has **Explorar com dados de exemplo**: 30 days of
made-up readings, alerts and devices, generated on the phone. Nothing is sent to
the server. It lets testers see every screen while the readings, alerts and
devices endpoints (DVT-79) are not on staging yet. The production app does not
have this option (`BuildConfig.DEMO_ALLOWED = false`).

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
├── domain/        app types and clinical rules (thresholds, stale after 10 min, time in range)
├── data/api/      Retrofit interface and JSON models from api/openapi.yaml, error mapping
├── data/session/  session token (encrypted with the Android Keystore) and settings in DataStore
├── data/repo/     repositories: Remote* (the API) and Demo* (example data)
├── auth/          Google sign-in with Credential Manager
├── push/          Firebase messaging service, channels, token registration
└── ui/
    ├── theme/       colours, type, spacing from docs/design/tokens.json
    ├── icons/       line icons from the prototype
    ├── components/  the design-system components (components.md) and charts
    ├── root/        which part of the app to show, bottom navigation
    └── welcome/ onboarding/ home/ history/ reading/ settings/   the screens
```

Texts are in `res/values/strings.xml` (Portuguese, the default) and
`res/values-en/strings.xml` (English). People can pick the language in the app's
profile or in Android settings.

## Privacy and safety choices

- The session token is encrypted with an AES key that never leaves the Android
  Keystore. Android backup and device transfer are off for the app's data.
- HTTPS only; user-installed certificate authorities are not trusted.
- A reading older than 10 minutes is shown as "Dados desatualizados" in grey,
  never as "Tudo bem".
- Every glucose state is shown with colour, an icon and words.
- Manual readings carry an idempotency key, so a retry never stores them twice.

## Not done yet

- Caregiver and health professional profiles (the app explains they come later).
- Sign-in with Microsoft, Apple and Facebook (the API supports them; Google first).
- Jenkins: `deploy_config.json` has the Android module disabled. Enabling it needs
  the Android SDK on the Jenkins agent and the flavour task names
  (`testStagingDebugUnitTest`, `lintStagingDebug`, `assembleStagingDebug`).
