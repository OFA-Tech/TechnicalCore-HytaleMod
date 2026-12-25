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
rootProject.name = "TechnicalCoreProbe"

// ControlCore from the sibling checkout, as the main build does; its Mod Hub holds the probe's buttons.
listOf("../../ControlCore-HytaleMod-api-0.26", "../../ControlCore-HytaleMod").map(::file).firstOrNull { it.isDirectory }?.let {
    includeBuild(it) {
        dependencySubstitution { substitute(module("net.ofatech:controlcore")).using(project(":")) }
    }
}
