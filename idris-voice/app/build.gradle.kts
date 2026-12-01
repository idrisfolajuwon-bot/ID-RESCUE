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
        versionCode = 6
        versionName = "0.6.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(files("libs/pocketsphinx-android-5prealpha-release.aar"))
    implementation("com.android.support:support-annotations:28.0.0")
}
