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
        maven("https://jitpack.io") {
            content { 
                includeGroup("com.github.null2264.injekt")
                includeGroupByRegex("com\\.github\\..*") }
        }
    }
}

rootProject.name = "KAnime"
include(":app")
include(":kkeiyoushi-plugin")
if (file("kmangapill-plugin").exists()) {
    include(":kmangapill-plugin")
}
if (file("kmangadex-plugin").exists()) {
    include(":kmangadex-plugin")
}
if (file("kmangafire-plugin").exists()) {
    include(":kmangafire-plugin")
}
if (file("kanikoto-plugin").exists()) {
    include(":kanikoto-plugin")
}
if (file("kanimeheaven-plugin").exists()) {
    include(":kanimeheaven-plugin")
}
if (file("kopensubtitle-plugin").exists()) {
    include(":kopensubtitle-plugin")
}
if (file("kreanime-plugin").exists()) {
    include(":kreanime-plugin")
}
if (file("kanimarevival-plugin").exists()) {
    include(":kanimarevival-plugin")
}
if (file("kanipm-plugin").exists()) {
    include(":kanipm-plugin")
}
if (file("kpahenime-plugin").exists()) {
    include(":kpahenime-plugin")
}
