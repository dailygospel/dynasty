# Guiding the player

Run by: Claude (automated) · Date: 2026-12-23 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1; checks 6 and 7 with Iris 1.12.5 and Sodium 0.9.4

| # | Check | Result |
|---|---|---|
| 1 | A new character has a first thing to do: Maud is named on screen and marked on the compass | Pass |
| 2 | All 14 pages of the guide fit the book | Pass |
| 3 | A vanilla sword says that it is a tool here, not a weapon | Pass |
| 4 | After the stories the journal lists "What next?" and the compass marks the first lead | Pass |
| 5 | In every stage of the game something is open to do (`StoryTest`) | Pass |
| 6 | Iris no longer reloads its shaders with R, the key that casts | Pass: the key is free after joining a world. Players who chose another key keep it |
| 7 | Whoever lost half of the seal can still open the vault | Pass: the door opened with one half in the pack |

![The first thing to do](guidance-start.jpg)
![The guide](guidance-guide.jpg)
![What next?](guidance-next.jpg)

## Not checked

- Whether a new player finds their way: only a person playing can tell.
- The whole tour from start to end in one go; only the chapters `guide`, `vault` and `next` were played.
