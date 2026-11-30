plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp") // AppFunctions compiler (Gemini voice ordering)
}

android {
    namespace = "com.example.foodorder"
    compileSdk = 37 // required by androidx.appfunctions

    defaultConfig {
        applicationId = "com.example.foodorder"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    buildFeatures {
        compose = true
        buildConfig = true // used by the host validator (debug vs release)
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    // Phone UI
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")

    // Android Auto (Car App Library)
    implementation("androidx.car.app:app:1.7.0")

    // Persistence (JSON in SharedPreferences)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.2")

    // Gemini voice ordering: exposes ordering as AppFunctions (Android 16+ devices)
    implementation("androidx.appfunctions:appfunctions:1.0.0")
    ksp("androidx.appfunctions:appfunctions-compiler:1.0.0")

    testImplementation("junit:junit:4.13.2")
}
