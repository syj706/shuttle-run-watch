plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.fireengineer.shuttlerun"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fireengineer.shuttlerun"
        minSdk = 30
        targetSdk = 35
        versionCode = rootProject.ext.get("watchVersionCode") as Int
        versionName = rootProject.ext.get("appVersionName") as String
    }

    signingConfigs {
        create("release") {
            storeFile = file("${rootProject.projectDir}/shuttle-run-release.jks")
            storePassword = System.getenv("SHUTTLE_STORE_PASSWORD")
                ?: project.findProperty("RELEASE_STORE_PASSWORD") as? String ?: ""
            keyAlias = System.getenv("SHUTTLE_KEY_ALIAS")
                ?: project.findProperty("RELEASE_KEY_ALIAS") as? String ?: ""
            keyPassword = System.getenv("SHUTTLE_KEY_PASSWORD")
                ?: project.findProperty("RELEASE_KEY_PASSWORD") as? String ?: ""
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation(project(":shared"))

    // Compose BOM
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)

    // Compose
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    debugImplementation(libs.compose.ui.tooling)

    // Wear OS Compose
    implementation(libs.wear.compose.material)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)

    // Android
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)

    // Health Services (심박, 운동 세션)
    implementation(libs.health.services)

    // Location (GPS)
    implementation(libs.play.services.location)

    // Wearable Data Layer (폰↔워치 통신)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")

    // WHY(audit 2026-06-03): 워치에서 폰 앱을 deep link로 띄우기 (RemoteActivityHelper)
    implementation("androidx.wear:wear-remote-interactions:1.0.0")

    // Coroutine + Play Services Task 연동
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Coroutine + Guava ListenableFuture 연동 (Health Services API)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.8.1")

    // Room DB (운동 기록)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Unit Tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:1.9.24")
}
