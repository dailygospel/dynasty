# DYNASTY — Asset Guidelines and Pipeline

Status: **Draft v0.1 — awaiting project approval**

Principle: **every asset shipped is original and made for DYNASTY.** No ripped, recoloured or "temporary" vanilla or third-party assets in a milestone build. During development, grey-box placeholders are allowed only if they are obviously placeholder (magenta/grey checker) and tracked in `assets/PLACEHOLDERS.md`; a milestone cannot pass with placeholders in its scope.

---

## 1. Art Direction

- **Style**: one style, not two. DYNASTY is a medieval Minecraft: somebody who has never heard of the mod should take any screenshot for Minecraft at first glance and for something of its own at the second. Agreed on 23 December 2026; §1.1 has the rules, and every new asset follows them.
- **Texel density**: 16 texels per block for everything: blocks, people, clothes, armour, horses, tents, weapons, items, effects. Nothing gets smaller pixels because it matters more. What needs more detail gets a bigger or better drawing.
- **Palette**: each culture has a master palette (8–16 colours + shared neutrals), stored in `art/palettes/<culture>.gpl`. Magic disciplines each have a signature colour ramp used consistently in VFX, UI icons and spell items.
- **Silhouette test**: every NPC class and weapon must be identifiable as a black silhouette at 16 blocks.
- **Readability**: telegraph colours (enemy heavy attack = warm flash; unblockable = red) are reserved and never used decoratively.

### 1.1 What stays Minecraft and what is DYNASTY's

| | Stays Minecraft | DYNASTY's twist |
|---|---|---|
| Pixels | One size, 16 to a block, hard edges, nearest filtering, no mipmapped blur | none |
| Shading | Few flat shades in clear steps (`SHADES` in `tools/art/stuff.py`); no gradients, no noise, no soft glow painted in | Richer hues per people and discipline; the light in the world does the rest |
| People | Heads of 8x8x8 with faces of 8x8 texels: eyes in the fifth row, white beside iris; Minecraft's proportions | Clothes and armour in layers, heraldry, hats and crests that change the outline; limbs that bend, cloth that swings |
| Weapons | A sprite on the diagonal, one pixel thick in the hand. Longer weapons get a larger sprite (`tools/art/pixels.py`) | Shapes from history, gilt and inlay from grade 2 on, lengths that match the reach |
| Items | 16x16 pictures with a dark outline, light from the upper left (`tools/art/item_icons.py`) | What is on them |
| Effects | Whole pixels that turn by quarters; a few steps of transparency | Shape, colour ramp of the discipline, light, timing |
| Text | Everything that is read is in Minecraft's own letters | Titles and small headings in hand-drawn medieval capitals (`tools/art/letters.py`) |
| Interface | One texel is one GUI pixel; emblems at 12, 16 or 32 and never in between (`Skin.emblem`); text is never scaled; words over the world stand on a plate closed on all sides (`hud/plate`), never on a band that fades out | Parchment, oak, iron and gold, and the layout |
| Paintings behind menus | Whole pixels, 512x288 for a screen, each layer in a few flat colours; a pixel is a whole number of the window's own (`tools/art/title.py`, `Backdrop`) | What is painted, the drifting layers, the sparks |
| Buildings and land | Minecraft's blocks, and ours at the same 16 texels | Architecture, palettes, landscape |

Before something is called done, put it beside Minecraft's own (a villager, an iron sword, a chest, the inventory) in one picture. If the eye jumps to it because of its pixels rather than its design, it breaks a rule above.

## 2. Tools

| Asset type | Tool | Exported format |
|---|---|---|
| People & animations | `tools/art/people.py` (townsfolk with a name in `townsfolk.py`, companions in `soldiers.py`), `tools/art/wardrobe.py` (everybody else, piece by piece; the soldiers' pieces are in `soldiers.py`, the player's armour in `gear.py`), `tools/anim/build.py` | skinned meshes (`people/*.json`), `.animation.json`, PNG textures |
| Weapons & shields | `tools/art/pixels.py` (the sprites), `tools/art/weapons.py` (the models) | Minecraft model JSON + PNG |
| Other items | `tools/art/item_icons.py` | 16x16 PNG |
| Blocks | `tools/gen_blocks.py`, `tools/structures/` | Minecraft model JSON + PNG |
| Horses, tents, banners | `tools/art/horses.py`, `tools/art/camp.py` | JSON + PNG |
| Effects | `tools/art/effects.py`, `tools/art/fluid.py` | PNG |
| Structures | In-game with DYNASTY dev tools (structure blocks + blueprint tool) | `.nbt` + JSON metadata |
| Audio | DAW of choice (Reaper / Audacity / LMMS) | OGG Vorbis, 44.1 kHz, mono for positional SFX, stereo for music |
| UI | `tools/gen_ui.py`, `tools/gen_vanilla_ui.py`, `tools/gen_icons.py`, `tools/art/letters.py` | PNG with 9-slice metadata, bitmap fonts |
| Campaign map art | Procedural renderer + hand-painted stamp textures | PNG |

