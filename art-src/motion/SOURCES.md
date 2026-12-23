# Motion sources

Skeletons and clips that `tools/anim/motion.py` reads. The files are cut down to the bones and the clips that are used; nothing of the
models or textures they came with is kept. `tools/anim/takes.py` retargets, times and changes them for DYNASTY's figures and weapons.

| File | From | Author | Licence |
|---|---|---|---|
| `kaykit_*.glb` | KayKit Character Animations 1.1 | Kay Lousberg, kaylousberg.com | CC0 1.0 |
| `quaternius.glb` | Universal Animation Library | Quaternius, quaternius.com | CC0 1.0 |
| `quaternius_horse.glb` | [Ultimate Animated Animals](https://quaternius.com/packs/ultimateanimatedanimals.html) | Quaternius, quaternius.com | CC0 1.0 |

Fetched on 2026-12-22 from the npm package `@v12-engine/assets`, which redistributes both under CC0. The horse was fetched
on 2026-12-23 from the public repository `JustinasLa/ascii-realm`; `tools/anim/horse.py` reads its skeleton and clips, and nothing of its mesh is kept in the game.
