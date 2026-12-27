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
    manifestDependencies = "Hytale:AssetModule=*,OFATech:ControlCore=>=0.29.0,OFATech:ScienceCore=>=0.2.0"
    includesPack = true
    patchline = "release"
}

repositories {
    mavenCentral()
    // GitHub Packages asks for a login even to read a public package (see README.md).
    listOf("ControlCore", "ScienceCore").forEach { mod ->
        maven {
            name = "${mod}Releases"
            url = uri("https://maven.pkg.github.com/OFA-Tech/$mod-HytaleMod")
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
            content { includeModule("net.ofatech", mod.lowercase()) }
        }
    }
}

dependencies {
    compileOnly("net.ofatech:controlcore:0.29.0")
    compileOnly("net.ofatech:sciencecore:0.2.0")
    compileOnly("com.google.auto.service:auto-service-annotations:1.1.1")
    compileOnly("com.google.code.gson:gson:2.14.0")
    vineImplementation("net.ofatech:controlcore:0.29.0")
    vineImplementation("net.ofatech:sciencecore:0.2.0")
    testImplementation("net.ofatech:controlcore:0.29.0")
    testImplementation("net.ofatech:sciencecore:0.2.0")
    testImplementation(files(configurations.named("vineServerJar")))
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.assertj:assertj-core:3.27.7")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("java.util.logging.manager", "com.hypixel.hytale.logger.backend.HytaleLogManager")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing"))
}

// Check 10 times the real line code, and "around" uses the real adapter. The whole mod's source is compiled in,
// because the adapter pulls in most of it.
val lineCode = tasks.register<Sync>("lineCode") {
    from("../src/main/java")
    into(layout.buildDirectory.dir("line-code"))
}

sourceSets.main {
    java.srcDir(lineCode)
}