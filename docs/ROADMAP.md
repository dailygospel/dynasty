# DYNASTY — Development Roadmap

Status: **Draft v0.1 — awaiting project approval**

Rules for every milestone:
- A milestone is **done** only when all acceptance criteria pass, automated tests are green in CI, the in-game verification checklist has been executed and recorded (`docs/verification/M<n>.md` with date, build hash, results, screenshots/video), and performance targets are measured and met.
- No feature is described as complete in any document, changelog or message unless it meets the above.
- Each milestone ends with a short **playtest report** and a go/no-go for the next one.

Reference hardware for performance targets: see TECHNICAL_ARCHITECTURE.md §10.

---

## M0 — Foundation & Technical Spikes

**Goal**: a repository and build that prove the stack works on 26.4.1 and de-risk the unknowns.

Deliverables
- Git repo, Gradle multi-module skeleton (§3 of TECHNICAL_ARCHITECTURE), version catalog pinning exact versions resolved from Fabric's maven.
- CI (GitHub Actions): build, unit tests, ArchUnit layer rules, GameTests (headless server), content validation.
- `dynasty-core` event bus + clock + RNG streams, with tests.
- `dynasty-persistence` atomic writer, manifest, migration registry, with tests.
- **Spike A**: GeckoLib humanoid NPC with idle/walk/attack animation on 26.4.1 (Vulkan default backend and OpenGL).
- **Spike B**: player first-person + third-person attack animation via Player Animation Library *or* own animator. Decision recorded.
- **Spike C**: custom chunk generator that reads a stub `ContinentMap` (flat plateau at a hard-coded settlement site).
- **Spike D**: custom title screen replacing vanilla main menu.

