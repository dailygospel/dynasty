# The last pass before the release

Run by: Claude (automated) · Date: 2026-12-27 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software) and without a sound device, OpenJDK 25
Versions: Minecraft 26.4.1, DYNASTY 1.0.0-rc.2 and the fixes below.

## Found and mended

| What went wrong | Now | Kept from coming back by |
|---|---|---|
| Lords were at their castle one day in six and away for up to 52 days, so whoever wanted land of theirs could wait for weeks | They come home between visits and stay a while: half of all days at home, ten days away at most in four worlds | `WayfaringTest` |
| Whoever paid or was pardoned while locked up stayed locked up | The door opens | `LawGameTests` |
| Outlaw camps and raids counted as beaten, and people at work got lost, when the player walked so far away that the land was put away | They are still there when one comes back | `WorkGameTests` |
| A save whose list of contents was damaged into something that is no text could not be opened at all | The save before it is opened | `CampaignStoreTest` |
| "Continue" on the title screen led to a campaign that had just been deleted | It leads to the newest there is | `-Ddynasty.tour=saves` |
| The list of campaigns could show an empty page after the last one on it was deleted | It turns back | `-Ddynasty.tour=saves` |
| The end of the guide's page on theft was cut off | It fits | The wanderer's tour measures every page |
| A trail, camp, story place or cellar that was laid while its land came into view could stay black for the player: its light was worked out too late, and Minecraft does not send it again | The light is sent after it (`Daylight`) | The wanderer's tour measures the light on six trails (`trails`) |
| Marrying was nowhere explained: few houses have somebody free, no lord said which, and the guide spoke of envoys who offer marriages, which none does | Any lord tells a house without a spouse who is looking for a match, whom to ask and where; the guide says so | `ThroneGameTests`, the wanderer's tour (`throne`) |
| Servants and townspeople were all called "Villager", also in towns and castles | "Commoner" | |

## Checked

| Check | Result |
|---|---|
| A whole burglary of a castle, on foot and by the keys: in by the drain, a theft that is seen, arrest, the castle's own cell, out of it, the weapons back from the box, out by the drain (`-Ddynasty.tour=wanderer -Ddynasty.chapters=burglary`) | Pass |
| A world made by 1.0.0-rc.1 and played for 49 days in service, opened with this version, saved and opened again (`-Ddynasty.tour=older`) | Pass. Same person, belongings, quests and company; the home castle got its undercroft |
| Every screen in three sizes with long names (`-Ddynasty.tour=screens`) | Pass |
| Interiors and ruins in two more worlds, castles, towns and villages at eye level in a third, every picture looked at | Pass |
| Killing a server while it saves | 20 kills, the campaign opened every time |
| Four of eight campaigns deleted from the list by its buttons, the newest first, then "Continue" (`-Ddynasty.tour=saves`) | Pass. The list never shows an empty page, and the newest one left is opened |
| The whole game in one campaign, seed 3: from the menu through work, a lord's service, the oath, a war, a castle of one's own and the throne to the broken crown, its three endings and all side stories | Pass. Played on from its save where the tour itself had gone wrong (it had sent the company away, or left it holding a street) |
| A second world the same way, seed 11, to the end of the broken crown | Pass, with the same kind of stops: its town is so wide that the innkeeper lives out of sight of Corvane |
| The burglary in that second world | Pass |

## Not checked

- The frame rate on a real graphics card, with and without Velumbra.
- Music, sounds and the narrator by ear.
- Three people playing for ten hours, see [M11.md](M11.md).
- Campaigns begun with layouts 3 and 4 (before 0.0.15): some of their castles have no room for an undercroft and keep the cell in the tower.
