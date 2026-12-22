pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "dynasty"

// Pure-Java modules: must never depend on Minecraft or Fabric (enforced by ArchUnit tests).
include("dynasty-core")
include("dynasty-persistence")
include("dynasty-content")
include("dynasty-strategy")
include("dynasty-terrain")
include("dynasty-combat")
include("dynasty-rpg")
include("dynasty-simharness")

// Fabric mod. In M0 a single module with split client/main source sets; dynasty-world, -bridge, -gameplay
// and -client are split out as they gain content (TECHNICAL_ARCHITECTURE.md §3).
include("dynasty-mod")
