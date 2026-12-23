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

![Velumbra in the game](shaders.jpg)

## Frame rate

Measured by Mason on an RX 5600, 2026-12-22. The target is 60 FPS.

| Velumbra | Average | 1% low |
|---|---|---|
| HIGH | 31 | 21 |
| LOW | 45 | 24 |
| LOW with `MATERIAL_MODE=1` and Velumbra Materials, which is what DYNASTY sets | 60 | not noted |

Shaders are optional: Iris switches them off and on in the game.

## Not checked

- **Dips.** The 1% lows with the settings below have not been measured yet.
- **Vulkan.** The test machine only offers OpenGL to Minecraft, so the modpack asks for OpenGL.
- Sound from Sound Physics Remastered and Presence Footsteps: the test machine has no sound device.

## Left out on purpose

- Xaero's World Map: the game has its own map. Xaero's Minimap: it would show ambushes before they happen.
- 3D Skin Layers: players are drawn as the characters they made, not with skins.