Dependencies: none.
Acceptance criteria
- `./gradlew build` green locally and in CI from a clean clone.
- Client launches via `./gradlew runClient` on 26.4.1 with only Fabric API + GeckoLib + DYNASTY.
- Each spike has a recorded result (works / doesn't / workaround) in `docs/spikes/`.
- ArchUnit test fails if a pure-Java module imports `net.minecraft`.
Automated tests: unit (core, persistence), ArchUnit, 1 GameTest (NPC spawns and animates without exception).
In-game verification: launch client, see DYNASTY title screen, create a test world, spawn NPC via command, observe animations in both graphics backends.
Performance: empty world ≥ 120 FPS, MSPT ≤ 10 ms.

---

## M1 — Strategic World Core (headless)

Status: built, all acceptance criteria measured and met; see [verification/M1.md](verification/M1.md). Live wars and diplomacy are M8. Before then wars happen only in the generated history.

Deliverables: Continent generator (all stages, simplified history), kingdoms/clans/lords, settlements abstract model, economy v1 (production/consumption/prices, no caravans), campaign clock, persistence of all strategic sections, `dynasty-simharness` CLI producing a PNG map + stats.
Dependencies: M0.
Acceptance criteria
- Same seed ⇒ byte-identical serialized `ContinentMap` (tested).
- 100 simulated years run without exceptions or invariant violations across 50 seeds.
- Economy invariants hold (no negative stock; money conservation) across all seeds.
- Save → load → continue produces identical state to uninterrupted run (determinism test).
Automated tests: unit + property-based tests per stage; golden-map snapshot tests; save round-trip tests.
In-game verification: none (headless); review harness PNG maps for 10 seeds.
Performance: generation + 100-year history ≤ 30 s; strategic tick ≤ 2 ms.

---

## M2 — Physical World from Strategic Map

Deliverables: chunk generator + biome source driven by `ContinentMap`; rivers, roads, bridges; settlement plateaus; first culture's (Ostrane) village and castle templates (original assets); New Campaign wizard (seed, size); finite continent with ocean border.
Dependencies: M1, M0 Spike C.
Acceptance criteria
- Walking from any settlement to its neighbours along roads is possible without obstruction (automated path test on 5 seeds).
- Physical settlement positions match strategic map within 8 blocks.
- No vanilla villages or vanilla structures generate.
Automated tests: GameTests for structure placement and road continuity; worldgen determinism test.
In-game verification: new campaign, fly over continent, compare with harness map, visit 3 settlements.
Performance: chunk generation ≤ vanilla × 1.5 time per chunk; 60 FPS while flying at 12 chunks.
Status: built, all acceptance criteria met; see [verification/M2.md](verification/M2.md).

---

## M3 — Combat Core ("First Blood")

Deliverables: stamina, light/heavy attacks, block, perfect block, dodge, poise, swept hitboxes, damage types; 3 weapon classes (one-handed + shield, two-handed, bow); HUD (health/stamina); humanoid enemy NPC with combat brain; bandit group spawning.
Dependencies: M0 spikes A/B.
Acceptance criteria
- 1v1 against bandit is winnable using block/dodge and losable by button-mashing (playtest with 3 testers).
- No double-hits per swing; hitboxes match animation within tolerance (GameTest with fixed poses).
- Combat state is server-authoritative; client cannot cause damage without valid server attack.
Automated tests: unit (damage math, stamina), GameTests (hit registration, block, stagger).
In-game verification: scripted checklist — 10 duel scenarios, 1v3 skirmish.
Performance: 20 fighting NPCs ≤ 25 ms MSPT.

Status: built; every automated criterion met. The playtest with three testers is open. See [verification/M3.md](verification/M3.md).

---

## M4 — ★ FIRST PLAYABLE: "The Wanderer" (vertical slice)

**Goal**: 45–60 minutes of genuinely fun, polished play that proves the core fantasy at small scale.

Scope
- New Campaign → character creation (name, culture, starting background, attributes).
- One generated region set (whole continent generated; content focused on 1 kingdom: Ostrane).
- 1 town, 2 villages, 1 castle physically present and populated with schedule-driven NPCs.
- Combat (M3) + Progression v1 (skills by use for One-Handed, Shield, Archery, Evocation; 2 perks each).
- Magic v1: Evocation (Firebolt, Frost Lance) + Restoration (Mend). Mana, quick-cast wheel (4 slots).
- Economy v1: town market (buy/sell 10 goods), gold purse.
- Recruit up to 4 troops (1 troop tree, 2 tiers) + 1 authored companion with a short personal quest.
- Quests: 3 radiant contracts (clear bandit camp, deliver goods, escort) + 1 authored 3-stage quest leading to a small dungeon.
- 1 dungeon (8–10 rooms, mini-boss, boss).
- Strategic sim live in background: lords move, bandits spawn, prices change.
- Campaign map screen (read-only), journal, character screen.
- Save/Load/Autosave with crash recovery.
- Original assets for everything visible in the slice (see ASSET_GUIDELINES.md).

Dependencies: M1, M2, M3.
Acceptance criteria
- A new tester completes the slice's authored quest and dungeon without developer guidance.
- 0 crashes in 5 full playthroughs; no progression blockers.
- Kill the game process mid-save 20 times (automated) → campaign always loads (current or previous save).
- Every in-slice UI screen is DYNASTY-styled (no vanilla screens other than allowed inventory).
Automated tests: all previous + quest engine tests, save-kill test, GameTest smoke run of slice systems.
In-game verification: full scripted playthrough checklist (`docs/verification/M4.md`), recorded video.
Performance: ≥ 60 FPS in town, MSPT ≤ 35 ms avg; load ≤ 30 s.

Status: built; every automated criterion met. The playthrough by a new tester and the frame rate on the reference PC are open. See [verification/M4.md](verification/M4.md). Armour for the player was meant to be part of M4 and was not built; it is in M6.5.

The first playtest found the boss far too close to the start: ten minutes from the menu to the end of the vault. Two stories now come before "The Bell Below", the vault has a second lock, and its bosses have phases. See [verification/opening.md](verification/opening.md).

---

## M5 — Party, Companions, Dialogue, Factions

Deliverables: full dialogue system, 4 companions, lord encounters & relations, joining a faction as mercenary then vassal, influence, all 6 cultures' troop trees (stats; visuals may lag), renown/honour.
Acceptance: player can become vassal and receive a village fief through play; dialogue graph validator passes on all content.
Performance: no regression.

## M6 — Armies & Field Battles

Deliverables: armies, troop commands, formations, field battles up to 150 on-field units with reinforcement waves, auto-resolve calibrated against physical battles, mounted units v1.
Acceptance: 100v100 battle completes; auto-resolve within ±10% of physical win rates over 50 harness comparisons.
Performance: ≤ 50 ms MSPT avg, ≥ 45 FPS during 100-unit battle.

## M6.5 — Gear & Smithing

**Goal**: coin, quests and dungeons lead somewhere a player can see. The whole path, up to the Emperor, is in GAME_DESIGN.md §5.5; this milestone builds tiers 0 to 2 of it.

Deliverables: padded, leather, mail and plate armour for the player, visible on the character; three grades above plain; the smith's forge with steel billets and imperial steel; armour in shops by rank, on outlaws and on bosses; a storied piece at the end of each companion's quest.
Dependencies: M4, M5. Needed by M7 (a smithy of one's own), M9 (enchanting) and M10 (Crown-forged).
Acceptance
- A full set protects a player as well as the same kind protects a soldier; heavier kinds cost stamina.
- Every grade can be reached without the main story.
- Every kind and grade shows on the character, for others and in first person.
- Old saves load unchanged.
Status: see [verification/M6.5.md](verification/M6.5.md).

## M7 — Holdings & Construction

Deliverables: settlement management screen, policies, governors, blueprints (NPC builders), manual building registration, functional buildings affecting strategic stats, holding events, a smithy of one's own that betters gear for less.
Acceptance: a building built manually and one built by NPCs both register and change settlement stats; breaking required blocks unregisters it.
Status: see [verification/M7.md](verification/M7.md). Blueprints that players save themselves (GAME_DESIGN.md §9.2) were not built.

## M7.5 — Worn Trails

**Goal**: the land shows who passes through it. DYNASTY's own feature, not an added mod: grass, dirt and sand wear down where people really go.

Deliverables: ground that wears down in steps under players, riders, traders, patrols and marching armies; trails that grow back once nobody uses them; blocks that match the roads there are and look right with Velumbra.
Dependencies: M2 (roads), M6 (armies on the march), M7 (buildings and land of one's own).
Acceptance
- A busy route between two places without a road shows a trail after some time, including where nobody was near to watch; one that is abandoned grows back.
- Grounds of towns, castles and villages, fields, and whatever a player built are never worn away.
- Wear is saved with the campaign, and older saves load unchanged.
- No measurable cost to the server tick with a host of 150 on the march.
Status: built together with M10; see [verification/M10.md](verification/M10.md).

## M8 — Diplomacy, Wars, Sieges

Deliverables: full diplomacy screen, war lifecycle, AI kingdoms making war/peace with explanations, physical sieges with breach segments, siege engines.
Acceptance: 50-year harness runs show territory changes with no single kingdom snowballing in > 30% of seeds (balance target).
Status: built, acceptance met; see [verification/M8.md](verification/M8.md). Marriages, asking for vassalage and offers to change sides move to M9, where a player can wear a crown. Prisoners were left out.

## M9 — Sovereignty & Magic Depth

Deliverables: declare independence, laws, council, vassals; all 6 magic disciplines; strategic magic (ley, mage towers, rituals); enchanting of Masterwork gear; the Smithing skill; perks at every 25 points up to 300.
Status: built; see [verification/M9.md](verification/M9.md). Battle-mages and mage orders move to M10, with the faction questlines. Prisoners were left out.

## M10 — Main Campaign & Content Pass

Deliverables: "The Sundered Crown" main questline, faction questlines, 12+ companions, 6+ dungeon types with loot by tier, late-game crisis. Gear follows GAME_DESIGN.md §5.5: imperial steel in every vault of a shard, storied pieces from the faction questlines, one Crown-forged piece at the end of the main story.
Status: built; see [verification/M10.md](verification/M10.md). Battle-mages and the mages' college came with it. Prisoners were left out.

## M11 — Polish, Performance, Release Candidate

Deliverables: audio pass, VFX pass, UI polish, tutorials, accessibility options, localisation pipeline, packaged game instance, full regression.
Acceptance: 3 complete external playthroughs (Wanderer → Sovereign) without blockers; crash rate < 1 per 10 hours.
Status: built; see [verification/M11.md](verification/M11.md). Acceptance is open: it needs three people who play it from beginning to end.

---

## Dependency Graph

```
M0 ─► M1 ─► M2 ─┐
  └──► M3 ──────┴─► M4 (First Playable) ─► M5 ─► M6 ─► M8 ─► M9 ─► M10 ─► M11
                                            └──► M7 ──┘
```
