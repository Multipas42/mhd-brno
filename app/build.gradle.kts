plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "cz.mhdbrno.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "cz.mhdbrno.app"
        minSdk = 26 // Android 8.0
        targetSdk = 35
        // Číslo sestavení z GitHub Actions; lokálně 1.
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "0.1.$run"
        val sha = System.getenv("GITHUB_SHA")?.take(7) ?: "lokální"
        buildConfigField("String", "GIT_SHA", "\"$sha\"")
        // Jen 64bit ARM (Samsung A56) – mapa MapLibre má velké nativní knihovny.
        ndk {
            abiFilters += "arm64-v8a"
            // Pro emulátor v GitHubu (náhledové snímky) i x86_64: ./gradlew -Pemulator ...
            if (project.hasProperty("emulator")) abiFilters += "x86_64"
        }
    }

    signingConfigs {
        // Pevný ladicí klíč v repozitáři: každé nové APK jde nainstalovat
        // přes předchozí verzi bez odinstalace. Není určen pro Google Play.
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        checkOnly += "NewApi"
        abortOnError = true
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.maplibre.gl:android-sdk:11.8.0")

    testImplementation("junit:junit:4.13.2")
    // skutečná implementace org.json pro testy mimo Android
    testImplementation("org.json:json:20240303")
}
