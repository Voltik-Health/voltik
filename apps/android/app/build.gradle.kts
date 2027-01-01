plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Firebase (push notifications) is optional: the build only uses it when the
// google-services.json file from the Firebase console is in app/ (it is not in
// Git; see README). Without it the app works and simply never receives pushes.
val hasFirebaseConfig = file("google-services.json").exists()
if (hasFirebaseConfig) apply(plugin = libs.plugins.google.services.get().pluginId)

// The ids that say to Google and Microsoft that it is Voltik asking. They are public (every
// installed app carries them) and only work in builds signed with a key registered there; there
// is no secret to keep. Another project: -PvoltikGoogleWebClientId=… or ~/.gradle/gradle.properties.
fun clientId(property: String, default: String): String =
    providers.gradleProperty(property).orNull?.takeIf { it.isNotBlank() } ?: default

/** Google Cloud, the "Web application" OAuth client: what the API lists in GOOGLE_CLIENT_IDS. */
val googleWebClientId = clientId("voltikGoogleWebClientId", "844128850436-n155rsump0714i9qc5or1gi4i61jg5f5.apps.googleusercontent.com")

/** Microsoft Entra, the "Voltik" app registration: what the API has in MICROSOFT_CLIENT_ID. */
val microsoftClientId = clientId("voltikMicrosoftClientId", "98a9cef3-d596-4b2f-9363-d1c9d83226f4")

android {
    namespace = "com.voltikhealth.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.voltikhealth.app"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("String", "MICROSOFT_CLIENT_ID", "\"$microsoftClientId\"")
        buildConfigField("boolean", "FIREBASE_CONFIGURED", hasFirebaseConfig.toString())
    }

    flavorDimensions += "environment"
    productFlavors {
        // Against the Prism mock of api/openapi.yaml on the computer (api/README.md):
        // the emulator reaches the computer at 10.0.2.2. Plain HTTP to that address only.
        create("mock") {
            dimension = "environment"
            applicationIdSuffix = ".mock"
            versionNameSuffix = "-mock"
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:4010/\"")
            buildConfigField("String", "WEB_BASE_URL", "\"https://voltik-cgm-staging.duckdns.org/\"")
            buildConfigField("boolean", "DEMO_ALLOWED", "true")
            buildConfigField("boolean", "MOCK", "true")
            // The mock accepts any token and has its own button; its app id is not registered anywhere.
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"\"")
            buildConfigField("String", "MICROSOFT_CLIENT_ID", "\"\"")
            // Release builds of the test variants are signed with the debug key, so
            // `mockRelease` and `stagingRelease` install from Android Studio and show the real
            // speed of the app (debug builds of Compose are several times slower).
            signingConfig = signingConfigs.getByName("debug")
            resValue("string", "app_name", "Voltik Mock")
            manifestPlaceholders["appScheme"] = "voltik-mock"
        }
        create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            buildConfigField("String", "API_BASE_URL", "\"https://voltik-cgm-staging.duckdns.org/\"")
            buildConfigField("String", "WEB_BASE_URL", "\"https://voltik-cgm-staging.duckdns.org/\"")
            // Staging only: lets testers explore the app with built-in example data.
            buildConfigField("boolean", "DEMO_ALLOWED", "true")
            buildConfigField("boolean", "MOCK", "false")
            resValue("string", "app_name", "Voltik Staging")
            manifestPlaceholders["appScheme"] = "voltik-staging"
            signingConfig = signingConfigs.getByName("debug")
        }
        create("production") {
            dimension = "environment"
            buildConfigField("String", "API_BASE_URL", "\"https://voltik-cgm.duckdns.org/\"")
            buildConfigField("String", "WEB_BASE_URL", "\"https://voltik-cgm.duckdns.org/\"")
            buildConfigField("boolean", "DEMO_ALLOWED", "false")
            buildConfigField("boolean", "MOCK", "false")
            resValue("string", "app_name", "Voltik")
            // What the API opens after the Dexcom sign-in (backend/internal/handler/dexcom.go).
            manifestPlaceholders["appScheme"] = "voltik"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    androidResources {
        // Per-app language (Settings > Apps > Voltik > Language), from res/xml/locales_config.xml.
        generateLocaleConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = false
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    // Confirms an alert from its notification, also when the phone is offline at that moment.
    implementation(libs.androidx.work.runtime.ktx)
    // Heart rate, exercise and glucose that watches and bands leave on the phone (DVT-82).
    implementation(libs.androidx.health.connect)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.id)
    // Microsoft sign-in: OAuth with PKCE in the browser.
    implementation(libs.appauth)
    // The Dexcom sign-in page, in a Custom Tab (DVT-85).
    implementation(libs.androidx.browser)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    implementation(libs.nordic.ble.ktx)
    implementation(libs.nordic.ble.common)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
