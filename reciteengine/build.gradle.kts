plugins {
    alias(libs.plugins.android.dynamic.feature)
}

// The engine that listens, Tilawa. A module of its own that Google Play delivers on demand, so
// only people who turn reciting on download it.
android {
    namespace = "ca.salmanfs.hifzcompanion.reciteengine"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":app"))
    implementation(project(":recite"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.tilawa.android)
}
