import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// AirReps Studio Android release version, based on the FlyEQ application foundation.
val appVersionName = "0.1.1"
val appVersionCode = 2

// Release signing: a properties file outside the repo names the keystore (which lives outside the repo too).
// Looked up in android/keystore.properties, else ~/.android/flyeq-release.properties:
//   storeFile=/Users/…/.android/flyeq-release.jks
//   storePassword=…
//   keyAlias=flyeq
//   keyPassword=…
// Without it the release APK is built unsigned. The same key must sign every release, or updates won't install.
val signingFile = listOf(
    rootProject.file("keystore.properties"),
    File(System.getProperty("user.home"), ".android/flyeq-release.properties"),
).firstOrNull { it.exists() }
val signing = signingFile?.let { f -> Properties().apply { f.inputStream().use(::load) } }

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
        if (signing != null) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            // No release keystore yet: sign with the debug key so the optimized
            // GitHub release APK is installable. Replace with a real keystore later;
            // changing keys means users must uninstall before updating.
            signingConfig = if (signing != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
        localeFilters += listOf("en", "de", "he")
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

dependencies {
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
