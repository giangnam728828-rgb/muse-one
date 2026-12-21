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

rootProject.name = "muse-one"

include(":app")
include(":core-domain")
include(":core-ui")
include(":core-adapters")
include(":core-player")
include(":core-data")
include(":core-auth")
