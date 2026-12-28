plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

// Baseline Profile producer. AGP 9 has built-in Kotlin, so no
// org.jetbrains.kotlin.android plugin here. This module is test-only:
// it never ships in the app APK and CI release builds do not run it.
// Generation runs on a Gradle-managed emulator, no connected device:
//   .\gradlew.bat :app:generateBaselineProfile
android {
    namespace = "io.github.ilay33.airrepsstudio.baselineprofile"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 31
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Generation runs every test in this module, including
        // StartupBenchmark, which errors on an emulator. Filter to the
        // generator only (official Baseline Profiles codelab); run the
        // benchmark manually with
        // -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Macrobenchmark
        testInstrumentationRunnerArguments["androidx.benchmark.enabledRules"] =
            "BaselineProfile"
    }

    targetProjectPath = ":app"

    // Gradle-managed emulator for profile generation. The aosp image is
    // rootable, which the Baseline Profile generator needs. API 33 is
    // the Android Studio template level: the API 35 emulator died
    // mid-journey with instrumentation status -1 three runs in a row
    // (no app crash in logcat, tabs reached, then the device vanished).
    // testedAbi is set as the warning asks, but AGP 9.5 still prints
    // the warning; it defaults to x86_64, which is correct here.
    testOptions.managedDevices.localDevices {
        create("pixel6Api33") {
            device = "Pixel 6"
            apiLevel = 33
            systemImageSource = "aosp"
            testedAbi = "x86_64"
        }
    }
}

baselineProfile {
    // Generate on the Gradle-managed emulator above, never a connected device.
    managedDevices += "pixel6Api33"
    useConnectedDevices = false
}

dependencies {
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
}
