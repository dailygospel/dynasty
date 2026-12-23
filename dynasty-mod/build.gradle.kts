plugins {
    alias(libs.plugins.fabric.loom)
}

description = "DYNASTY Fabric mod: entrypoints and Minecraft integration."

base { archivesName.set("dynasty") }

repositories {
    // GeckoLib only exists on its own Maven. exclusiveContent stops Gradle from asking Maven Central for
    // com.geckolib first (a wasted request that can fail the build when Central rate-limits CI with HTTP 429).
    exclusiveContent {
        forRepository {
            maven("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/") { name = "GeckoLib" }
        }
        filter { includeGroup("com.geckolib") }
    }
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
    implementation(libs.geckolib.fabric)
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
tasks.named("runGameTest") {
    dependsOn(deleteGameTestWorld)
}
