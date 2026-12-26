plugins {
    alias(libs.plugins.fabric.loom)
}

val modVersion = providers.gradleProperty("mod_version").get()

base {
    archivesName = "brokken-client-utility-mc${libs.versions.minecraft.get()}"
    group = "brokken"
    version = modVersion
}

repositories {
    maven("https://maven.meteordev.org/releases")
    maven("https://maven.meteordev.org/snapshots")
    maven("https://repo.viaversion.com")
    mavenCentral()

    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven")
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }
}

// Libraries packed inside the jar
val jij = configurations.create("jij")

configurations {
    implementation.configure { extendsFrom(jij) }
    include.configure { extendsFrom(jij) }
}

dependencies {
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)

    // Other mods this one works with, needed only to compile
    compileOnly(libs.sodium) { isTransitive = false }
    compileOnly(libs.lithium) { isTransitive = false }
    compileOnly(libs.iris) { isTransitive = false }
    compileOnly(libs.baritone)
    compileOnly(libs.modmenu)

    // ./gradlew runClientGameTest -PwithSodium tests next to the most common performance mods
    if (providers.gradleProperty("withSodium").isPresent) {
        runtimeOnly(libs.sodium) { isTransitive = false }
        runtimeOnly(libs.lithium) { isTransitive = false }
    }

    jij(libs.orbit)
    jij(libs.starscript)
    jij(libs.discord.ipc)
    jij(libs.reflections)
    jij(libs.netty.handler.proxy) { isTransitive = false }
    jij(libs.netty.codec.socks) { isTransitive = false }
    jij(libs.waybackauthlib)
    jij(libs.minecraft.auth) {
        exclude("com.google.code.gson")
        exclude("com.google.errorprone")
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

// Also pack the libraries those libraries need. From Meteor Client's build, which bases it on
// BaseProject by florianreuth/EnZaXD (Apache License 2.0).
val jijExcluded = setOf("org.slf4j", "jsr305")
listOf("api", "implementation", "include").forEach { configName ->
    configurations.named(configName).configure {
        defaultDependencies {
            configurations.getByName("jij").incoming.resolutionResult.allComponents
                .mapNotNull { it.id as? ModuleComponentIdentifier }
                .forEach { id ->
                    val notation = "${id.group}:${id.module}:${id.version}"
                    if (jijExcluded.none { notation.contains(it) }) {
                        add(project.dependencies.create(notation) {
                            isTransitive = false
                        })
                    }
                }
        }
    }
}

loom {
    accessWidenerPath = file("src/main/resources/brokken-utility.classtweaker")
}

// Starts the real game and tries the menu and every module: ./gradlew runClientGameTest
fabricApi {
    configureTests {
        createSourceSet = true
        enableGameTests = false
        enableClientGameTests = true
        modId = "brokken_test"
        username = "BrokkenTest"
    }
}

// The modules written in Rust. On your own computer this runs cargo, so you need Rust installed.
// GitHub builds the library for every system first and passes the folder with -PnativesDir.
val nativesDir = providers.gradleProperty("nativesDir")
val buildRust = tasks.register<Exec>("buildRust") {
    workingDir = file("rust")
    commandLine("cargo", "build", "--release")
    inputs.files(fileTree("rust") { exclude("target/**") })
    outputs.dir("rust/target/release")
}

tasks {
    named<JavaExec>("runClientGameTest") {
        systemProperty("renderpearl.vulkan.allowcpudevice", "true")
        // -PextraMods=folder tests next to other people's mods
        providers.gradleProperty("extraMods").orNull?.let { systemProperty("fabric.addMods", file(it).absolutePath) }
        jvmArgs("--enable-native-access=ALL-UNNAMED")
    }

    processResources {
        val properties = mapOf("version" to modVersion)
        inputs.properties(properties)
        filesMatching("fabric.mod.json") { expand(properties) }

        if (nativesDir.isPresent) {
            from(nativesDir.get()) { into("natives") }
        } else {
            dependsOn(buildRust)
            from("rust/target/release") {
                include("libbrokken_core.so", "libbrokken_core.dylib", "brokken_core.dll")
                into("natives/local")
            }
        }
    }

    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    jar {
        from("LICENSE", "NOTICE.md")

        // The GPL says everyone who gets the jar must be able to get the source. Packing it inside settles that.
        into("META-INF/source") {
            from(rootDir) {
                include("src/**", "rust/**", "gradle/**", ".github/**", "*.kts", "gradle.properties", "gradlew", "gradlew.bat", "*.md", "LICENSE")
                exclude("rust/target/**")
            }
        }
    }
}
