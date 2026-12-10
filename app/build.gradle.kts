plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-parcelize")
}

val verName = providers.gradleProperty("APP_VERSION_NAME").orNull ?: "1.1"
val verCode = (providers.gradleProperty("APP_VERSION_CODE").orNull ?: "2").toInt()

// Firebase (for shared user reviews): read project id + API key from app/google-services.json if present.
// Without the file the app still builds and keeps reviews on the device only.
val firebaseJson = file("google-services.json")
val firebaseProjectId: String = if (firebaseJson.exists())
    Regex("\"project_id\"\\s*:\\s*\"([^\"]+)\"").find(firebaseJson.readText())?.groupValues?.get(1).orEmpty() else ""
val firebaseApiKey: String = if (firebaseJson.exists())
    Regex("\"current_key\"\\s*:\\s*\"([^\"]+)\"").find(firebaseJson.readText())?.groupValues?.get(1).orEmpty() else ""

android {
    namespace = "com.novatv.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.novatv.app"
        minSdk = 24
        targetSdk = 34
        versionCode = verCode
        versionName = verName

        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"$firebaseProjectId\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"$firebaseApiKey\"")
    }

    // Fixed key so every APK built on GitHub can install over the previous one.
    // Uses the standard public Android debug passwords: not for Play Store releases.
    signingConfigs {
        getByName("debug") {
            storeFile = file("novatv-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-ktx:1.9.1")

    // TV (Leanback)
    implementation("androidx.leanback:leanback:1.0.0")

    // Image loading
    implementation("io.coil-kt:coil:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Player (Media3 / ExoPlayer)
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.4.1")

    // Splash
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Networking + parsing for content sources
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")
    implementation("org.jsoup:jsoup:1.18.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Built-in WireGuard VPN
    implementation("com.wireguard.android:tunnel:1.0.20230706")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")
}
