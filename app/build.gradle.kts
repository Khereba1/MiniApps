plugins {
    id("com.android.application")
    // The app itself is plain Java (View-based, no Compose). The Kotlin plugin is kept so a
    // future change can add Kotlin files without touching the build files.
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.miniapps.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.miniapps.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // Stable signing: when the env vars exist (GitHub Secrets) the release is signed with the fixed key,
    // otherwise it falls back to the debug key so the build never fails.
    signingConfigs {
        val ksPath = System.getenv("KEYSTORE_PATH")
        if (!ksPath.isNullOrEmpty() && file(ksPath).exists()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        debug {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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

dependencies {
    // WebViewAssetLoader + WebViewCompat (per-item WebView profiles, local file serving).
    implementation("androidx.webkit:webkit:1.9.0")
}
