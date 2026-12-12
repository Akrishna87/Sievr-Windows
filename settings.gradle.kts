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

rootProject.name = "Sievr-Windows"

// The screening engine, vendored from Akrishna87/Sievr (see scripts/sync-core.sh).
include(":core")
// The Windows desktop app.
include(":desktop")
