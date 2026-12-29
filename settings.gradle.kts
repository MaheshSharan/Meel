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
include(":core:model", ":core:tracking", ":core:security", ":core:data", ":core:sensors", ":core:map", ":core:design", ":core:update", ":core:selfupdate", ":core:googlesignin", ":core:playservices")
include(":feature:account", ":feature:activities", ":feature:progress", ":feature:record", ":feature:today")
