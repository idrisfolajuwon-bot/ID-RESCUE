plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.idlabs.idrisvoice"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.idlabs.idrisvoice"
        minSdk = 31
        targetSdk = 35
        versionCode = 14
        versionName = "0.9.5"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

