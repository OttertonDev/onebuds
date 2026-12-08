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

rootProject.name = "OneBuds"

// Pure Kotlin: wire format for the buds' serial protocol. No Android dependencies,
// so every byte-level rule is testable on the JVM.
include(":protocol")

// The only module that touches Bluetooth. Depends on :protocol.
include(":transport")

// Phone <-> watch link: message vocabulary plus who owns the buds right now.
include(":relay")

include(":app")
include(":wear")
