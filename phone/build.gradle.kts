plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.fireengineer.shuttlerun.phone"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fireengineer.shuttlerun"
        minSdk = 26
        targetSdk = 35
        versionCode = rootProject.ext.get("phoneVersionCode") as Int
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

    ksp {
        // WHY: exportSchema = true 적용 시 Room이 schemas/ 디렉토리에 JSON 스냅샷 저장.
        // 마이그레이션 누락 감지 + git 이력 추적용.
        arg("room.schemaLocation", "$projectDir/schemas")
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

    // Compose (Phone)
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Vico 차트 라이브러리 (Compose 네이티브, Material 3)
    implementation("com.patrykandpatrick.vico:compose-m3:2.0.0-alpha.28")

    // Wearable Data Layer (폰↔워치 통신)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")

    // Coroutine + Play Services Task 연동
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Health Connect (read sleep, body composition, resting HR)
    implementation("androidx.health.connect:connect-client:1.1.0-alpha10")

    // Room DB (세션 메타데이터 저장 — 트렌드 쿼리용)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
}
