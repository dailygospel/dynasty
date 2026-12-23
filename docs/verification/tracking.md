# Keeping track of belongings and progress

Run by: Claude (automated) · Date: 2026-12-23 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software) and without a sound device, OpenJDK 25
Versions: Minecraft 26.4.1

| # | Check | Result |
|---|---|---|
| 1 | Things put into a chest in the wilds are listed with place, distance and contents, also what lay in it before | Pass |
| 2 | Looking into a barrel in a village lists nothing; bread put beside somebody else's emeralds lists only the bread | Pass |
| 3 | A clicked chest shows on the compass once the book is closed, and leaves it when the player stands before it | Pass |
| 4 | A broken chest is forgotten | Pass |
| 5 | A large chest is one entry, whichever half is opened | Pass |
| 6 | The compass is told where a horse on its way is | Pass; the mark was behind the camera, so no picture shows it |
| 7 | Eight chests scroll, and all eight tabs fit the book | Pass at 1920x1080 |
| 8 | The journal opens "Your road so far" with story, side stories, places, rank, level, perks, spells and deeds | Pass |
| 9 | All 15 pages of the guide fit the book | Pass |
| 10 | Campaigns saved before this load, and begin with nothing noted (`SagaTest`) | Pass |

Checks 1 to 8 are the chapter `belongings` of the wanderer's tour, check 9 is `guide`.

![Belongings](tracking-belongings.jpg)
![Your road so far](tracking-progress.jpg)

## Not checked

- Enemies, battles and work are counted where their rewards are given; the counts were not watched over a whole playthrough.
