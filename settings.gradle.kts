pluginManagement {
    includeBuild("build-logic")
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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "oneOS"

include(":app")
include(":core:data")
include(":core:design")
include(":core:model")
include(":engine:generation")
include(":engine:render")
include(":engine:pack")
include(":feature:icons")
include(":feature:settings")
include(":device")
include(":e2e")
