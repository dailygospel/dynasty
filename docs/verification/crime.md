# Loot, theft and the law

Run by: Claude (automated) · Date: 2026-12-23 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1

| # | Check | Result |
|---|---|---|
| 1 | In a village, a town and a castle every barrel and chest holds something, and an emptied one stays empty for now (`CrimeGameTests`) | Pass |
| 2 | From every settlement there is a cell to go to. Its door shut, nobody walks out; open, the ladder and the box can be reached (`CrimeGameTests`) | Pass |
| 3 | Fines, sentences, forgetting and the saved record (`CrimeTest`) | Pass |
| 4 | Taking something unseen has no consequences | Pass |
| 5 | Taking something in front of a villager brings a fine, and a guard comes into the house to talk | Pass, after a fix: guards used to stop outside the wall, because they gave up looking for a way before they had found the door |
| 6 | "I'll come quietly" leads to a cell without weapons, which outlasts saving and loading | Pass |
| 7 | Sitting it out clears the fine, passes the days and returns the weapons | Pass |
| 8 | Paying settles the fine on the spot | Pass |
| 9 | Resisting makes the guards fight; whoever is beaten wakes up in the cell | Pass |
| 10 | After a breakout the door is open and the box gives the weapons back | Pass |
| 11 | Outlaws who see a hand in their barrel attack | Pass |
| 12 | A thief who sprints through a village is stopped by a guard, after 16 s (`LawGameTests`, 2026-12-24) | Pass |
| 13 | On a pillar seven blocks high: a warning, drawn swords after 11 s, an arrow that hits 3 s later, and archers who leave once it is settled (`LawGameTests`) | Pass |
| 14 | A dead guard is replaced after 10 hours and a farmer after 30, by somebody else, and neither before (`LawGameTests`) | Pass |

Checks 4 to 11 were run again on 2026-12-24 with the faster guards. Two faults came up and are fixed: an open barrel made a crouching thief stand up in the eyes of others, and a second guard could begin the talk again right after the first was answered.

Checks 4 to 11: `-Ddynasty.tour=wanderer -Ddynasty.chapters=theft,plunder`.

![A barrel that belongs to somebody](crime-prompt.jpg)
![The guard has a word](crime-arrest.jpg)
![The cell](crime-cell.jpg)
![Outlaws](crime-outlaws.jpg)

## Not checked

- Breaking out by the answers themselves: the tour performs the deed, not the test of finesse or might.
- Talking a guard round, in the game.
- Archers in a town with its houses standing: the test has the ground of a town, but no walls.
- Whether the stronger guards feel right in a fight: only a person playing can tell.
- Fines and prices over a long game: only a person playing can tell whether they feel right.
- More than one player at a time, and shader packs.
