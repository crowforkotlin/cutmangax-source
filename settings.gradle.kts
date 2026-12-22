@file:Suppress("UnstableApiUsage")

rootProject.name = "cutmangax-source"
include(":app")
include(":lib_base")
include(":lib_mangax")
include(":module_home")
include(":module_main")
include(":module_discover")
include(":module_bookshelf")
include(":module_book")
include(":module_mine")
include(":module_anime")
//include(":module_lolicon")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}


dependencyResolutionManagement {

    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)

    versionCatalogs {
        create("compose") { from(files("gradle/compose.versions.toml")) }
        create("app") { from(files("gradle/app.versions.toml") )}
    }

    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { setUrl("https://plugins.gradle.org/m2/") }
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.KotatsuApp")
                includeGroup("com.github.chrisbanes")
                includeGroup("com.github.leandroborgesferreira")
            }
        }
    }
}
