plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The listening trial: an app of its own, on a branch that is never merged. It installs beside
// Hifz Companion and can't see or change its data. See README.md in this folder.
android {
    namespace = "ca.salmanfs.hifzcompanion.listeningtrial"
    compileSdk = 37

    defaultConfig {
        applicationId = "ca.salmanfs.hifzcompanion.listeningtrial"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "trial"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") } // phones, and the emulators CI uses
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core-domain")) // the app's own page map
    implementation("dev.tilawa:tilawa-android:3.1.0")

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
}
