# The opening: two stories before the first boss

Run by: Claude (automated) · Date: 2026-12-24 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1, together with the starter horse, stamina, loot and arrest, belongings, street lamps, the blended look and the new town shapes

| # | Check | Result |
|---|---|---|
| 1 | From the main menu to Maud's thanks for the bell, with a real client: `WandererTour`, chapters `arrival` to `next` in one go | Pass, 18 minutes |
| 2 | Hob's lesson can be finished with the keys a player has, and ends when he has seen everything | Pass |
| 3 | A simulated player really beats the thieves, the raid and all three watches (`ChapterGameTests`) | Pass |
| 4 | What the raid costs a careful player with a Fine sword and leather armour | 0 to 3 Herb Tonics in 36 of 39 runs, once each 5 and 7, and once a defeat; the story hands out 3 |
| 5 | A raid that is run away from is lost, and can be tried again | Pass |
| 6 | The seal does not turn before all three stones burn | Pass |
| 7 | The Warden and the Prelate call for help at half their health; the floor bursts at the end | Pass |
| 8 | A good fighter in starting clothes against either great guard, in simulated duels (`DuelTest`) | Wins less than 1 in 100 |

![Hob, the thieves, the raid, Red Hamo](opening-chapters.jpg)
![Two watch-stones, the Warden and the Prelate in their second phase](opening-bell.jpg)

## Not checked

- How long it takes. The tour is teleported from place to place. Estimated: 15 to 20 minutes for the first story and 30 to 40 for the second, before "The Bell Below" begins.
- How hard it feels. The tour strikes its enemies down once their fights have been seen; only a person playing can tell.
- "The two jobs from the board" of the second story are granted by the tour; the chapter `work` plays such jobs by themselves.
