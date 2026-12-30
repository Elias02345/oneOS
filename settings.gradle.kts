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
        // Maven Central drosselt die Rechner von GitHub Actions. Google spiegelt dieselben Dateien.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        // Die Codex CLI gibt es nur als npm-Paket.
        exclusiveContent {
            forRepository {
                ivy("https://registry.npmjs.org") {
                    name = "npm"
                    patternLayout { artifact("@openai/[module]/-/[module]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("npm.openai") }
        }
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
