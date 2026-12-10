import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // AGP 9 compiles Kotlin itself ("built-in Kotlin"), so there is no kotlin-android plugin.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

// Release signing comes from environment variables only (never from files in the repo).
// CI sets them from GitHub Secrets; locally, scripts/release-local.sh sets them from the Keychain.
val signingStoreFile: String? = System.getenv("SIGNING_STORE_FILE")
val hasReleaseSigning = !signingStoreFile.isNullOrBlank() && file(signingStoreFile).exists()

// CI smoke test only: -PsmokeSigning=debug signs the minified release build with the debug key,
// so it can be installed on an emulator without the real key. Never used for published APKs.
val smokeSigning = providers.gradleProperty("smokeSigning").orNull == "debug"

// Published APKs: -PphoneAbisOnly=true keeps only ARM native code (every real phone), which roughly
// halves the size. Emulator tests build without it, because emulators run x86_64.
val phoneAbisOnly = providers.gradleProperty("phoneAbisOnly").orNull == "true"

android {
    namespace = "com.vicariousvision.chattocalendar"
    // Compose 1.13 needs API 37.1 to compile against.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.vicariousvision.chattocalendar"
        minSdk = 26
        // 36 (Android 16). Move to 37 after testing on an Android 17 device; see docs/Decisions.md ADR-016.
        targetSdk = 36
        // CI passes these from the git tag (v0.2.0 -> "0.2.0") and the commit count.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(signingStoreFile!!)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (phoneAbisOnly) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            // Without the secrets the release APK is built unsigned (and cannot be installed).
            signingConfig = when {
                hasReleaseSigning -> signingConfigs.getByName("release")
                smokeSigning -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.lifecycle.viewmodel.compose)

    implementation(libs.mlkit.entity.extraction)
    // Bundled model: reads text from screenshots on any phone, offline, no Play Services.
    implementation(libs.mlkit.text.recognition)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.truth)
}
