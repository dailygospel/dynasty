# DYNASTY

*A standalone single-player medieval fantasy RPG built on Minecraft Java.*

Begin as a nameless wanderer. Fight, trade and adventure across a procedurally generated continent of rival kingdoms. Earn renown, swear fealty, win land, build settlements with your own hands or your people's, master magic, command armies — and found a dynasty.

> **Project status: release candidate.** M0 to M11 are built: a simulated continent, the same continent to walk on, fighting, a first playable story, a place in the realm, its wars, gear to grow into, land to run, and crowns that ally, quarrel and besiege each other. You make a character, learn to fight from an old watchman, win back a village's stolen grain, hold another against a raid, follow "The Bell Below" to a vault under a hill, learn spells, trade, take contracts and lead a small company of soldiers and companions. You can serve a crown for silver, swear an oath to it and hold a village. Crowns raise armies and meet in the field, with up to 150 soldiers fighting at once and more behind them; you can ride with a host and lead part of it. Your crown can give you a castle or a town, where builders put up what you order, buildings you make by hand count as well, and a governor looks after things while you are away. Crowns make treaties and wars for reasons you can read, and take each other's castles and towns with ladders, rams, siege towers and trebuchets. You can wear a crown of your own, and "The Sundered Crown" can be played to any of its three endings. Nobody but its makers has played it through yet. See [docs/verification](docs/verification) for what has been checked and what has not. Nothing in this repository should be read as a working feature until a verification record says so.

## Target Platform (pinned, verified 2026-12-20)

| | |
|---|---|
| Minecraft Java | 26.4.1 |
| Java | 25 |
| Loader | Fabric Loader 0.20.1, Fabric API 0.170.0+26.4.1, Loom 1.20.2, Gradle 9.9.4 |
| Mappings | Mojang official names (26.x is unobfuscated) |
| Animation | DYNASTY's own skinned meshes and animator, for people and players alike |

## Documents

| Doc | Contents |
|---|---|
| [GAME_DESIGN.md](docs/GAME_DESIGN.md) | Vision, pillars, and every game system from the player's perspective |
| [TECHNICAL_ARCHITECTURE.md](docs/TECHNICAL_ARCHITECTURE.md) | Verified tech investigation, stack, layered architecture, modules, events, persistence, limits |
| [SYSTEMS.md](docs/SYSTEMS.md) | Per-system specs: data structures, rules, interfaces, tick order |
| [ROADMAP.md](docs/ROADMAP.md) | Milestones M0–M11 with deliverables, acceptance criteria and performance gates |
| [TESTING.md](docs/TESTING.md) | Test strategy, CI gates, in-game verification procedure |
| [ASSET_GUIDELINES.md](docs/ASSET_GUIDELINES.md) | Art direction, tools, formats, asset pipeline and review |

## Repository Layout

Built so far: `core`, `persistence`, `content`, `strategy`, `terrain`, `combat`, `rpg`, `simharness`, `mod`. The rest is planned.

```
dynasty-core/          pure Java: ids, events, clock, RNG
dynasty-persistence/   pure Java: save format, migrations, atomic IO
dynasty-strategy/      pure Java: continent, kingdoms, economy, armies and wars (later: diplomacy, AI)
dynasty-content/       data definitions and loaders
dynasty-terrain/       pure Java: block-level land, roads, settlement plans
dynasty-combat/        pure Java: fighting rules, animations, combat brain, battles, horses
dynasty-rpg/           pure Java: characters, spells, quests, dialogue, company, contracts
dynasty-world/         Fabric: worldgen, entities, physical AI
dynasty-bridge/        Fabric: strategic ↔ physical sync
dynasty-gameplay/      Fabric: magic, quests, construction
dynasty-client/        Fabric client: rendering, UI, audio
dynasty-mod/           Fabric: packaged mod and entrypoints
dynasty-simharness/    headless simulation CLI
art-src/               source art (Git LFS)
docs/
```

## Building

```bash
# Requires JDK 25
./gradlew build            # compile + all automated tests
./gradlew :dynasty-mod:runClient     # launch the game in dev
./gradlew :dynasty-mod:runGameTest   # headless server game tests (also part of build)
./gradlew :dynasty-mod:runClientGameTest  # scripted tour with a real client and screenshots (needs a display)
python3 tools/pack/build_pack.py --shaders <zip> --materials <zip> DYNASTY.mrpack  # the ready-to-play modpack
./gradlew validateContent  # check the JSON game data (also part of build)

# Generate worlds, simulate them, and write maps, chronicles and statistics
./gradlew :dynasty-simharness:run --args="--seeds 1-10 --years 100 --out build/harness"
```

Art and data that are drawn by scripts, run from the repository root (Python 3 with Pillow):

```bash
python3 tools/gen_blocks.py           # thatch and plaster
python3 tools/gen_ui.py               # interface sprites
python3 tools/gen_worldgen_data.py    # biomes, trees, plants
python3 tools/structures/ostrane.py   # all buildings and their blueprints
python3 tools/structures/looks.py     # what each people builds with
python3 tools/art/weapons.py          # weapon and shield models from the sprites in pixels.py (needs NumPy)
python3 tools/art/item_icons.py       # armour, food and keepsakes in the inventory
python3 tools/art/letters.py          # the hand-drawn capitals of titles
python3 tools/gen_icons.py            # emblems
python3 tools/gen_vanilla_ui.py       # Minecraft's own menus in oak and parchment
python3 tools/art/people.py           # people with a name
python3 tools/art/wardrobe.py         # faces, hair, clothes and hats for everybody else
python3 tools/art/effects.py          # combat particles
python3 tools/art/recordings.py       # sounds, from the recordings in art-src/audio (needs FFmpeg)
python3 tools/art/music.py            # music (needs FluidSynth and the MuseScore General library)
python3 tools/anim/build.py           # animations; tools/anim/preview.py draws contact sheets
```

## Contributing Rules

- Every change goes through a branch and pull request with green CI.
- Every feature claim must be backed by an automated test and an in-game verification record.
- No new dependency without a written justification in TECHNICAL_ARCHITECTURE.md §1.4.
- No raw OpenGL/Vulkan calls; rendering goes through Blaze3D and Fabric APIs.
- Save format changes require a schema version bump, a migration, and a fixture save.

## Legal

DYNASTY is an unofficial fan project and is not affiliated with Mojang Studios or Microsoft. It requires a legitimate copy of Minecraft: Java Edition and complies with the Minecraft EULA and Usage Guidelines. DYNASTY's assets are original, or made from sources in the public domain; `art-src/audio/SOURCES.md` and `art-src/motion/SOURCES.md` name them.
