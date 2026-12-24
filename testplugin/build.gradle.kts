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
    modId = "TechnicalCoreProbe"
    modDescription = "Throwaway checks for the TechnicalCore design. Never ship it."
    mainClass = "net.ofatech.technicalcore.probe.ProbePlugin"
    modCredits = "CaioMBA"
    manifestDependencies = "Hytale:AssetModule=*"
    includesPack = true
    patchline = "release"
}

repositories {
    mavenCentral()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing"))
}

// Check 10 times the real line code, and "around" uses the real adapter. Both are compiled into the probe jar.
val lineCode = tasks.register<Sync>("lineCode") {
    from("../src/main/java") {
        include("net/ofatech/technicalcore/domain/energy/**")
        include("net/ofatech/technicalcore/domain/line/**")
        include("net/ofatech/technicalcore/domain/guard/**")
        include("net/ofatech/technicalcore/domain/result/**")
        include("net/ofatech/technicalcore/domain/save/**")
        include("net/ofatech/technicalcore/domain/machine/Surroundings.java")
        include("net/ofatech/technicalcore/infrastructure/platforms/hytale/block/HytaleSurroundings.java")
    }
    into(layout.buildDirectory.dir("line-code"))
}

sourceSets.main {
    java.srcDir(lineCode)
}