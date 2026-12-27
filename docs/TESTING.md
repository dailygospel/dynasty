# DYNASTY — Testing Strategy

Status: **Draft v0.1 — awaiting project approval**

Principle: **No unverified claims.** A feature is "done" only when it has automated coverage at the appropriate level *and* a recorded in-game verification.

---

## 1. Test Pyramid

| Level | Tooling | Scope | Runs |
|---|---|---|---|
| Unit | JUnit 5 | Pure-Java modules (core, persistence, strategy, content), pure math in gameplay | Every commit, < 60 s |
| Property-based | jqwik (test-only dependency) | Economy invariants, worldgen invariants, persistence round-trips | Every commit (bounded tries), nightly (extended) |
| Architecture | ArchUnit (test-only) | Layer rules: no `net.minecraft` in pure modules; client code not referenced from server code; gameplay systems don't import each other's internals | Every commit |
| Content validation | `./gradlew validateContent` | All JSON content parses, cross-references resolve, translation keys exist | Every commit |
| Simulation | `dynasty-simharness` (`soakTest`) | 50 seeds × 100 years: invariants, speed targets, and balance ranges, including the worst-off town | Every PR (about 90 s) |
| GameTest (server) | Fabric GameTest API, headless | Entity behaviour, combat hit registration, structure placement, construction validation, quest triggers | Every PR |
| Client game tests | Fabric client game test API | Screens open, title screen replacement, HUD renders without exceptions, screenshot comparisons for key screens | Every PR (where CI supports a virtual display) / nightly |
| Save robustness | Custom harness | Kill-during-save, corrupted section, old-version fixtures, migration chain | Every PR |
| Performance | Benchmark GameTests + JMH for strategy | MSPT, strategic tick time, generation time | Nightly with trend tracking; gate at milestone end |
| Manual in-game | Verification checklists | Feel, visuals, audio, flow | Each milestone + before any release |

Test-only dependencies (JUnit, jqwik, ArchUnit, JMH) are not shipped.

---

## 2. Determinism Tests

- Same `CampaignSettings` ⇒ identical serialized `ContinentMap` (hash compared).
- `advance(n)` then save/load then `advance(m)` ≡ `advance(n+m)` (state hash compared).
- Named RNG streams: adding a new stream does not change existing outputs (regression test).

`DeterminismTest` compares worlds with `dynasty-strategy/src/test/resources/golden-worlds.txt`. When a change to the simulation is intended, update the file and review the diff:

```bash
./gradlew :dynasty-strategy:test --tests '*DeterminismTest' -Dgolden.update=true
```

`-Dfixture.create=true` writes the fixture save of a **new** schema version. Never regenerate a fixture for a version that players may have saves in.

## 3. Persistence Tests

- Round-trip every `PersistentSection` (random generated states).
- **Fixture saves**: every released schema version keeps a fixture save in `src/test/resources/saves/v<N>/`. CI loads every fixture through the migration chain.
- **Crash simulation**: write save in a child process, kill at random points (100 iterations); assert that load always yields either the new or the previous consistent save.
- **The whole game**: `python3 tools/verify/savekill.py 20` starts a real server with a campaign, lets it save without pause, kills the process and starts again on what is left. Takes about five minutes.
- **Corruption**: flip bytes in each section; assert detection via checksum and correct recovery offer.

## 4. Gameplay GameTests (examples)

- `combat/light_attack_hits_once` — NPC dummy at reach; swing; exactly one `EntityHit`.
- `combat/perfect_block_staggers` — scripted timing.
- `magic/firebolt_ignites` — projectile hits target, fire damage applied, mana consumed.
- `HoldingGameTests.bothKindsOfSmithyCountAsLongAsTheyHaveAnAnvil`: builders put up a smithy, another is built by hand and entered; both count, neither does without its anvil, both do again with a new one.
- `quest/clear_camp_completes` — spawn camp, kill occupants via commands, assert stage advance.
- `worldgen/road_continuity` — sample road chunks between two settlements; assert continuous walkable path.

Combat tests put real server players into the world with nobody at the keyboard (`Swordsman`). Some stand still, some fight with the habits of a good player or of a button masher.

`FollowGameTests` leads a companion, somebody under escort and a whole company about, on foot and on horseback: over open ground, between trees, through a river, through a door that falls shut and up the stairs. Nobody may jump, stop and start, or run in circles. `-Ddynasty.follow.trace=true` writes down every step.

`SiegeGameTests` breaks a castle's wall and has it mended, block for block, and storms a castle, a town and a breach with soldiers in the real world. The storms run in an environment of their own because each needs a place to itself. The same assaults without the game:

```bash
./gradlew :dynasty-simharness:battles --args="storm castle whole ostrane:levy=30,footman=35,bowman=35 ostrane:levy=10,footman=15,bowman=15 30"
```

One group of tests can be run on its own: `JAVA_TOOL_OPTIONS=-Dfabric-api.gametest.filter=dynasty-gametest:*duels* ./gradlew :dynasty-mod:runGameTest`.

### Small flaws in the world

