import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.baselineprofile)
}

// AirReps Studio Android release version, based on the FlyEQ application foundation.
val appVersionName = "2.5.1"
val appVersionCode = 28

// Release signing. Local: keystore.properties in the repo root (gitignored) or
// ~/.android/airreps-release.properties, with:
//   storeFile=C:/Users/PC/.android/airreps-release.jks
//   storePassword=...
//   keyAlias=airreps
//   keyPassword=...
// CI: env vars KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD
// (release.yml decodes the KEYSTORE_BASE64 secret to a temp file).
// Env vars win over the properties file. With nothing configured at all,
// a local release build falls back to the debug key so it stays installable;
// a partial configuration, or REQUIRE_RELEASE_SIGNING=1 (set by release CI),
// fails instead of silently publishing a debug-signed release. The same key
// must sign every release, or updates won't install over the previous version.
val signingFile = listOf(
    rootProject.file("keystore.properties"),
    File(System.getProperty("user.home"), ".android/airreps-release.properties"),
    File(System.getProperty("user.home"), ".android/flyeq-release.properties"),
).firstOrNull { it.exists() }
val signingProps = signingFile?.let { f -> Properties().apply { f.inputStream().use(::load) } }
fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: signingProps?.getProperty(prop)?.takeIf { it.isNotBlank() }
val signingStoreFile = signingValue("KEYSTORE_FILE", "storeFile")
val signingStorePassword = signingValue("KEYSTORE_PASSWORD", "storePassword")
val signingKeyAlias = signingValue("KEY_ALIAS", "keyAlias")
val signingKeyPassword = signingValue("KEY_PASSWORD", "keyPassword")
val signingValues = listOf(signingStoreFile, signingStorePassword, signingKeyAlias, signingKeyPassword)
val hasReleaseSigning = signingValues.all { it != null } && file(signingStoreFile!!).exists()
val signingConfigured = signingFile != null || signingValues.any { it != null }
val requireReleaseSigning = System.getenv("REQUIRE_RELEASE_SIGNING") == "1"
// A partial local configuration only blocks release/bundle tasks, so debug
// builds and IDE sync keep working while signing is being set up.
val releaseTaskRequested = gradle.startParameter.taskNames.any {
    it.contains("release", ignoreCase = true) || it.contains("bundle", ignoreCase = true)
}
if (!hasReleaseSigning && (requireReleaseSigning || (signingConfigured && releaseTaskRequested))) {
    throw GradleException(
        "Release signing is required but incomplete: set KEYSTORE_FILE, KEYSTORE_PASSWORD, " +
            "KEY_ALIAS and KEY_PASSWORD (or a complete keystore.properties) with an existing keystore file."
    )
}
if (!hasReleaseSigning) logger.lifecycle(
    if (signingConfigured) "Release signing: configuration incomplete; release tasks will fail until it is completed."
    else "Release signing: no keystore configured, falling back to debug key."
)

android {
    namespace = "io.github.ilay33.airrepsstudio"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.ilay33.airrepsstudio"
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) create("release") {
            storeFile = file(signingStoreFile!!)
            storePassword = signingStorePassword
            keyAlias = signingKeyAlias
            keyPassword = signingKeyPassword
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            // Debug key only for an unconfigured local build; release CI sets
            // REQUIRE_RELEASE_SIGNING=1 and fails without the dedicated keystore.
            // Changing keys means users must uninstall before updating.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            optimization {
                enable = true
                keepRules {
                    // Rules are auto-discovered from src/release/keepRules/*.keep (or src/main/keepRules/*.keep).
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // Hebrew resources live in values-iw: Android rewrites the he language code to iw,
        // so a values-he folder is never consulted and the app falls back to English.
        localeFilters += listOf("en", "zh", "es", "it", "ru", "vi", "iw", "de")
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "kotlin/**.kotlin_metadata",
            )
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
    // Per-ABI APKs for releases: phones get arm64 only instead of every
    // CameraX native lib. Debug/emulator builds stay universal.
    splits {
        abi {
            isEnable = System.getenv("ABI_SPLITS") == "1"
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }
}

// Generated profile lands in src/main/generated/baselineProfiles.
// Generation is manual, on the producer module's Gradle-managed emulator,
// and never runs
// during release builds:
//   .\gradlew.bat :app:generateBaselineProfile
baselineProfile {
    mergeIntoMain = true
    automaticGenerationDuringBuild = false
    saveInSrc = true
}

// The Baseline Profile plugin only disables the old isMinifyEnabled DSL on
// its nonMinifiedRelease build type; AGP 9 optimization.enable is inherited
// from release, so without this the generator captures obfuscated class
// names and the profile silently does not apply in the release build.
androidComponents {
    finalizeDsl { ext ->
        ext.buildTypes.findByName("nonMinifiedRelease")?.optimization?.enable = false
    }
}

dependencies {
    baselineProfile(project(":baselineprofile"))
    implementation(project(":race"))
    implementation(platform(libs.androidx.compose.bom))
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("io.github.kyant0:shapes:1.2.1")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    // QR codes: ZXing (Apache 2.0) draws and reads them, CameraX feeds the camera. No ML Kit / Play services.
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.compose)
    // Home screen widget
    implementation(libs.glance.appwidget)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
