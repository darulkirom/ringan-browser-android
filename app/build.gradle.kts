plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.ringan.browser"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.ringan.browser"
        minSdk = 26
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.0.${versionCode}"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Tidak ada signingConfig: APK ditandatangani di GitHub Actions dengan testkey AOSP.
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
}
