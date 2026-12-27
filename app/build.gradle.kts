plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sakura.usbmodemmanager"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sakura.usbmodemmanager"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-diagnostics"
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
