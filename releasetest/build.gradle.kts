plugins {
    alias(libs.plugins.android.test)
}

// UI Automator tests that drive the installed release build (R8-shrunk), which the app's own
// instrumented tests can't: those run inside the debug build. The test APK instruments itself and
// drives the app from outside, so the app under test can be any build with the same package name.
// CI installs it with .github/scripts/release-smoke.sh; see docs/TESTING.md.
android {
    namespace = "ca.salmanfs.hifzcompanion.releasetest"
    compileSdk = 37
    targetProjectPath = ":app"

    defaultConfig {
        minSdk = 26
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    experimentalProperties["android.experimental.self-instrumenting"] = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.runner)
    implementation(libs.androidx.uiautomator)
    implementation(libs.junit)
}
