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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "KexPocket"

include(":app")
include(":core:model")
include(":core:designsystem")
include(":core:screenshot")
include(":core:network")
include(":core:database")
include(":core:security")
include(":domain")
include(":data")
include(":feature:supervision")
include(":feature:incidents")
include(":feature:agent")
include(":feature:investigations")
include(":feature:actions")
