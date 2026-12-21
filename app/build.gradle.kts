plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "cz.touchkeyboard.wear"
    compileSdk = 35

    defaultConfig {
        applicationId = "cz.touchkeyboard.wear"
        // Fossil Gen 6 Wellness = Wear OS 3.5 = Android 11 (API 30)
        minSdk = 30
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // For home use the debug key is enough.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// No libraries: the keyboard uses only the Android framework (the Kotlin standard
// library is added by the Kotlin plugin).
