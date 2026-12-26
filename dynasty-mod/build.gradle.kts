plugins {
    alias(libs.plugins.fabric.loom)
}

description = "DYNASTY Fabric mod: entrypoints and Minecraft integration."

base { archivesName.set("dynasty") }

repositories {
    // exclusiveContent stops Gradle from asking Maven Central for Modrinth's files first.
    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven") { name = "Modrinth" }
        }
        filter { includeGroup("maven.modrinth") }
    }
    mavenCentral()
}

loom {
    splitEnvironmentSourceSets()
    mods {
        register("dynasty") {
            sourceSet(sourceSets["main"])
            sourceSet(sourceSets["client"])
        }
    }
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(libs.versions.java.get().toInt())) }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(libs.versions.java.get().toInt())
}

dependencies {
    minecraft("com.mojang:minecraft:${libs.versions.minecraft.get()}")
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)
    "clientCompileOnly"(libs.iris) { isTransitive = false }

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)

    for (module in listOf("core", "persistence", "content", "strategy", "terrain", "combat", "rpg")) {
        implementation(project(":dynasty-$module"))
        include(project(":dynasty-$module"))
    }
}

tasks.processResources {
    val props = mapOf("version" to project.version, "minecraft" to libs.versions.minecraft.get(),
        "loader" to libs.versions.fabric.loader.get())
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

tasks.test { useJUnitPlatform() }

// Unit tests see the client as well: what it decides without the game running can be tested without one.
sourceSets.test {
    compileClasspath += sourceSets["client"].output
    runtimeClasspath += sourceSets["client"].output
}

// Headless server GameTests (`./gradlew :dynasty-mod:runGameTest`), in their own `gametest` source set so test
// code never ships in the mod jar. eula=true accepts the Minecraft EULA for the throwaway test server only.
fabricApi {
    configureTests {
        createSourceSet.set(true)
        modId.set("dynasty-gametest")
        enableGameTests.set(true)
        enableClientGameTests.set(true)
        eula.set(true)
    }
}

// The test server keeps its world between runs. Old chunks would hide changes to worldgen and make the speed test
// measure the disk instead of the generator.
val deleteGameTestWorld by tasks.registering(Delete::class) {
    delete(layout.buildDirectory.dir("run/gameTest/world"))
}
// The tests stand all over the continent at once; the default of a quarter of the machine's memory is not enough for that.
tasks.named<JavaExec>("runGameTest") {
    maxHeapSize = "6g"
    dependsOn(deleteGameTestWorld)
    // Some of the tests measure how long a tick takes, so nothing else may keep the machine busy.
    rootProject.allprojects.forEach { mustRunAfter(it.tasks.withType<Test>()) }
}
