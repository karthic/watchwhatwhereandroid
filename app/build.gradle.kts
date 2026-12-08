import java.security.KeyStore
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// ── Release signing ─────────────────────────────────────────────────────────
// Never hard-code passwords here (this repository is public). Values come from a local,
// git-ignored keystore.properties (storeFile, storePassword, keyAlias, keyPassword) or from
// environment variables, which is how GitHub Actions passes its secrets.
val signingProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    signingProps.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }

fun envValue(env: String): String? = System.getenv(env)?.takeIf { it.isNotBlank() }

/**
 * True when a signing key is fully configured, false when none of [values] is set. A key that is
 * set only in part fails the build instead of quietly falling back (an unsigned AAB that Play
 * rejects, or the wrong debug key). [values] maps where each value comes from to the value, and
 * [required] lists the ones that must be set, the keystore file first. Errors name only what is
 * missing, never a value.
 */
fun keyConfigured(what: String, values: Map<String, String?>, required: Set<String>, storeFile: String?): Boolean {
    if (values.values.all { it == null }) return false
    val missing = required.filter { values[it] == null }
    if (missing.isNotEmpty()) {
        throw GradleException("$what is only partly configured. Missing: ${missing.joinToString()}. Set all of them, or none.")
    }
    if (!rootProject.file(storeFile!!).exists()) {
        throw GradleException("$what: the keystore file (${required.first()}) does not exist.")
    }
    return true
}

val releaseStoreFile = signingValue("storeFile", "ANDROID_KEYSTORE_FILE")
val releaseStorePassword = signingValue("storePassword", "ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "ANDROID_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "ANDROID_KEY_PASSWORD")
val releaseSigningValues = linkedMapOf(
    "storeFile / ANDROID_KEYSTORE_FILE (CI: ANDROID_KEYSTORE_BASE64)" to releaseStoreFile,
    "storePassword / ANDROID_KEYSTORE_PASSWORD" to releaseStorePassword,
    "keyAlias / ANDROID_KEY_ALIAS" to releaseKeyAlias,
    "keyPassword / ANDROID_KEY_PASSWORD" to releaseKeyPassword
)
val hasReleaseSigning = keyConfigured(
    "Release signing", releaseSigningValues, releaseSigningValues.keys, releaseStoreFile
)

// ── Private debug key (optional, CI only) ───────────────────────────────────
// The repository's app/debug.keystore is public, so anyone could sign an APK that installs over
// a debug build made with it. CI signs the debug APK it publishes with a private key instead
// when the ANDROID_DEBUG_KEYSTORE_* secrets are set (see .github/workflows/android.yml). Key
// alias: the keystore's first key when not given; key password: the store password when not
// given. PKCS12 or JKS.
val ciDebugStoreFile = envValue("ANDROID_DEBUG_KEYSTORE_FILE")
val ciDebugStorePassword = envValue("ANDROID_DEBUG_KEYSTORE_PASSWORD")
val ciDebugSigningValues = linkedMapOf(
    "ANDROID_DEBUG_KEYSTORE_FILE (CI: ANDROID_DEBUG_KEYSTORE_BASE64)" to ciDebugStoreFile,
    "ANDROID_DEBUG_KEYSTORE_PASSWORD" to ciDebugStorePassword,
    "ANDROID_DEBUG_KEY_ALIAS" to envValue("ANDROID_DEBUG_KEY_ALIAS"),
    "ANDROID_DEBUG_KEY_PASSWORD" to envValue("ANDROID_DEBUG_KEY_PASSWORD")
)
val hasCiDebugKey = keyConfigured(
    "Debug signing (private CI key)", ciDebugSigningValues,
    ciDebugSigningValues.keys.take(2).toSet(), ciDebugStoreFile
)
// Opened here so a wrong password or an empty keystore fails with a clear message.
val ciDebugKeyStore: KeyStore? = if (!hasCiDebugKey) null else try {
    KeyStore.getInstance(rootProject.file(ciDebugStoreFile!!), ciDebugStorePassword!!.toCharArray())
} catch (e: Exception) {
    throw GradleException(
        "Debug signing (private CI key): the keystore can't be opened with ANDROID_DEBUG_KEYSTORE_PASSWORD (${e.javaClass.simpleName})."
    )
}
val ciDebugKeyAlias: String? = ciDebugKeyStore?.let { ks ->
    envValue("ANDROID_DEBUG_KEY_ALIAS")
        ?: ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
        ?: throw GradleException("Debug signing (private CI key): the keystore has no private key.")
}

android {
    namespace = "com.watchwhatwhere.app"
    // Compose 1.13 needs the Android 17 QPR1 SDK (API 37.1). Compiling against it doesn't change
    // how the app behaves; targetSdk does.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    signingConfigs {
        // Shared debug key (app/debug.keystore, standard debug passwords): every debug build,
        // local or CI, has the same signature, so a new debug APK installs over the old one.
        // CI uses its private debug key instead when that is configured (see above).
        getByName("debug") {
            val ciKeyStore = ciDebugKeyStore
            if (ciKeyStore != null) {
                storeFile = rootProject.file(ciDebugStoreFile!!)
                storeType = ciKeyStore.type
                storePassword = ciDebugStorePassword
                keyAlias = ciDebugKeyAlias
                keyPassword = envValue("ANDROID_DEBUG_KEY_PASSWORD") ?: ciDebugStorePassword
            } else {
                storeFile = file("debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.watchwhatwhere.app"
        minSdk = 24
        // Google Play requires API 36 for updates since 2026-08-31.
        targetSdk = 36
        versionCode = 11
        versionName = "1.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Value of the server's /app-login "app" parameter (inputs/app_auth_lib.php) and the
        // custom scheme its ticket comes back on (see AndroidManifest.xml).
        buildConfigField("String", "APP_LOGIN_APP", "\"android\"")
        manifestPlaceholders["authScheme"] = "com.watchwhatwhere.app"
        buildConfigField("String", "AUTH_SCHEME", "\"com.watchwhatwhere.app\"")
    }

    buildTypes {
        debug {
            // Installs next to the Play Store app instead of replacing it.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "WatchWhatWhere Debug")
            buildConfigField("String", "APP_LOGIN_APP", "\"android-debug\"")
            manifestPlaceholders["authScheme"] = "com.watchwhatwhere.app.debug"
            buildConfigField("String", "AUTH_SCHEME", "\"com.watchwhatwhere.app.debug\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Unsigned when no upload key is configured (e.g. pull requests from forks); a key
            // configured only in part fails the build (above). CI checks the AAB's signature
            // and only publishes it when it is signed.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        // Lint errors fail the build; warnings are reported (CI uploads the report).
        abortOnError = true
        checkReleaseBuilds = true
        // Play's target-API rules are tracked by hand in this file.
        disable += "OldTargetApi"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    // Images
    implementation(libs.coil.compose)

    // Sign-in: browser tab for the website handoff (Auth Tab / Custom Tabs) and Android's
    // Credential Manager for Google. All first-party AndroidX / Google Play services.
    implementation(libs.androidx.browser)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
