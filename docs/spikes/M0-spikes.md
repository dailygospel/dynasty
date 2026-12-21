# M0 Technical Spikes — Results

Date: 2026-12-20 · Minecraft 26.4.1 · Fabric Loader 0.20.1 · Fabric API 0.170.0+26.4.1 · Loom 1.20.2 · Gradle 9.9.4 · Java 25 · GeckoLib 5.6

"Verified headless" means it passed in a dedicated GameTest server in CI/dev. "Needs in-game check" means it compiles and its server-side logic is tested, but nobody has looked at it on screen yet. Rendering cannot be checked in the build container (no GPU). See `docs/verification/M0.md`.

| Spike | Result | Evidence | Status |
|---|---|---|---|
| A. GeckoLib humanoid NPC | Works server-side. `dynasty:wanderer` on the standard DYNASTY rig with `idle`, `walk` and a triggered `attack_one_handed_light_1` animation | GameTest `wandererSpawnsAndTicks` | Verified headless + in-game (Vulkan, 2026-12-20) |
| B. Player animation | **Decision: own animator.** No Player Animation Library build exists for 26.4 (newest builds target 26.1–26.3). `PlayerPoseAnimator` plays the same Blockbench JSON format on the vanilla player model through one mixin | Parser unit tests (4) | Verified in-game (Vulkan, 2026-12-20). Third-person only; first-person arms are M3 work |
| C. Worldgen from a stub map | Works. A `dynasty:settlement_plateau` density function wraps vanilla `final_density` and flattens terrain to y=90 within 48 blocks of (0,0), blending out over 40 blocks | GameTests `overworldUsesSettlementPlateau` and `plateauTerrainIsFlat` (3 seeds × 5 points, all y=90); a deliberately wrong expectation was checked to fail | Verified headless + in-game look (Vulkan) |
| D. Custom title screen | Works in code. The vanilla title screen is replaced on every open (startup and after leaving a world) | Compiles against 26.4.1 | Verified in-game (Vulkan, 2026-12-20) |

## Findings that change earlier assumptions

1. **Loom 1.20.2 needs Gradle ≥ 9.9 and a Java 25 Gradle daemon.** The repo now pins Gradle 9.9.4 and `gradle/gradle-daemon-jvm.properties` (toolchainVersion=25).
2. **The density function API was rewritten in 26.x.** It now uses `compileSampler`, `DensitySampler` and `DfRewriteRule`, and the old `compute`/`fillArray` are gone. Older worldgen tutorials no longer apply.
3. **Keyboard constants are no longer GLFW codes.** `InputConstants.KEY_V == 25`, and `InputConstants.Type.KEYSYM` is now `KEYBOARD`. Always use `InputConstants`.
4. **Screens draw through `GuiGraphicsExtractor`** (`extractRenderState` / `extractBackground`), and screens open via `minecraft.gui.setScreen(...)`.
5. **Entity renderers register into `BuiltInClientRegistries.ENTITY_RENDERER`** via `EntityRenderers.register` (made public by Fabric's transitive access wideners).
6. **GeckoLib is hosted on its own Maven** (`dl.cloudsmith.io/public/geckolib3/geckolib/maven`), with artifact `com.geckolib:geckolib-fabric-26.4:5.6`. Assets go under `assets/<ns>/geckolib/models/` and `geckolib/animations/`.

## Open items carried into M1/M3

- Player first-person arm animation (M3).
- Elbow bending on the player is impossible with the vanilla player model, which has no forearm part. M3 decides between a custom player model and accepting a straight arm.
- Molang and catmull-rom easing are not supported by the DYNASTY animator yet. The parser rejects Molang with a clear error.
