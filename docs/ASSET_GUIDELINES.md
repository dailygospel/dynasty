# DYNASTY — Asset Guidelines and Pipeline

Status: **Draft v0.1 — awaiting project approval**

Principle: **every asset shipped is original and made for DYNASTY.** No ripped, recoloured or "temporary" vanilla or third-party assets in a milestone build. During development, grey-box placeholders are allowed only if they are obviously placeholder (magenta/grey checker) and tracked in `assets/PLACEHOLDERS.md`; a milestone cannot pass with placeholders in its scope.

---

## 1. Art Direction

- **Style**: "Grounded storybook medieval." Minecraft-compatible voxel/pixel language, but with more detail, warmer palettes and stronger silhouettes than vanilla.
- **Texel density**: 16 px per block for blocks (vanilla-compatible); entities and items at 16 px/unit equivalent with selective 32 px for hero items (weapons, banners, UI portraits). Never mix densities on one model.
- **Palette**: each culture has a master palette (8–16 colours + shared neutrals), stored in `art/palettes/<culture>.gpl`. Magic disciplines each have a signature colour ramp used consistently in VFX, UI icons and spell items.
- **Silhouette test**: every NPC class and weapon must be identifiable as a black silhouette at 16 blocks.
- **Readability**: telegraph colours (enemy heavy attack = warm flash; unblockable = red) are reserved and never used decoratively.

## 2. Tools

| Asset type | Tool | Exported format |
|---|---|---|
| People & animations | `tools/art/people.py` (townsfolk with a name in `townsfolk.py`, companions in `soldiers.py`), `tools/art/wardrobe.py` (everybody else, piece by piece; the soldiers' pieces are in `soldiers.py`, the player's armour in `gear.py`), `tools/anim/build.py` | skinned meshes (`people/*.json`), `.animation.json`, PNG textures |
| Block & item models | Blockbench (Java Block/Item mode) | Minecraft model JSON + PNG |
| Textures | Aseprite (or Krita / LibreSprite) | PNG (indexed where possible) |
| Structures | In-game with DYNASTY dev tools (structure blocks + blueprint tool) | `.nbt` + JSON metadata |
| Audio | DAW of choice (Reaper / Audacity / LMMS) | OGG Vorbis, 44.1 kHz, mono for positional SFX, stereo for music |
| UI | Aseprite + DYNASTY 9-slice spec | PNG atlases + JSON layout/skin |
| Campaign map art | Procedural renderer + hand-painted stamp textures | PNG |

Source files (`.bbmodel`, `.aseprite`, DAW projects) are committed under `art-src/` (Git LFS) so assets can be edited later; exported files go under `src/main/resources/assets/dynasty/`.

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
- Each spell has: cast windup, projectile/shape, impact, and lingering effect; all keyed to the discipline's colour ramp.
- Budget: ≤ 400 live DYNASTY particles per effect-heavy scene by default; "reduced effects" accessibility option halves this.

## 9. UI

- Visual language: parchment panels, iron frames, wax-seal accents, culture-tinted headers.
- 9-slice frames defined in JSON skins; one UI atlas per screen family.
- Fonts: one display font (titles) and one body font, both original or OFL-licensed, converted to Minecraft bitmap or TTF providers. Chosen in M4: Cinzel for titles and Alegreya for text, both under the SIL Open Font License; the licences ship in the jar under `licenses/`.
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