`FlawGameTests` looks for what a player notices and a designer overlooks: blocks and timber that float or meet only at an edge, blocks that would drop or change as soon as something next to them moves, ladders and stairs that lead nowhere, places that cannot be reached on foot, and people who would stand inside a wall. `Surveyor` measures; the tests take it through every building, the first village and its surroundings, each kind of wilderness, the places quests lead to, and ruins. What they find is written to `dynasty-mod/build/run/gameTest/flaws-*.txt`.

They look at the world of seed 0. Before a change to buildings or land is finished, look at a few more:

```bash
JAVA_TOOL_OPTIONS="-Ddynasty.seed=11 -Dfabric-api.gametest.filter=dynasty-gametest:*flaw*" ./gradlew :dynasty-mod:runGameTest
```

With `-Ddynasty.flaws.everywhere=true` the homeland's test walks every settlement of the world, which takes a few minutes.

The client tour `-Ddynasty.tour=flaws` takes pictures of the same kind of places, for what only an eye can judge.

A change to where buildings stand needs a new `LandModel.LAYOUT`: campaigns remember the edition they were begun with, so that towns which already stand stay as they are.

### Client game tests without a screen

Minecraft needs an sRGB framebuffer, which Xvfb's GLX does not have but Mesa's EGL does. On Debian or Ubuntu, with `libegl1 libegl-mesa0 mesa-vulkan-drivers xvfb` installed:

```bash
export SDL_VIDEO_FORCE_EGL=1 SDL_VIDEO_X11_FORCE_EGL=1 LIBGL_ALWAYS_SOFTWARE=1
xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew :dynasty-mod:runClientGameTest
```

