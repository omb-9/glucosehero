package com.omb9.glucosehero.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates a Baseline Profile for the GlucoseHero phone app.
 *
 * Run it on a connected device or emulator with:
 * ./gradlew :app:generateBaselineProfile
 *
 * The plugin writes the result to app/src/release/generated/baselineProfiles
 * (saveInSrc = true in app/build.gradle.kts), so commit the generated files.
 *
 * This journey covers cold start only. Add the app's most common screens
 * (for example opening the log and the stats screen) inside the collect block
 * to widen what gets ahead-of-time compiled.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = TARGET_PACKAGE,
            // Also emit a startup profile so the app's startup code is laid out
            // first in the dex files of release builds.
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
        }
    }

    private companion object {
        const val TARGET_PACKAGE = "com.omb9.glucosehero"
    }
}
