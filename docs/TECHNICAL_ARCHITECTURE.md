# DYNASTY — Technical Architecture

Status: **Draft v0.1 — awaiting project approval**
Last updated: 2026-12-20

---

## 1. Technical Investigation (verified 2026-12-20)

### 1.1 Platform Versions

| Component | Version | Status | Source |
|---|---|---|---|
| Minecraft Java | **26.4.1** (released 2026-12-17; 26.4 "Deep Freeze" released 2026-12-08) | Verified | [minecraft.net 26.4.1](https://www.minecraft.net/article/minecraft-java-edition-26-4-1), [Minecraft Wiki 26.4](https://minecraft.wiki/w/Java_Edition_26.4) |
| Java | **Java 25** (minimum for all 26.x) | Verified | Minecraft Wiki 26.4; [Fabric 26.1 post](https://fabricmc.net/2026/03/14/261.html) |
| Data pack format | 129 (26.4) | Verified | Minecraft Wiki |
| Resource pack format | 104 (26.4) | Verified | Minecraft Wiki |
| Fabric Loader | 0.20.1 | Verified (meta.fabricmc.net, builds) | M0 build |
| Fabric API | 0.170.0+26.4.1 | Verified (builds, GameTests pass) | M0 build |
| Fabric Loom | 1.20.2 (plugin id `net.fabricmc.fabric-loom`, no remapping). Needs Gradle ≥ 9.9 and a Java 25 daemon | Verified | M0 build |
| Gradle | 9.9.4 | Verified | M0 build |
| Mappings | **None needed.** 26.x jars are unobfuscated; Fabric uses Mojang's official names. Yarn is no longer officially supported. | Verified | Fabric 26.1 post |
| ~~GeckoLib (Fabric)~~ | Removed in M4 | Replaced by DYNASTY's own skinned meshes | M0 spike A |
| Player Animation Library | No 26.4 build (newest targets 26.1–26.3). **Not used**: DYNASTY has its own player animator (spike B) | Verified absent | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/player-animation-library/files/all), [Modrinth](https://modrinth.com/mod/player-animation-library) |
| Sodium / Iris | Sodium 0.9.4 and Iris 1.12.5+26.4.1 | Verified on OpenGL (tours with Velumbra Shaders 1.0.0, 2026-12-23); **Vulkan not checked** | [Iris](https://modrinth.com/mod/iris/version/1.12.5+26.4.1-fabric), [verification/shaders.md](verification/shaders.md) |

> Versions marked "Verified" were resolved from the official repositories and built in M0 (see docs/spikes/M0-spikes.md).

### 1.2 Key Platform Facts That Shape the Architecture

1. **Unobfuscated Minecraft (since 26.1).** No remapping step; stack traces are readable; mixins target real names. This substantially lowers the cost of deep engine integration, which DYNASTY needs. The build uses `implementation`/`compileOnly`, and `jar` instead of `remapJar`.
2. **Rendering backend transition.** 26.2 added an experimental Vulkan backend; per a 26.4 modding guide, Vulkan is now the default. OpenGL is planned for removal. **Rule: DYNASTY never makes raw OpenGL (or Vulkan) calls.** All custom rendering goes through Blaze3D's abstractions (render pipelines, `RenderType`/`ChunkSectionLayer`) and Fabric rendering APIs. This is the single most important rendering constraint.
   **Shader packs:** Iris draws vanilla render types with the pack and leaves out every pipeline it does not know. A new custom `RenderPipeline` must go through `ShaderPacks.known(...)`. The pack replaces our fragment shader, so a picture that our shader colours needs a coloured copy for packs (`tools/art/fluid.py`, `coloured`). `RenderTypes.lightning()` is drawn opaque by deferred packs; use `Glow.LIGHT` for see-through light.
3. **Renderer and screen registration** has moved to `BuiltInClientRegistries`; Fabric removed its own renderer registries. HUD drawing uses `HudElementRegistry` (the old `HudRenderCallback` is gone).
4. **More of the game is data-driven** (villager trades, worldgen density functions, data components). DYNASTY should use datapacks and data components for content wherever the vanilla format fits, and its own JSON/codec formats elsewhere.
5. **Single-player still runs an integrated server.** Client and server are separate logical sides in one JVM. All gameplay logic is server-side; the client renders and sends input. Honouring this split keeps the code correct and keeps a multiplayer door open.
6. **Fast churn.** Minecraft ships ~4 versions/year with breaking changes. DYNASTY must **pin one Minecraft version per release line** and only upgrade deliberately (see §9).

### 1.3 Loader Decision: Fabric

| Option | Assessment |
|---|---|
| **Fabric** | Stable 26.4 support, light loader, mixin-first, excellent for a "total conversion" that patches engine behaviour. **Recommended.** |
| NeoForge | 26.4 only in beta at time of writing. Richer built-in APIs (capabilities, registries) but heavier and less suited to deep engine replacement. |
| Quilt | No 26.4 build yet. Rejected. |
| Paper/plugins | Server-only, no custom rendering/UI. Rejected. |

### 1.4 Library Decisions

Principle: **every dependency must justify itself**, be actively maintained for the pinned version, and be replaceable behind an interface.

| Need | Decision | Rationale |
|---|---|---|
| Entity model + animation (NPCs, creatures, mounts) | **DYNASTY's own skinned meshes** (`client/render`), since M4; GeckoLib until then | Boxes on joints could not reach the quality bar: cloth and skin have to bend. Meshes, paints and clips are built by `tools/art/people.py` and `tools/anim/build.py`. |
| Player body animation (combat swings, casting) | **DYNASTY's own player-pose animator** (decided in M0 spike B: no Player Animation Library build exists for 26.4) using the same Blockbench animation JSON format | Avoids depending on a library that lags Minecraft releases; we only need a bounded set of poses. |
| Config | Own small codec-based config | Avoids a dependency for a trivial need. |
| UI | Own widget toolkit on top of vanilla `Screen` + `GuiGraphicsExtractor` | UI is a core differentiator; no current UI library is a safe long-term bet on 26.x. |
| Performance (Sodium, etc.) and shader packs | **Shipped in the modpack, not a dependency of the mod.** `tools/pack/mods.json` lists the mods; DYNASTY compiles against the Iris API and runs without it | Proven mods save work, and the game still starts without them. |
| Testing | JUnit 5 + Fabric's GameTest integration + Fabric client game tests | See TESTING.md. |
| Serialization | Mojang DataFixerUpper `Codec`s (already on classpath) for MC-facing data; same codecs for campaign data | No new dependency; schema-checked; well-suited to versioned saves. |

No other runtime dependencies are approved. Mods from Modrinth or CurseForge are welcome where they save work, support the pinned Minecraft version and have a licence that allows the use.

---

## 2. Architectural Overview

DYNASTY is organised as **five layers** with strict, one-directional dependencies. The two simulations (physical and strategic) never call each other directly; they communicate through a bridge and the event bus.

```
┌──────────────────────────────────────────────────────────────────────┐
│ PRESENTATION  (client only)                                          │
│  dynasty-client: renderers, animations, HUD, screens, campaign map,  │
│  audio, VFX, input                                                   │
└──────────────▲───────────────────────────────────────────────────────┘
               │ network payloads (S2C views, C2S intents)
┌──────────────┴───────────────────────────────────────────────────────┐
│ GAMEPLAY SYSTEMS  (logical server)                                   │
│  dynasty-gameplay: combat, magic, progression, quests, dialogue,     │
│  construction, party management, trading                             │
└──────▲──────────────────────────────────────────────────▲────────────┘
       │ commands / queries                                │ events
┌──────┴──────────────────┐   ┌─────────────────┐   ┌──────┴────────────┐
│ PHYSICAL WORLD SIM      │◄─►│ WORLD BRIDGE    │◄─►│ STRATEGIC SIM     │
│ dynasty-world (MC)      │   │ dynasty-bridge  │   │ dynasty-strategy  │
│ chunks, worldgen,       │   │ materialise /   │   │ (pure Java, NO    │
│ entities, AI, physics   │   │ dematerialise,  │   │ Minecraft import) │
│                         │   │ sync deltas     │   │ kingdoms, economy,│
│                         │   │                 │   │ diplomacy, armies │
└──────────▲──────────────┘   └─────────────────┘   └──────▲────────────┘
           │                                               │
┌──────────┴───────────────────────────────────────────────┴───────────┐
│ PERSISTENT CAMPAIGN DATA                                             │
│  dynasty-persistence: schema, codecs, migrations, atomic IO, backups │
└──────────────────────────────────────────────────────────────────────┘
                 ▲ all layers depend on ▼
┌──────────────────────────────────────────────────────────────────────┐
│ dynasty-core: ids, event bus, time, math, registry abstractions,     │
│ result types, logging. NO Minecraft imports.                         │
└──────────────────────────────────────────────────────────────────────┘
```

### 2.1 Why the strategic simulation is pure Java

- **Testable** with plain JUnit in milliseconds, no game boot.
- **Deterministic** and **fast-forwardable** (history generation, time skips, auto-resolve).
- **Insulated** from Minecraft version churn: the largest body of game logic never breaks on a Minecraft update.
- Can be run headless in a **simulation harness** for balancing (simulate 200 years, collect statistics).

---

## 3. Gradle Module Layout

```
dynasty/
├─ settings.gradle.kts
├─ build-logic/                 # convention plugins (java, testing, checkstyle)
├─ dynasty-core/                # pure Java 25
├─ dynasty-persistence/         # pure Java 25 (+ DFU codecs as compileOnly api)
├─ dynasty-strategy/            # pure Java 25
├─ dynasty-terrain/             # pure Java 25: continent map → block heights, roads, settlement plans
├─ dynasty-combat/              # pure Java 25: fighting rules, animation sampling, hit paths, combat brain
├─ dynasty-rpg/                 # pure Java 25: character sheet, spells, quests, dialogue, company, contracts
├─ dynasty-content/             # data definitions + loaders (pure Java) and datapack/resources
├─ dynasty-world/               # Fabric: worldgen, entities, physical AI (main source set)
├─ dynasty-bridge/              # Fabric: strategic ↔ physical sync
├─ dynasty-gameplay/            # Fabric: gameplay systems (server logic)
├─ dynasty-client/              # Fabric: client source set (rendering, UI, input)
├─ dynasty-mod/                 # Fabric: the shippable mod; entrypoints, wiring, fabric.mod.json
├─ dynasty-simharness/          # CLI tool: headless strategic simulation for balancing/tests
└─ docs/
```

- Pure-Java modules are plain `java-library` projects. A Gradle dependency check (ArchUnit test) **fails the build** if any of them import `net.minecraft.*` or `net.fabricmc.*`.
- Fabric modules use Loom with `splitEnvironmentSourceSets()` so client code cannot leak into server code.
- The final artifact is one mod jar (jar-in-jar for internal modules) plus a curated **game pack** (see §8).

---

## 4. Module Responsibilities and Interfaces

### 4.1 dynasty-core

Responsibilities: identifiers, game time, event bus, RNG streams, result types, logging facade.

```java
public record DynastyId(String namespace, String path) {}          // stable content ids
// strategic entities use small typed int ids: KingdomId, ClanId, LordId, SettlementId, RegionId

public interface GameClock {
    long tick();                     // strategic ticks since campaign start
    CampaignDate date();             // derived day/season/year
}

public interface EventBus {
    <E extends DynastyEvent> Subscription subscribe(Class<E> type, EventHandler<E> h, Priority p);
    void post(DynastyEvent e);       // synchronous, on owning thread
    void enqueue(DynastyEvent e);    // deferred to end of current tick
}

public interface RandomStreams {      // deterministic, named sub-streams from campaign seed
    SplittableRandom stream(String name);
    SplittableRandom stream(String name, long step);   // per day or year, so no RNG state is saved
}
```

### 4.2 dynasty-strategy (Strategic World Simulation)

Owns: regions, settlements (abstract state), kingdoms, clans, lords, parties, armies, markets, caravans, diplomacy, wars, laws, influence, strategic AI.

```java
public interface StrategicWorld {
    ContinentMap map();                              // immutable, safe on any thread
    StateView state();                               // read-only view
    GameClock clock();
    void advance(long ticks);                        // runs systems in fixed order
    CommandResult apply(StrategicCommand cmd);       // all mutation goes through commands
}

public sealed interface StrategicCommand permits
    MovePartyCommand, DeclareWarCommand, ProposeTreatyCommand, TransferHoldingCommand,
    SetPolicyCommand, RecruitTroopsCommand, ResolveBattleCommand, /* ... */ {}
```

- Built in M1: `SetTaxPolicy` and `TransferHolding`. The other commands arrive with their systems.
- Runs at **1 strategic tick = 1 in-game hour**, advanced by the world clock (default: 1 Minecraft day ≈ 1 strategic day).
- Systems run in a **fixed, documented order** each tick (see SYSTEMS.md §Tick Order).
- **Commands** are the only mutation path; each is validated and logged (useful for debugging and replays).

### 4.3b dynasty-combat (Fighting Rules)

`Fighter` is one side of a fight as a state machine that ticks 20 times a second. The server runs the real one, the client a predicted one for its own player, and tests run hundreds of them against each other. `Swing` finds the blade in the world from an animation, and `Brain` steers a fighter. Depends on Gson and on JOML (matrices and quaternions), both of which Minecraft ships, so neither adds anything to the jar. ArchUnit keeps Minecraft out.

### 4.3c dynasty-rpg (The Player's Story)

Pure Java: the character sheet (`character`), spells (`magic`), quests, conditions, effects and dialogue (`story`), the company (`company`), and contracts and shops (`work`). A `Saga` holds everything one player has done and is saved as an extra section of the campaign. Its data is in `data/dynasty/rpg/`; loading fails if a dialogue leads nowhere, or names a quest, spell or item that does not exist. `dynasty-mod` carries out what the rules decide (`saga`, `people`, `magic`, `vault`).

### 4.3a dynasty-terrain (Block-Level Land)

Pure Java. `LandModel` turns the 16-block grid of `ContinentMap` into the surface of any chunk (`LandChunk`: ground, water, bridge decks, cover) and a `SitePlan` for every settlement. A chunk depends on nothing but its position, so worldgen threads can ask in any order. Being headless, it lets the road-walking test cover every road of five continents in seconds.

The generator (`ContinentGenerator`) builds chunks straight from these heights. It does **not** go through vanilla noise and density functions, as first planned: a heightfield is exact to the block, which roads, bridges and building plots need, and it is faster. Vanilla still supplies carvers, features and lighting. `LiveLand` holds the model of the running campaign, because Minecraft creates generators from data long before a campaign is loaded.

Until later milestones need them as modules of their own, world, bridge and client code live as packages in `dynasty-mod`.

### 4.3 dynasty-world (Physical World Simulation)

Owns: chunk generator, biomes, structure placement, DYNASTY entities (humanoid NPCs, creatures, mounts, siege engines, projectiles), physical NPC AI, block-level settlement detection.

Key interfaces:

```java
public interface StrategicMapReader {                 // read-only, implemented by bridge
    RegionInfo regionAt(int blockX, int blockZ);
    Optional<SettlementSite> settlementAt(ChunkPos pos);
    RoadSegments roadsIn(ChunkPos pos);
}

public interface PhysicalSpawner {
    MaterializedGroup spawnGroup(GroupSpec spec, BlockPos anchor);
    void despawnGroup(MaterializedGroup g, DespawnReason r);
}
```

### 4.4 dynasty-bridge (World Bridge)

The only module that knows both worlds. Responsibilities:

- **Materialisation**: when the player is within *materialisation radius* (default 128 blocks) of a strategic party/settlement, create physical entities from abstract state.
- **Dematerialisation**: when out of range, fold physical state back (casualties, loot, position) into the strategic model and remove entities.
- **Battle handoff**: a strategic battle involving the player becomes a physical battle; the result is written back as a `ResolveBattleCommand`.
- **Construction sync**: block changes inside holdings are batched and re-validated into building functions.
- **Ownership rule**: for any fact, exactly one side is authoritative at a time. Abstract state is authoritative unless the thing is currently materialised.

### 4.5 dynasty-gameplay (Gameplay Systems)

Server-side systems that implement player-facing rules: combat resolution, magic casting, progression/XP, quests, dialogue, trade, construction jobs, party/companion management. Each system is a class implementing:

```java
public interface GameplaySystem {
    DynastyId id();
    void register(SystemContext ctx);      // subscribe events, register commands/payloads
    default void serverTick(TickContext t) {}
}
```

Systems talk to each other **only via events and documented service interfaces** obtained from `SystemContext`, never by reaching into each other's internals.

### 4.6 dynasty-client (Presentation)

Entity renderers (skinned meshes), player animation layer, HUD elements (`HudElementRegistry`), DYNASTY UI toolkit and screens, campaign-map renderer, VFX, audio, keybinds.
The client holds **view models** only, populated by S2C payloads. It never mutates game state; it sends C2S *intent* payloads (e.g. `CastSpellIntent`, `IssueOrderIntent`) which the server validates.

### 4.7 dynasty-persistence (Persistent Campaign Data)

See §6.

### 4.8 dynasty-content

Loaders and schemas for data-driven content: cultures, troop trees, items, spells, perks, quests, dialogue, events, blueprints, loot tables. Validation runs at load and in CI (`./gradlew validateContent`).

---

## 5. Event System

### 5.1 Two Buses

| Bus | Thread | Use |
|---|---|---|
| **StrategicBus** | Server thread, inside `StrategicWorld.advance` | `WarDeclared`, `HoldingTransferred`, `LordDied`, `PriceChanged`, `BattleResolved` … |
| **GameplayBus** | Server thread | `EntityHitEvent`, `SpellCastEvent`, `QuestStageChanged`, `BuildingValidated`, `SkillIncreased` … |

The bridge **relays** selected events between buses. Nothing else crosses.

### 5.2 Rules

- Events are **immutable records**.
- Handlers must not throw; exceptions are caught, logged with the event, and the handler is disabled after N repeated failures (crash resistance).
- Ordering: `Priority` (EARLY, NORMAL, LATE, MONITOR). MONITOR handlers cannot mutate.
- Cancellable events implement `Cancellable`; only EARLY/NORMAL may cancel.
- Events that cause mutations inside a tick are **enqueued** and drained at the end of the tick to avoid re-entrancy bugs.

### 5.3 Fabric Events and Mixins

Minecraft hooks (Fabric API events and DYNASTY mixins) are adapted into Gameplay events in exactly one place per hook (`dynasty-world/hooks`). Mixins are kept **minimal, documented and tested**: each mixin has a comment explaining why no API exists and a GameTest exercising it.

---

## 6. Persistence

### 6.1 Layout

```
<world>/                      # standard Minecraft world (chunks, player data)
<world>/dynasty/
    campaign.json             # header: schema version, seed, created, game version, checksum index
    strategy/
        kingdoms.dat          # compressed codec-encoded sections
        lords.dat
        settlements.dat
        parties.dat
        economy.dat
        diplomacy.dat
        quests.dat
    journal/
        commands-<day>.log    # optional command log (debug builds)
    backups/
        auto-<timestamp>/     # rolling, last 5
```

### 6.2 Guarantees

1. **Atomic write**: write `file.tmp` → `fsync` → atomic `rename` over `file`. Never write in-place.
2. **Consistent snapshot**: all sections are serialised from one strategic tick boundary; a save **manifest** listing each file + SHA-256 is written last. A save without a valid manifest is treated as incomplete and the previous one is used.
3. **Versioning**: every section has `schema_version`. `MigrationRegistry` holds ordered `Migration(from, to)` steps; loading an old save runs them in sequence; migrations are tested with fixture saves committed to the repo.
4. **No silent loss**: unknown fields from newer versions cause a clear refusal to load (no downgrade), never silent truncation.
5. **Off-thread IO**: serialisation snapshot taken on the server thread (copy-on-write of immutable records); compression and disk IO on a dedicated save thread.
6. **Recovery**: on corrupt section, offer: load last good backup, or load with that section reset (with warning).

### 6.3 Data Model Style

Strategic state uses **immutable records + persistent maps keyed by id** where practical, enabling cheap snapshots. Cross-references are by typed id, never object pointers, so sections serialise independently.

---

## 7. Networking (Integrated Server)

- All payloads are Fabric `CustomPacketPayload` records with `StreamCodec`s, registered in one `DynastyPayloads` class.
- **S2C views** are coarse-grained and versioned (e.g. `CampaignMapView`, `SettlementView`, `PartyView`) and sent on open/change, not every tick.
- **C2S intents** are validated server-side; the client is never trusted even in single-player (prevents a whole class of desync bugs).

---

## 8. Distribution: "Standalone Game" Feel

DYNASTY is delivered as a **curated game instance**, not a mod to drop into an existing install:

- A launcher-ready instance (Modrinth `.mrpack`, built by `tools/pack/build_pack.py`) containing: pinned Minecraft version, Fabric Loader, Fabric API, DYNASTY, the DYNASTY resource pack and datapack, default options (keybinds, video settings), and the custom title screen.
- Vanilla main menu, world creation and singleplayer list are replaced by DYNASTY's own campaign menus.
- Vanilla content that conflicts with DYNASTY (villages, villager trading, vanilla structures, End/Nether progression) is disabled or replaced via datapack and registry overrides.

---

## 9. Version Policy

- **Pin**: `minecraft=26.4.1`, exact Loader/API/Loom versions in `gradle/libs.versions.toml`.
- **Upgrade cadence**: evaluate each new Minecraft release; upgrade only between milestones, on a branch, with all automated tests and the in-game verification checklist passing.
- **Isolation pays off here**: `core`, `persistence`, `strategy`, `content` should need zero changes on a Minecraft upgrade.

---

## 10. Performance Budgets

| Area | Budget (reference: mid-range PC, 8-core, 16 GB, GTX 1660-class GPU) |
|---|---|
| Server tick (MSPT) | ≤ 35 ms average, ≤ 50 ms p99 during normal play; ≤ 50 ms avg during 100-unit battle |
| Strategic tick (`advance(1)`) | ≤ 2 ms average for a 7-kingdom, 80-settlement, 150-party world |
| Fast-forward | 200 years of history generation ≤ 60 s |
| Client FPS | ≥ 60 FPS at 12 chunks render distance in a town; ≥ 45 FPS in a 100-unit battle |
| Save | Strategic save ≤ 250 ms on server thread (snapshot), ≤ 2 s total off-thread |
| Memory | Default 6 GB heap allocation sufficient for 8k continent |
| Load | Campaign load to playable ≤ 30 s on SSD |

Every milestone has a performance gate (see ROADMAP.md).

---

## 11. Technical Limitations and Mitigations

| Limitation | Impact | Mitigation |
|---|---|---|
| Rendering backend in flux (OpenGL → Vulkan) | Custom shaders/raw GL break | Only Blaze3D abstractions; no raw graphics calls; isolate in `client/render` |
| Minecraft breaking changes 4×/year | Maintenance burden | Pin versions; pure-Java core; thin, documented mixin layer |
| Entity count / AI cost | Large battles stutter | On-field cap (~150), reinforcement waves, LOD AI (simplified AI for far units), batched pathfinding |
| Vanilla combat model (cooldown, raycast) | Doesn't fit action RPG | Replace attack handling with DYNASTY combat via mixin on attack input + server-side swept hitboxes |
| Player model animation in vanilla is limited | Combat feel | Own animator: one skeleton and one set of poses for the player and for people (M3) |
| Block-world structure destruction | Sieges | Pre-authored breach segments rather than free destruction |
| Chunk loading radius | Strategic world must exist outside loaded chunks | Strategic sim is abstract and chunk-independent by design |
| Mouse-direction attacks unsupported | M&B-style directional combat | Movement-key directional intent instead |
| Single main server thread | Long ops block ticks | Strategic AI evaluation budgeted per tick (time-sliced); IO off-thread |
| Players can edit the world arbitrarily | Exploits (cobble → gold), broken settlements | Diminishing conversion value; functional-building revalidation |

---

## 12. Coding Standards

- Java 25; records and sealed interfaces for data; no Lombok.
- Package-by-feature inside modules.
- Public APIs documented with Javadoc; `docs/api/` generated by CI.
- `Checkstyle` + `ErrorProne` (if compatible with Java 25 at M0; otherwise Checkstyle only).
- No static mutable singletons except the mod entrypoint wiring; everything else via constructor injection.
- Logging via SLF4J (shipped with Minecraft) with a `dynasty` marker per module.
