# One look with Minecraft

Run by: Claude (automated) · Date: 2026-12-23 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1; check 7 with Iris 1.12.5, Sodium 0.9.4, Velumbra Shaders and Velumbra Materials 1.0.0

The rules are in [ASSET_GUIDELINES.md](../ASSET_GUIDELINES.md), section 1.1.

| # | Check | Result |
|---|---|---|
| 1 | People, weapons, items and emblems share Minecraft's pixel size | Pass, looked at in pictures from the game |
| 2 | Weapons are drawn as long as they cut (`bladesAreDrawnAsLongAsTheyCut`, now for nine weapons instead of four, and with the turn of their sprites) | Pass |
| 3 | All server GameTests | Pass: 41 of 41 |
| 4 | All pages of the guide fit the book with Minecraft's wider letters | Pass |
| 5 | Every page, shop, talk and bar in the narrowest window (427 x 240 GUI pixels) | Pass, looked at in pictures; three crowded spots were found and mended (companions, lords, the spell wheel) |
| 6 | Memory for pictures of people / of items, effects and the interface | 13.9 to 6.9 / 10.6 to 5.4 million pixels |
| 7 | The same scenes with Velumbra | Pass, looked at in pictures |
| 8 | What a frame of a battle costs, against the version before | About the same, one run each, without the graphics driver: 8.5 before and 8.2 ms now with the lines drawn up, 9.5 before and 10.4 ms now in the thick of the fight. Differences this small are within what two runs may differ by |
| 9 | Main menu and loading screen in whole pixels | Pass, looked at in pictures |
| 10 | Modpack 0.0.9 in an unchanged client with all 17 linked mods | Pass: reaches the menu with Velumbra on; the style scenes played with the same mods |

Faults found by playing 0.0.9, mended afterwards and looked at in the pictures of the chapter `stride`:

| # | Fault | Cause | Result |
|---|---|---|---|
| 11 | The blade of the arming sword was off the middle of its hilt | The sprite; falchion, bell maul and crosier had the same fault | Pass: all weapon icons looked at |
| 12 | The shield hung about a pixel off the fist | The gap that keeps knuckles out of its face was too wide | Pass: board against the fist, strap in the hand, nothing through the face |
| 13 | The head was thrown back and swung while walking and running | The look was turned by the lean of the chest a second time | Pass; `theHeadIsHeldStillAboveTheTrunk` guards it |
| 14 | The band behind compass, hints and news was open at its ends | It faded out in steps | Pass: a closed plate everywhere |
| 15 | After a defeat the weapon stayed below the screen, for as long as the last life had lasted when it was drawn; blows landed all the same | The raising of a weapon was timed by the clock of the old body | Reproduced, then Pass: in hand within 15 ticks, and the next click is a blow |
| 16 | News, banner and hint after a defeat covered each other | Each took its place without asking the others | Pass: news makes way for the banner, the hint waits for both |
| 17 | In the narrowest window the bar of a battle covered the list of troops | The new plates were wider than what they carry | Pass, looked at in the chapter `drill` |

All 41 server GameTests passed again; after them only the bar of check 17 and one label changed.

![Mended after playing](style-playtest.jpg)

![Before and after](style-before-after.jpg)
![In the game](style-game.jpg)
![With Velumbra](style-velumbra.jpg)

## Not checked

- Frames per second on a real graphics card. The container draws in software, so only the comparison in check 8 means anything.
- The whole tour from start to end in one go; its chapters were played in groups.
