pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven {
            name = "AzureDoom Maven"
            url = uri("https://maven.azuredoom.com/mods")
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

// Its own build on purpose: nothing here can reach the TechnicalCore jar.
rootProject.name = "TechnicalCoreExample"

// Builds TechnicalCore from this repository. In your own mod, use the published jar instead: see docs/api.md.
includeBuild("..") {
    dependencySubstitution {
        substitute(module("net.ofatech:technicalcore")).using(project(":"))
    }
}
