// Temp Mail v1 — root settings.
// AGP 8.9.1, Gradle 8.11.1, Kotlin 2.0.21, JDK 17 — toolchain yang
// terbukti jalan di VPN Client / Video Prompt Maker / APK Inspector.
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
rootProject.name = "temp-mail"
include(":app")
