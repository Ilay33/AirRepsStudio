package io.github.ilay33.airrepsstudio.baselineprofile

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold-start measurement with the Baseline Profile applied
 * (CompilationMode.Partial), on the Gradle-managed emulator defined
 * in this module's build file.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun startupCold() {
        rule.measureRepeated(
            packageName = BaselineProfileGenerator.TARGET_PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = {
                // Same first-launch Bluetooth permission as the generator:
                // grant it so cold start measures the app, not the dialog.
                device.executeShellCommand(
                    "pm grant ${BaselineProfileGenerator.TARGET_PACKAGE} " +
                        "android.permission.BLUETOOTH_CONNECT",
                )
            },
        ) {
            pressHome()
            startActivityAndWait()
        }
    }
}
