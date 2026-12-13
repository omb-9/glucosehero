// This module was recreated because settings.gradle.kts and app/build.gradle.kts
// referenced :baselineprofile but the module was missing from the repository.
// It follows the Android Studio "Baseline Profile Generator" module template.
// If the owner has a local version of this module, it should replace this one.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.test)
    // No Kotlin Android plugin: android.builtInKotlin=true compiles Kotlin through
    // AGP, the same as :app.
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.omb9.glucosehero.baselineprofile"
    compileSdk = 37

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 37

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

// Configuration block for the Baseline Profile plugin. Generation runs on a
// connected device or emulator. API 33 and newer need no root; older devices
// must be rooted (an emulator image without Google Play works). Generate the
// profile and copy it into :app with:
// ./gradlew :app:generateBaselineProfile
baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
