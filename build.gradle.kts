import java.time.Duration
import java.util.zip.ZipFile

plugins {
    java
    `maven-publish`
    id("com.azuredoom.hytale-tools") version "1.0.51"
    id("com.diffplug.spotless") version "8.10.4"
}

fun prop(name: String): String = project.property(name).toString()

group = prop("group")
version = prop("version")

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(prop("java_version").toInt()))
    withSourcesJar()
    withJavadocJar()
}

hytaleTools {
    javaVersion = prop("java_version").toInt()
    hytaleVersion = prop("hytale_version")
    manifestServerVersion = prop("manifestServerVersion")
    manifestGroup = prop("manifest_group")
    modId = prop("mod_id")
    modDescription = prop("mod_description")
    modUrl = prop("mod_url")
    mainClass = prop("main_class")
    modCredits = prop("mod_author")
    manifestDependencies = prop("manifest_dependencies")
    manifestOptionalDependencies = prop("manifest_opt_dependencies")
    curseforgeId = prop("curseforgeID")
    disabledByDefault = prop("disabled_by_default").toBoolean()
    includesPack = prop("includes_pack").toBoolean()
    patchline = prop("patchline")
    injectServerJavadocsIntoSources = prop("injectServerJavadocsIntoSources").toBoolean()
    generateAssetsBinary = prop("generateAssetsBinary").toBoolean()
    // Code of another project that the plugin packs into the jar by default. We do not use it.
    bundleAssetEditorRuntime = false
    findProperty("hytaleHomeOverride")?.let { hytaleHomeOverride = it.toString() }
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

spotless {
    java {
        target("src/*/java/**/*.java")
        palantirJavaFormat()
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

dependencies {
    compileOnly("com.google.auto.service:auto-service-annotations:1.1.1")
    annotationProcessor("com.google.auto.service:auto-service:1.1.1")

    // Shipped by the Hytale server, so it is not bundled.
    compileOnly("com.google.code.gson:gson:2.14.0")
    testImplementation("com.google.code.gson:gson:2.13.2")

    // ControlCore is its own mod on the server, so it is not bundled.
    compileOnly("net.ofatech:controlcore:${prop("controlcore_version")}")
    compileOnly("net.ofatech:sciencecore:${prop("sciencecore_version")}")
    testImplementation("net.ofatech:controlcore:${prop("controlcore_version")}")
    testImplementation("net.ofatech:sciencecore:${prop("sciencecore_version")}")
    // Loads ControlCore in the dev server (runServer) on the shared class path; vineMod would hide its classes.
    vineImplementation("net.ofatech:controlcore:${prop("controlcore_version")}")
    vineImplementation("net.ofatech:sciencecore:${prop("sciencecore_version")}")

    // The server jar holds Bson, Hytale's save format. Tests use only that part and never start a server.
    testImplementation(files(configurations.named("vineServerJar")))

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testCompileOnly("com.google.auto.service:auto-service-annotations:1.1.1")
    testAnnotationProcessor("com.google.auto.service:auto-service:1.1.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing"))
    // CI only: incremental builds re-read @AutoService classes from bytecode, where
    // @SuppressWarnings("rawtypes") is lost, so the processor warns again on local rebuilds.
    if (providers.gradleProperty("strict").isPresent) {
        options.compilerArgs.add("-Werror")
    }
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:-missing", "-quiet")
}

// runServer links run/mods/<Group>_<Name> (the plugin's data folder) to src/main/resources,
// so runtime files written there must never be packaged.
val runtimeDataFiles = listOf("players.json", "players.json.tmp", "*.broken-*")

tasks.processResources {
    exclude(runtimeDataFiles)
}

tasks.named<Jar>("sourcesJar") {
    exclude(runtimeDataFiles)
}

tasks.test {
    // Lets a test build Hytale commands and pages: their loggers refuse the JDK's manager.
    systemProperty("java.util.logging.manager", "com.hypixel.hytale.logger.backend.HytaleLogManager")
    useJUnitPlatform()
    // ExampleAddonTest reads these, so a change there must run the tests again.
    inputs.dir("exampleaddon/src")
    // WikiTest reads these.
    inputs.dir("wiki")
    inputs.file("docs/commands.md")
    // A broken rule may loop or wait for ever; the run then fails instead of hanging.
    timeout.set(Duration.ofMinutes(3))
}

// The run directory holds the server's log lock files (run/logs/*.lck), which Windows will not let Gradle
// hash while a server runs or after one crashed.
tasks.matching { it.name == "prepareRunServer" }.configureEach {
    doNotTrackState("The run directory contains locked server log files")
}

tasks.named<Jar>("jar") {
    archiveBaseName.set(prop("mod_name"))
    archiveVersion.set(prop("version"))
}

// The MIT license asks for its text in every copy.
tasks.withType<Jar>().configureEach {
    from("LICENSE") { into("META-INF") }
}

val checkJar by tasks.registering {
    val jar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val license = layout.projectDirectory.file("LICENSE").asFile
    inputs.files(jar, license)
    doLast {
        ZipFile(jar.get().asFile).use { zip ->
            val packed = zip.getEntry("META-INF/LICENSE")?.let { zip.getInputStream(it).readBytes() }
            check(packed != null && packed.contentEquals(license.readBytes())) {
                "The jar must hold the project's LICENSE as META-INF/LICENSE"
            }
            // A library shipped on purpose gets its package here and its credit beside the LICENSE.
            val foreign = zip.entries().asSequence().map { it.name }
                .filter { it.endsWith(".class") && !it.startsWith("net/ofatech/technicalcore/") }.toList()
            check(foreign.isEmpty()) { "The jar must hold only our own classes, not $foreign" }
        }
    }
}

tasks.check {
    dependsOn(checkJar)
}

publishing {
    publications {
        create<MavenPublication>("mod") {
            artifactId = prop("mod_id").lowercase()
            // Only the jars: the Hytale tooling adds a dev-only runtime dependency that mods must not inherit.
            artifact(tasks.named("jar"))
            artifact(tasks.named("sourcesJar"))
            artifact(tasks.named("javadocJar"))
            pom {
                name.set(prop("mod_name"))
                description.set(prop("mod_description"))
                url.set(prop("mod_url"))
                licenses {
                    license { name.set(prop("mod_license")) }
                }
            }
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/${prop("github_repository")}")
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
