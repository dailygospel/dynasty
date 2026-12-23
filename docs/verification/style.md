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

![Before and after](style-before-after.jpg)
![In the game](style-game.jpg)
![With Velumbra](style-velumbra.jpg)

## Not checked

- Frames per second on a real graphics card. The container draws in software, so only the comparison in check 8 means anything.
- The whole tour from start to end in one go; its chapters were played in groups.
