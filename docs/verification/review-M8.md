# Review of everything through M8

Build: branch `claude/project-thread-kda2w3` · Run by: Claude (automated) · Date: 2026-12-25 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software) and without a sound device, OpenJDK 25

The code was read, all tests were run twice, and the parts that no milestone had played together were played.

## Found and mended

| What a player would have met | Cause | Check |
|---|---|---|
| Some new worlds crashed before they began (seed 11 with the default settings) | A stepped wall round a large keep fits in one try of a thousand, and the planner gave up after 6000 | `LandTest.aCastleWithoutRoomGetsAnotherPlan`; 86 worlds with the default settings and 61 of all sizes were made without another crash |
| Resting twice in a row lost the realms a day: no taxes, building or marches | The realms read the hour, not the day | `NightGameTests`, `CampaignManagerTest`. Worlds where it happened catch up |
| Half a building stayed after it was pulled down | Blocks in chunks that were not loaded were skipped | `HoldingGameTests` |
| A firebolt against a house burned those inside, and made its caster a criminal | The burst did not ask for walls | `WandererGameTests.fireDoesNotBurstThroughWalls` |
| A lord with no castle to give did not say so: the choice was missing | Only towns had an answer for that | `WandererTour`, chapter `rule`, seed 7 |
| After a theft some guards never let go: they stood where they had spoken to the thief, even once the fine was paid, and at the next theft they spoke from too far away to be heard, three times, and then drew | Minecraft asks half of all creatures on even ticks only and the other half on odd ones; the guards looked every tenth tick of their own | `LawGameTests.guardsLetGoOfWhoHasPaid`, which fails without the change; `WandererTour`, chapter `theft` with companions, three failures before and none after |
| Three pages of the guide lacked their last lines | Longer texts, and a check that had not been run since | `WandererTour`, chapter `guide` |
| War horns were 4 to 8 dB louder than everything round them | Levels of the recordings | Measured; not heard |
| Rarely, a crash while leaving a campaign | Minecraft counts creatures while the player is taken out of its list | Reading Minecraft's code; it could not be provoked |
| Hundreds of errors in the log while land was made | Reads over the edge of a chunk that are allowed but reported | 186 in one test before, none after |

Two tests that failed by chance were mended as well: `wallsFallAndAreMended` and `aVassalIsHeardAtCourt`.

## The raid that never ended

In the failed runs the defender stood in a pit two blocks deep, and an archer above could not be reached. Creepers had blown the pit; since vanilla's monsters are kept out of the tests it has not happened again. DYNASTY's own world has no such monsters. The safeguard against outlaws nobody can reach stays.

## Balance

A practised player (`Swordsman`, who blocks, dodges and strikes when it is safe), eight fights each, alone, without tonics. From level 10 on in mail.

| Level | One guard | Two guards | One cutthroat | Two cutthroats and a brute |
|---|---|---|---|---|
| 1 | 3 and 6 | 1 and 4 | 7 and 7 | 3 and 6 |
| 5 | 3 and 7 | 1 and 6 | 8 and 8 | 7 and 6 |
| 10 | 8 and 8 | 4 and 7 | 8 and 8 | 8 and 8 |
| 16 | 8 and 8 | 4 and 7 | 8 and 8 | 8 and 8 |

First number: arming sword and round shield; second: greatsword. Guards come in threes, so a thief had better run, and outlaws stop being a danger one by one at about level 5. Nothing was changed.

## Played

`WandererTour` plays the whole game from the menu, by hand and eye of a real client. It was run in parts, with the parts that were skipped told to the game, in worlds nobody had looked at before:

- Seeds 7 and 42: the opening, every chapter of the story, companions, jobs, service, oath, war, ruling, theft, lodging, plunder and wild horses.
- Seeds 3 and 27: the bigger castles of [castles.md](castles.md) with the player as their holder. Seed 1: a town.
- `FlawGameTests` in worlds 5 and 19: no flawed house, street or wall.

What stopped it on the way were three guide pages (above) and places where the script no longer fitted the game. In seed 7 the lord's castle was conquered while the player served him. The game takes that well: the service counts for nothing with the new crown, and other ways to an oath stay open.

## Sieges

Three towns and a castle were stormed by 100 against 40 in six runs. The attackers won every time. Between 15 and 60 fell, and nobody left the field without falling or running. Twice those within gave up soon after the wall was lost; the test allows that now.

With nothing else running, the server needed 5.8 ms (Llanoch) and 5.5 ms (Saroun) for a tick on average while 140 soldiers fought over a wall, 9 ms or less in 95 of 100, and 38 ms at worst. It has 50. So a siege leaves the server room to spare, and what is left to see is the drawing.

## Not checked

- Frames per second with a real graphics card, with or without Velumbra.
- How anything sounds. Only levels were measured.
- The crash on leaving a campaign could not be provoked, so its fix rests on reading the code.
- Balance was judged with a scripted fighter, not by a person.
