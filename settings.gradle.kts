pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Hifz Companion"
include(":app")
include(":core-ui")
include(":core-data")
include(":core-domain")
include(":scheduler")
include(":backup")
include(":settings")
include(":analytics")
include(":notifications")
include(":recite")
include(":reciteengine")
include(":releasetest")
