# Placeholder Asset Register

Assets in this list are original but not final quality. A milestone cannot pass with a placeholder in its scope (ASSET_GUIDELINES.md §0).

| Asset | Path | Why placeholder | Replace by |
|---|---|---|---|
| Settlements of the five other cultures | `Blueprints.load("ostrane")` in `CampaignManager` | M2 covers Ostrane only, so every culture builds with its kit for now | Each culture's own kit |
| Sounds of the oath and of the four answers to an argument | `oath`, `ui_won`, `ui_unmoved`, `ui_warm`, `ui_cold` in `tools/art/soundscape.py` | Synthesised, and the synthesised sounds did not please | Recordings from the source chosen for all other sounds (M4 quality pass) |
| Soldiers of six cultures, Brannoc, Esmeray, Evander, Cael | `tools/art/soldiers.py`, `tools/art/people.py` | Built on the person model of M4, which is being reworked together with its animations | The same definitions on the new model |
