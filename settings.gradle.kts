pluginManagement {
    repositories {
        google()
        // Fallback mirror for networks where Google's Maven host is unavailable.
        maven("https://maven.aliyun.com/repository/google")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven.aliyun.com/repository/google")
        mavenCentral()
    }
}

rootProject.name = "SAMYAR-PLAYER"
include(":composeApp")
