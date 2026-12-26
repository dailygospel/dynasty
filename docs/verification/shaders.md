# Shader packs and mods

Run by: Claude (automated) · Date: 2026-12-23 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1, Iris 1.12.5, Sodium 0.9.4, Velumbra Shaders 1.0.0, Velumbra Materials 1.0.0, the mods in `tools/pack/lock.json`

| # | Check | Result |
|---|---|---|
| 1 | The game starts with all mods of the pack, from the `.mrpack` in a production client | Pass: reaches the menu, no crash |
| 2 | The world, people of all roles, hands and weapons with Velumbra | Pass |
| 3 | Fire, frost and healing spells with Velumbra | Pass after two fixes: Iris left them out, because it does not know our pipelines; and flames get their colours from our own shader, which a pack replaces, so packs now use coloured copies |
| 4 | Sword trails with Velumbra | Pass after a fix: they were drawn as solid slabs |
| 5 | Velumbra Materials | Loads; needs `MATERIAL_MODE=1` in the pack's settings, which DYNASTY sets |
| 6 | A torch in the hand at night (LambDynamicLights) with Velumbra | Pass: lights the walls around |
| 7 | Leaves of Falling Leaves and particles of Visuality with Velumbra | Pass; leaves look dark in rain, as Minecraft's own do |
| 8 | First start with Velumbra and no settings, and a start after Velumbra had only been switched on | Pass: shaders on, profile LOW with materials (`ShaderSetupTest` and the `.mrpack` in a production client) |
| 9 | Nights in a town square, a village, open country and a town from above, at full and new moon, dusk, dawn and midday | Pass after two fixes: with Velumbra's own settings everything outside lamplight was black, even at full moon, so DYNASTY now sets lighter nights (`velumbra_night.properties`); and side streets, villages and castles had hardly any lamps. Midday looks the same as before |
| 10 | An install that was set up before the lighter nights | Pass: gets them once, keeps settings that were changed (`ShaderSetupTest`) |
| 10b | 2026-12-26, after a play test found nights far too bright: a street and open country at full and new moon at 100, 25, 9 and 4 times Velumbra's own brightness (`-Ddynasty.tour=nights`) | Changed from 100 to 25. At 100 a full moon looks like a rainy day. At 25 streets and full-moon country can be read, and open country under a new moon is very dark; at 9 the ground outside lamplight is black. Packs that still have the old values get the new ones once (`ShaderSetupTest`). Whether it feels right on a real screen is for a person to say |
| 11 | The spells of M9 and the light over a mage tower, by day and by night | Pass after a fix: faint light became solid discs, so packs now get dimmed copies of the pictures (`Glow.dimmed`) |

![Velumbra in the game](shaders.jpg)

The night settings are above the highest values that Velumbra offers in its menu (3.0). Iris uses them as they are, and its
menu keeps them until somebody moves that slider. They only multiply light that is drawn anyway, so they should cost no
frames; nobody has measured that yet.

![Nights before and after](nights.jpg)

![A street at full moon and open country at full and new moon, at 100 on the left and 25 on the right](nights-darker.jpg)

## Frame rate

Measured by Mason on an RX 5600, 2026-12-22. The target is 60 FPS.

| Velumbra | Average | 1% low |
|---|---|---|
| HIGH | 31 | 21 |
| LOW | 45 | 24 |
| LOW with `MATERIAL_MODE=1` and Velumbra Materials, which is what DYNASTY sets | 60 | not noted |

Shaders are optional: Iris switches them off and on in the game.

## Not checked

- **Dips.** The 1% lows with those settings have not been measured yet.
- **Vulkan.** The test machine only offers OpenGL to Minecraft, so the modpack asks for OpenGL.
- Sound from Sound Physics Remastered and Presence Footsteps: the test machine has no sound device.

## Left out on purpose

- Xaero's World Map: the game has its own map. Xaero's Minimap: it would show ambushes before they happen.
- 3D Skin Layers: players are drawn as the characters they made, not with skins.
