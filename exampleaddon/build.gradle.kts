plugins {
    java
    id("com.azuredoom.hytale-tools") version "1.0.51"
}

group = "net.ofatech"
version = "0.0.1"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

hytaleTools {
    javaVersion = 25
    hytaleVersion = "0.8.+"
    manifestServerVersion = ">=0.8.0 <0.9.0"
    manifestGroup = "OFATech"
    modId = "TechnicalCoreExample"
    modDescription = "Example addon for TechnicalCore: mana power and a press."
    mainClass = "net.ofatech.technicalcore.example.ExampleAddon"
    modCredits = "CaioMBA"
    manifestDependencies = "Hytale:AssetModule=*,OFATech:TechnicalCore=>=0.1.0"
    includesPack = true
    patchline = "release"
}

repositories {
    mavenCentral()
}

dependencies {
    compileOnly("net.ofatech:technicalcore:0.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing"))
}
