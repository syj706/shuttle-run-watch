pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ShuttleRun"
include(":app")      // Wear OS 워치 모듈
include(":phone")    // Phone companion 모듈
include(":shared")   // 공유 데이터