Pictures are drawn by scripts: change the script and run it again, never the picture. Other source files (recordings, motion data) are committed under `art-src/` (Git LFS) so assets can be edited later; exported files go under `src/main/resources/assets/dynasty/`.

## 3. Naming and Layout

```
assets/dynasty/
  geo/entity/<category>/<name>.geo.json
  animations/entity/<category>/<name>.animation.json
  textures/entity/<category>/<name>[_variant].png
  textures/block/<name>.png
  textures/item/<name>.png
  textures/gui/<screen>/<element>.png
  textures/vfx/<effect>/<frame>.png
  sounds/<category>/<name>[_n].ogg
  lang/en_us.json
data/dynasty/
  structure/<culture>/<type>/<tier>/<piece>.nbt
  blueprints/<culture>/<function>_<tier>.json
```

- snake_case everywhere; culture prefix for culture-specific assets (`ostrane_footman`).
- Variants as suffixes `_a`, `_b`; damage states `_damaged`, `_ruined`.

## 4. Models and Animation

- **Humanoid rig standard**: one shared DYNASTY humanoid skeleton (bone names fixed: `root, hips, torso, chest, neck, head, arm_l/r, forearm_l/r, hand_l/r, leg_l/r, shin_l/r, foot_l/r, item_l/r`). All humanoid animations target this rig so they are reusable across NPCs.
- Armour and clothing are layered models on the same rig.
- Required animation set per humanoid: `idle, walk, run, jump, hurt, death, block_idle, block_hit, dodge_[dir], attack_[weapon]_[light|heavy]_[n], cast_[type], mount_idle, sit, work_[job]`.
- **Combat animations define hitbox tracks**: a `hitbox` locator bone per weapon; frame timing (windup/active/recovery) is read from animation markers (`timeline` events) so design and art stay in sync.
- Bone count ≤ 40 per entity; cube count ≤ 250 for standard NPCs, ≤ 600 for bosses.

## 5. Textures

- PNG, no alpha unless needed; power-of-two sheets for entities.
- Emissive parts in a separate `_e` texture, used sparingly (runes, magic, eyes).
- Each texture reviewed at 100% and at gameplay distance.

## 6. Structures and Blueprints

- Built in a dev world using the culture palette; saved with structure blocks; metadata JSON declares function, tier, culture, jigsaw connectors, siege markers, NPC anchor points (work/sleep/patrol).
- Every structure must pass the **walkability check** (NPC pathfinding GameTest) and the **light check** (no unintended mob spawning inside).

## 7. Audio

- Loudness targets: SFX peak ≤ −1 dBFS; music integrated −18 LUFS; ambience −24 LUFS.
- Every frequently triggered SFX has ≥ 3 variations and pitch randomisation.
- Music: per-culture themes, exploration/tension/combat layers, crossfaded by game state.
- Licensing: only original or properly licensed (CC0 / purchased with a redistribution licence) sources; record provenance in `art-src/audio/SOURCES.md`.

## 8. VFX

- Built with Minecraft particle system + DYNASTY custom particle types and entity-based effects (no raw graphics API calls).
- Drawn at the density of blocks (§1.1): sheets are made large and brought down with `coarse()` in `tools/art/effects.py`, without blur.
- Each spell has: cast windup, projectile/shape, impact, and lingering effect; all keyed to the discipline's colour ramp.
- Budget: ≤ 400 live DYNASTY particles per effect-heavy scene by default; "reduced effects" accessibility option halves this.

## 9. UI

- Visual language: parchment panels, iron frames, wax-seal accents, culture-tinted headers.
- 9-slice frames defined in JSON skins; one UI atlas per screen family.
- Fonts: Minecraft's own for everything that is read (`body`, `bold`, `italic`, `small`), hand-drawn capitals for `title` and `caption`, and Cinzel, cut into hard pixels, for the few words in `display` (SIL Open Font License; the licence ships in the jar under `licenses/`). Minecraft's letters are wide: lay out for the narrowest window, 427 by 240 GUI pixels, and break a line rather than shrink it.
- Minimum readable text at GUI scale 2 on 1080p; colour-blind-safe status colours (shape + colour, never colour alone).
- Every screen has a mock-up (PNG) approved before implementation.

## 10. Review and Acceptance

An asset is accepted when:
1. It follows naming/layout and palette rules.
2. Source file is committed.
3. It has been viewed in game (both graphics backends) at gameplay distance and in close-up.
4. Its performance budget is respected.
5. Provenance is recorded (author, tool, licence).

## 11. AI-Assisted Asset Generation

Allowed for concepting/reference only. Shipped assets must be authored or substantively reworked by the team, with provenance recorded, to keep the style coherent and licensing clean.
