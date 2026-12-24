# Castles that outdo the cities, and buildings that stand on their ground

Run by: Claude (automated) · Date: 2026-12-24 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1, land layout 5

| # | Check | Result |
|---|---|---|
| 1 | Every castle stands at least 15 blocks higher than any building of any town, and is at least 80 blocks wide (`everyCastleTowersOverEveryTown`) | Pass |
| 2 | Campaigns begun with an earlier edition keep the settlements they have (`earlierEditionsNeverChange`) | Pass |
| 3 | No building is more than a block off the ground around it (`everythingStandsOnItsOwnGround`); measured once on 40 worlds | Pass; before, 9 of 26 worlds had buildings 2 to 13 blocks off |
| 4 | Every road can still be walked (`everyRoadCanBeWalked`), a steep world included | Pass |
| 5 | Nothing floats, no ladder leads nowhere and every place can be reached, in every settlement of seed 15 (`FlawGameTests`) | Pass |

Not checked: the frame rate with Velumbra on a real graphics card.

A mountain road used to pull the land beside it to its own height, even where a house stood. That is what check 3 is about.

![Four castles and two towns](castles-and-towns.jpg)

![Gate, keep, throne hall and court](castles-inside.jpg)
