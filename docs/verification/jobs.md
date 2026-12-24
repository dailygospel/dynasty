# Work from notice boards

Run by: Claude (automated) · Date: 2026-12-24 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software) and without a sound device, OpenJDK 25
Versions: Minecraft 26.4.1

| # | Check | Result |
|---|---|---|
| 1 | Every settlement has at least three notices, all of different kinds, each with a story (`SagaTest`) | Pass |
| 2 | A board does not repeat itself from one round to the next, and work gets harder and better paid with rank (`SagaTest`) | Pass |
| 3 | A wanted outlaw kneels when beaten, and bringing them in finishes the job | Pass |
| 4 | Every wolf is counted, and the pack comes for whoever struck one of them | Pass |
| 5 | A lost ring can be found, and then has to be brought back | Pass |
| 6 | Everything that is to be gathered can be found, and is counted | Pass |
| 7 | A prisoner does not leave while they are guarded, then walks along, and the job is done at home | Pass |
| 8 | Raiders come at night to whoever stands guard; running away does not count, and they come again | Pass |
| 9 | Robbers strike once on the road, far from any settlement | Pass |
| 10 | A letter is paid by the person it is for, and half as much again if it is quick | Pass |
| 11 | The step in the journal and on the screen changes as the work goes on | Pass |

Checks 3 to 11 are `WorkGameTests`. The chapter `jobs` of the wanderer's tour plays checks 3 to 8 and 10 with a real client and takes the pictures; `work` does the same for the board, a delivery and an escort.

![The board, the journal and seven kinds of work](jobs.jpg)

## Not checked

- How hard the fights feel to somebody at the keyboard: in the tests, blows are dealt by the test itself.
- Sound, for want of a sound device.
- Frame rate on a real graphics card, with or without shaders. The camps reuse the tents and fires that armies have.
