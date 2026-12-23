pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Meel"

include(":app")
include(":core:model")
include(":core:tracking")
include(":core:security")
include(":core:data")
include(":core:map")
include(":core:sensors")
