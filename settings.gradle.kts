rootProject.name = "dynasty"

// Pure-Java modules: must never depend on Minecraft or Fabric (enforced by ArchUnit tests).
include("dynasty-core")
include("dynasty-persistence")

// Fabric modules are added once the Fabric toolchain is reachable (see docs/spikes/M0-status.md).
