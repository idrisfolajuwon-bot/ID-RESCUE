plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.idlabs.trace"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.idris.aistudio"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "1.4"
        manifestPlaceholders["appLabel"] = "IDRIS AI STUDIO"
        buildConfigField("String", "PHONE_FINDER_API_URL", "\"https://fgkylbebokqcviqcbmoi.supabase.co/functions/v1/phone-finder\"")
        buildConfigField("String", "STUDIO_URL", "\"https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/\"")
    }

    buildFeatures { buildConfig = true }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH") ?: "release-keystore.jks")
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("debug") {
            // Install beside any existing Studio build without replacing it.
            applicationIdSuffix = ".phonefinder"
            versionNameSuffix = "-finder"
            manifestPlaceholders["appLabel"] = "IDRIS Phone Finder"
        }
        create("staging") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            manifestPlaceholders["appLabel"] = "IDRIS FIND STAGING"
            buildConfigField("String", "PHONE_FINDER_API_URL", "\"https://umrbqpncigoybiqooiwz.supabase.co/functions/v1/phone-finder\"")
            buildConfigField("String", "STUDIO_URL", "\"https://idrisfolajuwon-bot.github.io/ID-RESCUE/tests/staging-owner-location-map.html\"")
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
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
