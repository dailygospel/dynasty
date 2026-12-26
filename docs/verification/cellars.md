# Cellars, outlaws on the road, and the star clock

Run by: Claude (automated) · Date: 2026-12-26 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1. All of this answers Mason's first evening with 1.0.0-rc.1.

| # | Check | Result |
|---|---|---|
| 1 | No lamp in a gateway or the end of a street, in the towns, castles and villages of four worlds, and two older layouts; one that older land has there is taken away (`UndercroftTest`, `CellarGameTests`) | Pass. Before, about three gates in ten had one in the way |
| 2 | Stair, rooms and drain hang together under 54 castles of five worlds | Pass |
| 3 | Every room, bed, bench, cell and box of the homeland's gaols and undercroft can be reached on foot, and nothing floats (`FlawGameTests`) | Pass after two fixes: the turn of the stair below the landing and the lamp at its foot left no room for a head |
| 4 | Land that was made before gets its gaol or undercroft when somebody comes near, unless somebody has built there (`CellarGameTests`) | Pass |
| 5 | Servants, cooks, guards and prisoners live down there (`-Ddynasty.tour=cellars`) | Pass |
| 6 | Theft, arrest, the cell underground, sitting it out, paying, resisting, breaking out and the box of weapons (`-Ddynasty.tour=wanderer -Ddynasty.chapters=theft`) | Pass |
| 7 | Outlaws come for whoever is escorted, also between two neighbouring places (`WorkGameTests`) | Pass after a fix: on short roads, or when the player rode past the only spot, nobody ever came. That was the case between nearly half of all neighbours |
| 8 | Everybody who sets out has a star clock, and whoever set out before gets one, once (`CraftGameTests`) | Pass |
| 9 | The dial at the upper right touches nothing, at two sizes of screen, with news, banners and battles (`-Ddynasty.tour=screens`) | Pass. The tour found news over the name of somebody who had walked up to the player; that was so before |

![Under the castle](cellars-castle.jpg)
![The ways down](cellars-ways.jpg)
![The star clock](star-clock.jpg)

Darker nights: see [shaders.md](shaders.md).

## Not checked

- A whole burglary of a castle by a person, in by the drain and out again with the silver. The parts are tested, the thrill is not.
- A world of an earlier version, opened with this one. The test buries the places again instead.
- Campaigns begun with layouts 3 and 4: some of their castles have no room for an undercroft and keep the cell in the tower.