`-Ddynasty.tour=wanderer` (or `campaign`, `combat`, `battle`, `flaws`, `resume`) picks one tour (`towns` photographs one settlement after the other: `-Dtour.towns=4` so many of a kind, `-Dtour.sites=0,8` only these, `-Dtour.walk=true` at eye level from the road, behind the gate and on the square), and `-Ddynasty.chapters=vault,bell` some chapters of the wanderer's: `guide`, `ride`, `arrival`, `road`, `village`, `book`, `belongings`, `magic`, `town`, `neighbours`, `smith`, `camp`, `stones`, `vault`, `bell`, `home`, `company`, `banner`, `next`, `work`, `friends`, `parade`, `service`, `oath`, `muster`, `war`, `meal`, `rule` (asks for a castle; `-Dtour.seat=town -Dtour.seed=1` for a town), `throne` (a wedding, a crown and its first law), `arcane` (a mage tower, a ritual by day and night, and the ley on the map), `theft`, `burglary` (into a castle by the drain on foot, a theft seen, the castle's own cell and out again), `lodging`, `plunder`, `stride` (sword, shield and head while standing, guarding, walking and running, and what is in hand after a defeat; only when it is named), `follow` (a companion and somebody under escort along a real road, on foot and on horseback, measured tick by tick as the player's game shows them; only when it is named), `style` (people, weapons, spells and menus close up, for judging the look; only when it is named). Chapters that are left out are replaced by what they would have changed. `drill` runs only by itself: a battle staged on the spot, with every lesson the coach gives and the orders they are about (`-Dtour.size=50`). `-Dtour.width=640` makes window and pictures smaller, which a shader pack drawn in software needs. `-Dtour.fast=true` takes no pictures. `-Dtour.world=/path/to/saves/World` goes on in a copy of a saved world instead of making a new one: name the chapters that are still to be played, and nothing is made up for the others; `-Dtour.deeds="join isolde,coin 500"` are `/dynasty tell` deeds to begin with. All of them go into `JAVA_TOOL_OPTIONS`.

`python3 tools/verify/playthroughs.py` plays all chapters in one go, once in each of five new worlds, and reports crashes and dead ends. Run it alone: `runGameTest`, and so `build`, empties the folder the client plays in. The chapter `reel` films staged scenes tick by tick and writes down every sound the game plays; `python3 tools/verify/reel.py out.mp4` cuts them into a video. `-Dtour.scenes=brawl,bout` films only the scenes named; a full reel takes about 25 minutes without a graphics card.

The tour `older` (`-Ddynasty.tour=older -Dtour.world=/path/to/saves/World`) opens a copy of a world that an earlier version has made, looks at a village, a castle and a town, saves, and fails if whoever comes back is not who left. Make the world with the wanderer's tour in a checkout of that version; it lies in `dynasty-mod/build/run/clientGameTest/saves`.

The tour `saves` (`-Ddynasty.tour=saves -Dtour.world=/path/to/saves/World`) lays out copies of a world, deletes some from the list of campaigns by its buttons and presses "Continue"; it fails if the list shows an empty page or an older campaign than the newest one left is opened. It takes about a minute.

The tour `screens` (`-Ddynasty.tour=screens`) opens every screen, every counter, every page of the book and every step of every story, filled with long names and high numbers, on screens of three sizes. `Ledger` notes where each word, emblem, bar and panel is drawn, and the tour fails if words run into something, leave their panel or are covered. Run it after any change to a screen. `-Dtour.fast=true` takes pictures only of what is wrong, and `-Dtour.widths=854` looks at one size alone (854, 960 or 1280). `-Dtour.only=counters`, `book` or `display` looks at one part alone; `display` is what is on the screen while one walks about and fights: the battle, the wheels of orders and spells, and the great enemies. All of it takes about ten minutes.

`LanguageTest` fails if the code asks for words that do not exist or a translation lost a gap, and writes everything the game can say to `dynasty-mod/build/words/en_us.json`. `tools/lang/pseudo.py` turns that into a language nobody speaks and switches it on, to see in the tour `screens` what is not translated anywhere; see [TRANSLATING.md](TRANSLATING.md).

On a real machine players can measure as well: Settings, Speed, "Measure the frame rate" times every frame for a minute and writes average, slowest hundredth and longest frame to `dynasty-pace.txt` in the folder of the game.

The tour `battle` puts up what an army is made of and films it. `-Dtour.scenes=` picks from `stable` (horses of all peoples), `riders`, `ride`, `camp`, `field` (a battle from its lines to its end), `inside` (a battle as whoever fights in it sees it, and how the beaten leave), `afar` (the same soldiers in full and as the simple figures one sees from far away) and `pace` (what a frame costs on an empty field, before the horn and in the thick of the fight; `-Dtour.side=100` for more than fifty on each side). `-Dtour.sides=druhmar,grael` says who fights. The same for the squares of towns: `-Ddynasty.tour=towns -Dtour.walk=true -Dtour.pace=true -Dtour.sites=0,8`. The log says how many milliseconds a picture took, how long the slowest hundredth and the longest, and what a tick of the server cost. `python3 tools/verify/pace.py dynasty-mod/build/run/clientGameTest` then says what the time went into, apart for the picture and for the shadows of a shader pack.

The tour `magic` casts every spell on a green in the sky, seen from behind and through the caster's eyes, and takes pictures from the first gleam to the last ember. Then it lays every weapon enchantment on a sword and strikes with it. `-Dtour.scenes=ward,starfall,emberbrand` picks spells and enchantments, `-Dtour.night=true` shows them in the dark. `MagicGameTests` holds what the spells and perks must do, `CraftGameTests` the same for enchantments and daily work.

The tour `siege` storms places of the generated continent and films it. `-Dtour.scenes=` picks from `works` (trebuchets batter a castle until its wall is down), `castle`, `town` and `breach`; `-Dtour.host=100` says how many storm, `-Dtour.every=160` how many ticks lie between two pictures. Without a graphics card one assault takes about ten minutes.

`/dynasty siege 100` stages an assault on the nearest castle or town, `/dynasty siege 100 breached` one through a hole in its wall, and `/dynasty horn` starts it. `/dynasty siege works` sends trebuchets against it, and `/dynasty siege lift` ends all of it and mends the wall.

To run a tour with the modpack's mods and Velumbra, put the mods (without Fabric API) into `dynasty-mod/build/run/clientGameTest/mods`, the packs into `shaderpacks` and `resourcepacks` beside it, and add `-x :dynasty-mod:deleteGameTestRunDir` to the command, which would empty that folder.

### Battles without the game

`./gradlew :dynasty-simharness:battles --args="fight ostrane:footman=40,bowman=10 grael:levy=60 100"` fights a battle a hundred times, soldier by soldier, in a few seconds, and says what the resolver would have made of it. SYSTEMS.md §8 tells how the resolver is measured.

### Tests that throw dice

No two battles in the game are alike, so `BattleGameTests` must allow for luck. Before setting a limit, fight often enough to know how far apart battles are, and note the numbers beside the limit: it should not fail by chance more than about once in a thousand builds. `battlesGoAsTheyDoOnTheMeadow` fights on when a result looks odd and judges all battles together. `JAVA_TOOL_OPTIONS=-Ddynasty.battle.times=100` makes it fight each match a hundred times, and `-Ddynasty.duel.rounds=40` has `duelsGoToSkillAndNotToHammering` fight every duel forty times; a good player wins about 84 in 100 of them.

## 5. In-Game Verification Procedure

For each milestone, `docs/verification/M<n>.md` contains:
1. Build hash, date, tester, hardware, graphics backend (Vulkan / OpenGL).
2. Numbered checklist steps with expected results.
3. Actual result (pass/fail/notes) per step.
4. Performance readings (F3 / debug overlay + `/dynasty perf` dump).
5. Screenshots or a video link for visual items.
6. Bugs filed for every failure.

Both graphics backends must be checked while OpenGL remains available.

## 6. Debug Tooling (built in from M0)

- `/dynasty perf` — MSPT breakdown per DYNASTY system.
- `/dynasty ai explain <lord>` — last strategic decision with scores.
- `/dynasty state dump <section>` — JSON dump of strategic state.
- `/dynasty sim advance <days>` — fast-forward.
- Debug overlay: hitboxes, AI targets, formation slots, materialisation radius.

## 7. CI Gates

A PR cannot merge unless: build, unit, property (bounded), ArchUnit, content validation, GameTests, and save robustness pass. Performance regressions > 10% on tracked benchmarks raise a warning and require explicit sign-off.
