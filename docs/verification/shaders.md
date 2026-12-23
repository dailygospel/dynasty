# Shader packs and mods

Run by: Claude (automated) · Date: 2026-12-23 · Hardware: 4-core cloud container without a GPU (OpenGL drawn in software), OpenJDK 25
Versions: Minecraft 26.4.1, Iris 1.12.5, Sodium 0.9.4, Velumbra Shaders 1.0.0, Velumbra Materials 1.0.0, the mods in `tools/pack/lock.json`

| # | Check | Result |
|---|---|---|
| 1 | The game starts with all mods of the pack, from the `.mrpack` in a production client | Pass: reaches the menu, no crash |
| 2 | The world, people of all roles, hands and weapons with Velumbra | Pass |
| 3 | Fire, frost and healing spells with Velumbra | Pass after two fixes: Iris left them out, because it does not know our pipelines; and flames get their colours from our own shader, which a pack replaces, so packs now use coloured copies |
| 4 | Sword trails with Velumbra | Pass after a fix: they were drawn as solid slabs |
| 5 | Velumbra Materials | Loads; needs `MATERIAL_MODE=1` in the pack's settings, which the modpack sets |
| 6 | A torch in the hand at night (LambDynamicLights) with Velumbra | Pass: lights the walls around |
| 7 | Leaves of Falling Leaves and particles of Visuality with Velumbra | Pass; leaves look dark in rain, as Minecraft's own do |

![Velumbra in the game](shaders.jpg)

## Not checked

- **Frame rate of the modpack's own settings.** The target is 60 FPS on an RX 5600 with Velumbra. Mason measured 31 FPS on average with 1% lows of 21 on HIGH. The modpack starts from Velumbra's LOW profile with materials on, which still has to be measured on the card.
- **Vulkan.** The test machine only offers OpenGL to Minecraft, so the modpack asks for OpenGL.
- Sound from Sound Physics Remastered and Presence Footsteps: the test machine has no sound device.

## Left out on purpose

- Xaero's World Map: the game has its own map. Xaero's Minimap: it would show ambushes before they happen.
- 3D Skin Layers: players are drawn as the characters they made, not with skins.
