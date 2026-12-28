package io.github.ilay33.airrepsstudio.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Critical user journey for the generated Baseline Profile: cold launch
 * and Home only. Works disconnected - no earbuds needed. Tab clicks were
 * removed after instrumentation died with status -1 right after the
 * Firmware tab click on the managed emulator (API 35 and API 33, no app
 * crash in logcat); a launch-only profile still covers startup, which is
 * what the profile is for.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = TARGET_PACKAGE,
            // One iteration: the default 3 stable iterations repeat the
            // journey + profile flush, and instrumentation died with
            // status -1 during the second repeat on the managed emulator.
            maxIterations = 1,
            stableIterations = 1,
            includeInStartupProfile = true,
        ) {
            // The app asks for Bluetooth permission on first launch; without
            // granting it the system permission dialog covers the app.
            device.executeShellCommand(
                "pm grant $TARGET_PACKAGE android.permission.BLUETOOTH_CONNECT",
            )
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            // Let Home compose fully, then stop - no tab clicks.
            device.wait(Until.hasObject(By.text("Home")), WAIT_MS)
            device.waitForIdle()
        }
    }

    companion object {
        // nonMinifiedRelease has no .debug suffix, so the base id is right.
        const val TARGET_PACKAGE = "io.github.ilay33.airrepsstudio"
        private const val WAIT_MS = 5_000L
    }
}
