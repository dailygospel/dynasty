# Beds and who may sleep in them

Run by: Claude (automated) · Date: 2026-12-24 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1, seed 3

The rules are in [GAME_DESIGN.md](../GAME_DESIGN.md), under "Loot, theft and the law". Checks 3 to 7 are the chapter `lodging` of the wanderer's tour.

| # | Check | Result |
|---|---|---|
| 1 | A night where one should not be costs more than one at the inn, luck included (`anHonestBedIsTheCheaperOne`) | Pass |
| 2 | Every bed of a village, a town and a castle is known to belong to somebody; only those of inns are to let (`everyBedBelongsToSomebody`) | Pass |
| 3 | An unpaid inn bed, unseen: the night goes by, 6 crowns are owed in the morning | Pass |
| 4 | A guard comes, speaks of the bed and not of theft, and takes the fine | Pass |
| 5 | A bed in a town house while somebody looks on: 6 crowns, and no sleep | Pass |
| 6 | Paid at the innkeeper and gone up later: the prompt says so, nobody minds, health is full in the morning | Pass |
| 7 | One payment is good for one sleep | Pass |

Not played through: a stranger's bed unseen (found two times in three), beds on one's own land and in the first village after its bell is silent, a room that runs out, and lying down with an enemy near.

| | |
|---|---|
| ![](beds-unpaid.jpg) Before paying | ![](beds-found.jpg) The morning after |
| ![](beds-innkeeper.jpg) The innkeeper | ![](beds-paid.jpg) After paying |
