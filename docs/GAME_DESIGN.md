# DYNASTY — Game Design Document

Status: **Draft v0.1 — awaiting project approval**
Last updated: 2026-12-20

---

## 0. Pillars

Every system in DYNASTY must serve at least one of these pillars. A feature that serves none is cut.

1. **From nobody to sovereign.** The player starts with a sword, a bedroll and nothing else. Power is earned through renown, wealth, loyalty and land. The climb is the game.
2. **A living, indifferent world.** Kingdoms wage wars, form alliances, rise and fall whether or not the player is watching. The player is one actor among many until they make themselves matter.
3. **Your hands, your realm.** The player can physically build anything with Minecraft blocks, and can also command NPC builders to raise settlements from blueprints. Both are first-class.
4. **Weighty, readable combat.** Fewer, more meaningful swings. Stamina, timing, directional intent and spells that feel powerful. Combat scales from a 1v1 duel to a 100-unit field battle.
5. **Magic as a civilisation force.** Magic is common. It shapes economies, armies, architecture and politics, not just the player's hotbar.
6. **One cohesive game.** Systems feed each other. A quest changes a lord's opinion, which changes a war, which changes trade prices, which changes what the player can afford to build.

### Quality bar: AAA

DYNASTY targets AAA presentation and polish within what Minecraft's engine allows. Every milestone that ships player-facing content is judged against this bar, not "good for a mod":
- **Feel first.** Combat, movement and UI response get iteration time and playtests until they feel deliberate, weighty and responsive.
- **Hand-authored hero content.** Models, animations, VFX, audio and UI are bespoke and art-directed. Script-generated or placeholder assets never reach a milestone build (assets/PLACEHOLDERS.md is the gate).
- **Cohesion.** One art direction, one UI language and one audio identity across every system.
- **Stability and performance** are part of quality: no crashes, hitches or broken saves (ROADMAP performance gates).
- **Depth over breadth.** A smaller set of systems polished to this bar beats more systems that are rough.

### Non-goals (explicitly out of scope for v1)

- Multiplayer. The architecture will not prevent it, but no v1 feature is designed or tested for it.
- Compatibility with arbitrary third-party content mods.
- Vanilla progression (Ender Dragon, Nether as vanilla). The Nether and End may be re-themed or disabled.
- Voice acting.

---

## 1. Core Loop

```
          ┌──────────────── Explore ────────────────┐
          │  (wilderness, ruins, dungeons, towns)   │
          ▼                                         │
   Fight & Loot ──► Gain XP, gold, gear, renown ────┤
          │                                         │
          ▼                                         │
   Recruit party ──► Take contracts / quests ───────┤
          │                                         │
          ▼                                         │
   Join a faction / become a vassal ──► Receive fief│
          │                                         │
          ▼                                         │
   Build & govern settlements ──► Raise armies ─────┤
          │                                         │
          ▼                                         │
   Wage war / diplomacy ──► Expand / found kingdom ─┘
```

Session-level loop (20–60 min): pick a goal on the campaign map, travel, resolve one or two encounters, return to a settlement to spend, upgrade and plan.

Campaign-level loop (30–100+ hours): Wanderer → Mercenary → Vassal → Lord → Independent Ruler → Emperor.

### Campaign Tiers

| Tier | Title | Unlock | Gameplay focus |
|---|---|---|---|
| 0 | Wanderer | Start | Survival, exploration, small contracts |
| 1 | Sellsword | Renown 50 | Party of up to 8, mercenary contracts |
| 2 | Vassal | Swear fealty or Renown 200 | First fief (village), lord opinion, war summons |
| 3 | Lord | Hold a castle or town | Garrisons, taxation, construction projects, council |
| 4 | Sovereign | Declare independence or inherit/usurp a throne | Diplomacy, laws, vassals of your own |
| 5 | Emperor | Control 3+ cultural regions | Imperial edicts, late-game crises |

---

## 2. World Generation

### 2.1 Approach

Each campaign is a **procedurally generated continent** built in two layers:

1. **Strategic layer (generated first, abstract).** A graph of regions, settlements, roads, rivers, kingdoms and their history, generated from the campaign seed before any chunk exists. This is pure data and is owned by the Strategic Simulation (see TECHNICAL_ARCHITECTURE.md).
2. **Physical layer (generated lazily, per chunk).** Minecraft chunk generation reads the strategic layer to decide biome, terrain shaping, road placement and which structures to place. Physical terrain always agrees with the strategic map.

### 2.2 Continent Generation Pipeline

1. **Landmass.** Bounded continent (default 12,288 × 12,288 blocks, configurable 4k–16k) with coastline falloff, so the world is finite and every region is reachable. Beyond the coast: deep ocean that is uncrossable in v1.
2. **Climate & elevation.** Large-scale elevation/temperature/moisture fields drive custom biome assignment (temperate forest, highland, steppe, marsh, tundra, arid frontier, enchanted woods, blighted lands).
3. **Regions.** Voronoi-style partition into 40–80 regions (≈ 1 km² each), each with terrain type, resource profile and a magical ley intensity.
4. **Settlement seeding.** Towns at river/coast/road junctions; castles at chokepoints and high ground; villages near arable/mineable resources. Target density: ~1 town, ~1–2 castles, ~4–6 villages per kingdom.
5. **Road network.** Minimum spanning tree plus redundancy edges between settlements, pathfound over elevation cost. Roads are placed physically as paths/cobbled roads and bridges.
6. **Kingdoms.** 5–7 starting kingdoms grown from capital seeds over the region graph. Each gets a culture (see §3), ruling dynasty, and starting lords.
7. **History simulation.** 50–200 abstract years of fast-forward simulation (wars, marriages, ruined castles, extinct dynasties). Produces ruins, border tensions, grudges and lore entries. This is where "the world existed before you" comes from.
8. **Points of interest.** Dungeons, ruins, ley wells, monster lairs, bandit hideouts, hermit shrines are placed with distance/biome rules.

### 2.3 Physical Generation

- Custom chunk generator built on vanilla density functions/noise settings (data-driven where possible), with custom density functions for region-aware shaping (flattened town plateaus, castle hills, river valleys).
- Settlements are placed as **jigsaw-style modular structures** from DYNASTY's own template pools, parameterised by culture, prosperity and damage state.
- Settlement physical state is **derived from strategic state**: a town at prosperity 3 with a "sacked" flag gets a different template variant than one at prosperity 5.
- Rule: never hand-edit generated structures in code. All structure templates are data (NBT/structure files + JSON pools) produced through the asset pipeline.

### 2.4 Determinism

Same seed + same settings ⇒ identical strategic map and identical untouched terrain. This is a tested acceptance criterion (see TESTING.md).

---

## 3. Kingdoms and Factions

### 3.1 Cultures (starting set, names provisional)

| Culture | Theme | Military identity | Magic affinity |
|---|---|---|---|
| **Vaelmark** | Northern highland clans | Heavy infantry, axes, shield walls | Rune-craft (Warding) |
| **Ostrane** | Feudal river kingdom | Knights, crossbows | Lightbinding (Restoration/Light) |
| **Sarith Concord** | Arid merchant republic | Horse archers, light skirmishers | Alchemy |
| **Druhmar** | Forest tribes | Archers, ambush, beasts | Verdancy (nature) |
| **Celestine Imperium** (remnant) | Fallen magocracy | Battle-mages, disciplined spear lines | Arcana (pure magic) |
| **Grael Marches** | Frontier marcher lords | Balanced, mounted sergeants | Pyromancy |

Cultures define: troop trees, architecture palette and building templates, naming, preferred laws, AI personality weights, clothing/armour visual sets, and music motifs.

### 3.2 Faction Types

- **Kingdoms** — own land, lords, armies.
- **Clans** — noble families within a kingdom; the unit lords belong to. The player founds their own clan.
- **Minor factions** — mercenary companies, mage orders, bandit confederations, religious orders. They hold little or no land but can be hired, allied, or fought.
- **Monster factions** — not diplomatic; they create pressure (raids, blights, lair expansion).

### 3.3 Lords

Every lord is a persistent strategic entity with: name, clan, culture, traits (Honourable, Cruel, Ambitious, Cautious, Generous…), skills, party, holdings, relations map, and personal goals. Lords can be captured, ransomed, executed, married into, recruited or turned.

---

## 4. Territory Management

### 4.1 Holdings

| Holding | Role | Player interaction |
|---|---|---|
| Village | Food, raw materials, recruits | Projects, tax rate, protection |
| Castle | Military anchor, garrison, recruits elite troops | Garrison, fortifications, upkeep |
| Town | Trade, tax, crafting, high-tier projects | Market, laws, buildings, governor |

### 4.2 Settlement Attributes

- **Prosperity** (0–100) — drives tax, recruit quality, physical template tier.
- **Loyalty** (0–100) — below 30: unrest; below 10: revolt.
- **Security** (0–100) — bandit pressure, raid resistance.
- **Food** — stock and per-day delta.
- **Militia** — automatic defenders.
- **Ley Intensity** — affects magic buildings and mage recruitment.

### 4.3 Governance

- Assign a **governor** (companion or loyal lord) whose skills modify outcomes.
- Set **policies** per holding (tax level, conscription, festivals, martial law).
- Realm-wide **laws** once Sovereign (serfdom vs. free cities, magic licensing, levy rights). Laws shift clan and class opinion.

### 4.4 Events

Holding-level events (plague, good harvest, ley surge, monster sighting, petition from a guild) present short choices with visible consequences. Events are data-driven (JSON) with conditions and weighted outcomes.

---

## 5. Character Progression

### 5.1 Attributes (6)

Might, Finesse, Endurance, Intellect, Will, Presence. Each 1–10. Raised by one point every 2 character levels.

### 5.2 Skills (learn-by-doing, 0–300)

| Group | Skills |
|---|---|
| Combat | One-Handed, Two-Handed, Polearm, Archery, Shield, Riding |
| Magic | Evocation, Warding, Restoration, Alteration, Conjuration, Enchanting |
| Survival | Scouting, Smithing, Alchemy, Medicine |
| Leadership | Command, Tactics, Stewardship, Charm, Trade, Engineering |

Skills rise by use (Skyrim model). Each skill's XP rate is scaled by its governing attribute. Character level = f(total skill XP + what beaten enemies, jobs and stories teach). A beaten enemy counts a tenth of their health, half of that if a companion strikes the last blow; a job is 35 % of a level, a step of a story 15 % and its end 60 %, and from level 20 on these stop growing with the level.

### 5.3 Perks

Each skill has twelve perks in six pairs, one every 25 points up to 300. The first point spent on a pair is a choice between two, the next brings the one that was passed over. Perks are meaningful and few (~12 per skill) rather than +2% clutter. Example — Command 100: *"Rally Banner: once per battle, restore 30 stamina to all allied units within 24 blocks."*

### 5.4 Renown and Honour

- **Renown** — fame. Gates tiers, party size, lord willingness to meet you.
- **Honour** — reputation for keeping word. Affects lord opinion, defections, vassal loyalty.

### 5.5 Gear: from the Wanderer to the Emperor

What a character carries tells how far they have come. Gear grows in two ways: a better **kind** (padded, leather, mail, plate) and a better **grade** of the same piece (plain, Fine, Superb, Masterwork, and at the very end Crown-forged). A favourite sword is never thrown away. It is taken back to the smith.

**The path**

| Tier | What they wear and carry | The smith | Side quests and contracts | Dungeons and bosses | Main story (M10) |
|---|---|---|---|---|---|
| 0 Wanderer | A plain weapon, padded or leather armour | Sells plain weapons, padded, leather and steel billets; makes pieces **Fine** | Contracts pay for the first armour; outlaws sometimes drop theirs | The Rook wears Fine leather, and leaves it | *Mud to the Knees*: Hob's gambeson and cap, and the steel for the first Fine piece. *A Name Worth Knowing*: coin for leather, and a helmet |
| 1 Sellsword | Mail, Fine weapons | Sells mail; makes pieces **Superb** out of imperial steel | Every companion's quest ends in a **storied** piece with a name and a history | The Vault of the Drowned Bell, at the end of *The Bell Below*: the Imperial Sword, the Bell Maul, the Crosier, and imperial steel | Act I: the second shard. The first vaults hold imperial steel |
| 2 Vassal | Plate, Superb weapons | Sells plate; makes pieces **Masterwork** | Lords' errands and faction questlines (M5, M10) add storied pieces of each culture | Clearing an outlaw band sometimes turns up imperial steel, so it never runs out | Act II: each vault of a shard is a tier harder and holds more of it |
| 3 Lord | A full set of Masterwork | A smithy of one's own does the work for less (M7) | Holding events (M7) | Barrows and mines with loot by tier (M10) | Act II |
| 4 Sovereign | Masterwork with an enchantment | An enchanter's tower (M9) | The mage orders (M9) | Rituals and ley sites (M9) | Act III: the crown is whole, or is destroyed |
| 5 Emperor | One **Crown-forged** piece | Nobody else can make it | None | The Sundering (M10) | The reunited shards make one Masterwork piece Crown-forged |

**Rules that later milestones keep to**

- **Grades 1 to 3 never depend on the main story**, because the story is optional. A ruler who ignores it reaches Masterwork all the same.
- **Crown-forged belongs to the main story alone.** It is one piece, chosen by the player, and it is won by what they do with the shards.
- **Storied pieces come from people**, never from a random chest. Each belongs to a quest and starts at a grade that suits its tier. The smith can improve it like any other piece and it keeps its name.
- **Imperial steel comes from the old Imperium's ruins and from bosses.** New dungeons place it in their strongbox and on their boss: 2 to 4 pieces each at tier 1, more later.
- **Heavier is not simply better.** Mail and plate make every blow and dash cost more stamina. Leather stays a real choice for archers and mages.
- **Nothing makes anyone invulnerable.** Armour never stops more than 80% of any kind of damage, and steel does nothing against spells. That is what Warding (M9) is for.

### 5.6 Death and Defeat

- Player defeat in battle = captured (ransom/escape sequence), wounded (time skip, lost loot), or killed if "Ironblood" mode is enabled.
- Optional **Dynasty mode**: on death the player continues as an heir from their clan. The name of the game is a promise; this mode is a v1 stretch goal and the data model supports it from day one.

---

## 6. Combat

### 6.1 Design Goals

- Readable telegraphs on every attack (animation windup + optional subtle VFX).
- Stamina as the central resource for melee. Mana for spells. Both visible on the HUD.
- Works at 1v1 and at 100+ combatants without the player losing track.

### 6.2 Melee Model

- **Attacks**: light (fast, low stamina), heavy (charged, breaks guard), special (weapon-type specific).
- **Directional intent (simplified)**: horizontal sweep vs. overhead vs. thrust chosen by movement direction while attacking (no mouse-direction system; Minecraft input does not support it well).
- **Blocking**: hold to block, drains stamina per hit; **perfect block** within a timing window staggers attacker.
- **Dodge**: short dash with brief i-frames. Costs 28 of 100 stamina and keeps the breath away for longer than a blow does, so that four in a row leave a fighter spent.
- **Running** costs 6 stamina a second, more in heavy armour. A rested fighter in plain clothes runs for about 17 seconds. Whoever has spent all of it can neither run, strike nor dash until half of it is back.
- **Poise**: hits accumulate poise damage; at zero, target staggers.
- **Hit detection**: weapon-swept hitboxes (oriented boxes traced across animation keyframes), server-authoritative. Replaces vanilla's instant raycast attack.
- **Damage model**: damage types (slash, pierce, blunt, fire, frost, arcane…) vs. armour resistances.

**Healing and meals** (as built after M6). There is no hunger and nobody starves; food is preparation.

- Out of danger for eight seconds, wounds close slowly by themselves.
- In a fight, a Herb Tonic (45 health) or Mend heals. A bed or a shrine heals fully.
- A meal eaten before a fight is felt for 5 to 20 minutes: wounds close faster out of danger, and better meals add health, stamina or both. One meal counts at a time. A better one replaces it; the same or a lesser one is refused while it would be wasted, and the food is kept.
- Meals never add harm or protection. Those belong to skills, weapons and armour. The best meal is worth 25 health, about six levels.

| Meal | Price at an inn, each | Lasts | Healing out of danger | Health | Stamina |
|---|---|---|---|---|---|
| Any other food | – | 5 min | ×1.25 | | |
| Bread | 15 p | 10 min | ×1.5 | | |
| Roast Beef | 55 p | 10 min | ×2 | +8 | |
| Inn Stew | 90 p | 12 min | ×2 | | +15 |
| Game Pie | 180 p | 15 min | ×2 | +15 | +10 |
| Feast Platter | 420 p | 20 min | ×3 | +25 | +20 |

**Loot, theft and the law** (as built after M6)

- Every barrel and chest in a settlement or an outlaw camp holds something that fits the building: bread and pennies in a home, steel at the smithy, silver in a chapel or keep. An emptied one fills again after seven days.
- What stands in a settlement belongs to somebody. The prompt says "Steal", and turns red while anybody is looking. Crouching, darkness and standing behind people all help. Unseen, nothing happens, except that companions who mind say so.
- Whoever is seen owes that place a fine: 100 p and twice what the goods are worth. Three guards come, six for 500 p and more, from anywhere in the place. They can be paid, talked round (honesty or reason), followed to a cell, or fought. Resisting adds 500 p, a dead guard 2000 p, a breakout 400 p. A place forgets after 14 days without new trouble.
- On foot nobody outruns them for long: they run a little faster than a player does. Out of sight, they go to where the thief was last seen and look around there. They give up two minutes after anybody last saw the thief; whoever sees them in the meantime sets the guards on them again. A guard who meets them later knows them at 20 blocks. Crouching helps as much against guards as against anybody.
- Whoever is where no sword gets to, on a pillar or a roof, is told to come down. After 12 seconds that counts as resisting, and once swords are out a horn calls two to four archers of the place's own people. They come from around a corner, and new ones follow after 45 seconds if they fall. Whoever walls themselves in cannot be hit, but the search and the fight do not end while they sit there.
- A player's sword, arrows and spells pass by townspeople and by guards they are not fighting.
- A dead guard is replaced after ten hours, anybody else after thirty, by somebody with another name and face, who arrives while no player is looking. A reeve, an innkeeper, a smith and a magister cannot be killed.
- A castle's undercroft can be robbed. Its stores and strongroom hold more than any house, but servants work there, guards sleep and walk there, and what they see is a theft like any other. The stair in the court is the way everybody knows, the drain outside the walls the one nobody mentions.
- The cell is under the ground: in the gaol of the village or town, or in the undercroft of the castle. (Where nothing could be dug, it is in the foot of a tower.) Stolen goods go back, weapons go into a box by the ladder. The way out: sit out one to three nights, pay, pick the lock (finesse 5) or lift the door (might 6). Whoever is beaten by the guards wakes up there.
- Outlaws have no judge. Seen at their barrels, one has the whole camp to fight. Their stores are nobody's property, so no fine follows.
- Beds belong to somebody too. An innkeeper lets one for three crowns: at once, or any bed upstairs within a day. Sleeping in an unpaid inn bed or a stranger's costs 600 p. Whoever is seen lying down gets no sleep; whoever is not sleeps, and is found by morning always at an inn, and two times in three elsewhere. Free are beds in a place of one's own, and in the first village once its bell is silent. Beds players put down themselves work as in Minecraft.
- Silver is worth 60 % to a merchant, no questions asked. Coins go straight into the purse. In a place of one's own, everything is free to take.

**Controls** (as built in M3)

| Input | Does |
|---|---|
| Attack, tap | Light attack. Moving sideways sweeps, forward comes down from above, backward thrusts; taps in a row chain |
| Attack, hold | Heavy attack: breaks guards and staggers. Holding longer makes it stronger |
| Use, hold | Raise shield or weapon. Raised just before the blow, it throws the attacker off balance |
| Left Alt | Dash where you are moving, or back |
| Attack, hold and let go, with a bow | Draw and loose. An arrow flies straightest just after the full draw, and loses force on a long way. Whoever sees it coming raises a shield or steps aside |

### 6.3 Ranged

Bows with draw-time accuracy, crossbows with reload, thrown weapons. Projectile physics use vanilla projectile entities with custom drag/gravity.

### 6.4 Mounted Combat

Custom horse entity with momentum-based charge damage (speed × weapon type), couched lance, and mounted archery. Mounted combat is a mid-roadmap milestone, not part of the first playable.

Everybody sets out with a sumpter, a packhorse: faster than running and never out of breath, but slower than every horse that is for sale. Better ones are bought from innkeepers in towns: the rouncey is a third faster, the courser half as fast again. **H** whistles for one's own. It walks, trots, canters and gallops, and needs room to turn at speed. A lance is lowered by itself at a gallop and strikes whatever its tip meets, harder the faster the horse is.

### 6.5 Battles

- **Small encounters** (≤ 20 units): fully simulated as physical entities in the world.
- **Field battles** (up to ~150 units on-field): physical; armies larger than the on-field cap are fed as **reinforcement waves**.
- **Commands**: follow, hold, charge, form line, shield wall, loose formation, fire at will. Issued via radial menu keyed to troop groups.
- **Controls**: hold **G** for the orders wheel, point with the mouse and let go. The mouse wheel or a number chooses which group is meant. A tap on **G** repeats the last order.
- **Taking part**: a host on the road or in its camp can be walked up to. Its marshal says what the war is about, takes the player along, and hands them a wing or the whole host if they are known well enough. Before the horn sounds the player may ask how the host is feeling, and say something to it: once, and well or badly. Whoever fights for a crown is paid in silver, renown and influence, and for the enemy's crown in anger.
- **Auto-resolve**: battles the player is not present for are resolved by the strategic simulation (see SYSTEMS.md §Battle Resolver).

---

## 7. Magic

### 7.1 Principles

- Magic is common, so it must be **systemic** not decorative. Mages exist in every army; towns have enchanters; ley lines matter for territory value.
- The player can become a pure mage, a hybrid spellblade, or a commander who barely casts.

### 7.2 Disciplines

| Discipline | Fantasy | Example spells |
|---|---|---|
| **Evocation** | Raw elemental force | Firebolt, Chain Lightning, Frost Lance |
| **Warding** | Shields, runes, barriers | Ward, Runic Trap, Spell Reflect, Fortify Walls |
| **Restoration** | Healing, light, purification | Mend, Radiant Burst, Cleanse Blight |
| **Alteration** | Body/matter manipulation | Stoneflesh, Leap, Earthshape (moves blocks) |
| **Conjuration** | Summons and bound weapons | Bound Blade, Summon Wolf Spirit, Raise Thrall |
| **Enchanting** | Imbuing items and places | Thirteen enchantments for Masterwork weapons, shields, armour and helmets, laid at a magister's table; enchanted buildings |

### 7.3 Spell Mechanics

- **Mana** pool from Intellect + Will, regenerates over time and faster near ley sources.
- **Spells are learned** from tomes, trainers, or research (Intellect-gated).
- **Casting**: each spell has a cast type — instant, charged, channeled, or placed.
- **Spell slots**: a quick-cast wheel of 8; no 40-spell hotbar.
- **Controls**: press **R** to cast the chosen spell. Hold **R** for the wheel, point with the mouse and let go to choose another; this casts nothing. The chosen spell is saved with the character and stays until another is chosen.
- **Spell schema**: spells are data-driven compositions of **shape** (projectile, cone, area, self, touch, rune) × **effect** (damage, heal, buff, summon, terrain) × **modifiers**. This makes content cheap to produce and balance.

### 7.4 Strategic Magic

- **Ley lines** are part of world generation; holdings on ley nodes generate *Aether* (a strategic resource).
- **Mage towers** in towns produce enchanted goods and battle-mages.
- **Realm rituals** (Sovereign tier): costly, slow, powerful — e.g. *Ward the Border* (raid resistance), *Bountiful Season* (food), *Blight Curse* on an enemy region.
- **Magic law**: realms can license, restrict or ban magic; affects mage-order relations.

**As built (M9)**: aether, mage towers, the three rituals and two laws on magic belong to houses and crowns that are played. Battle-mages and mage orders wait for the faction questlines of M10.

---

## 8. NPCs and Companions

### 8.1 NPC Classes

| Class | Examples | Simulation detail |
|---|---|---|
| Named characters | Lords, companions, quest givers | Persistent strategic entities with full state |
| Role NPCs | Merchants, guards, builders, innkeepers | Spawned from settlement state; persistent per settlement |
| Ambient NPCs | Villagers, peasants, travellers | Ephemeral; regenerated from settlement profile |
| Troops | Soldiers in parties | Tracked as counts by type in strategic layer; materialised only when needed |

### 8.2 Companions

- 12–20 unique hand-authored companions, each with background, skills, personal quest, and opinion triggers (likes/dislikes about player actions).
- Companions can be party members, governors, army captains, or spouses.
- Companion AI in physical combat: follow, guard, aggressive, ranged-only.

### 8.3 Dialogue

- Node-graph dialogue in data files (JSON), with conditions (skill checks, relation, quest state) and effects.
- Persuasion uses Charm vs. target traits; displayed odds, not hidden rolls.
- Generic lord dialogue is templated by trait and relation; companions and quest characters are authored.

### 8.4 NPC AI

- **Physical AI**: goal-based behaviour (built on Minecraft's Brain/Behaviour system or a custom lightweight goal planner — decision in TECHNICAL_ARCHITECTURE.md) with daily schedules for settlement NPCs (work, eat, sleep, patrol).
- **Strategic AI**: utility-based decision making for lords and kingdoms (see SYSTEMS.md).

---

## 9. Settlement Construction

### 9.1 Two Modes

1. **Manual building** — the player places blocks as in Minecraft. Any structure the player builds inside a holding's boundary can be **registered** as a functional building if it meets requirements (e.g. a Smithy needs an anvil, a furnace, a roofed area ≥ 30 blocks).
2. **NPC-assisted building** — the player selects a **blueprint** (culture-specific or player-saved), places a ghost preview, and assigns builders. Builders consume materials from the settlement stockpile and place blocks over time.

### 9.2 Blueprints

- Shipped blueprints per culture × building type × tier.
- **Player-saved blueprints**: select a region with a surveyor's tool, save as blueprint, reuse it anywhere. Not built yet.
- Blueprints declare their **function** (housing, smithy, barracks, wall segment, mage tower…), required blocks/tags, and capacity.

### 9.3 Functional Buildings

Functional buildings change strategic values (housing → population cap; barracks → recruit pool; walls → siege defence; market → trade income). Validation is rule-based and re-checked when blocks change, so griefing your own wall lowers its defence.

### 9.4 Settlement Growth Without the Player

AI lords and unvisited settlements grow **abstractly**. Their physical form is updated by swapping in a template tier the next time the chunks load, never by simulating builders off-screen.

---

## 10. Economy

### 10.1 Currency

Single currency: **Crowns** (gold). Physical coin item for flavour, but balances held in an abstract purse to avoid inventory clutter.

### 10.2 Goods

~30 trade goods in categories: food (grain, fish, meat, ale), raw (iron ore, timber, stone, wool, hides, ley crystal), processed (tools, weapons, armour, cloth, potions, enchanted goods), luxury (wine, jewellery, spices, tomes).

### 10.3 Markets

- Each town has a market with stock and price per good.
- Price = base × f(supply/demand), recalculated daily.
- **Caravans** physically move between towns on the strategic layer, carrying goods and equalising prices. Raiding caravans affects prices.
- Player can trade, run caravans, own workshops (convert raw → processed goods per day).

### 10.4 Realm Economy

- Income: taxes, tariffs, workshops, ransoms, loot.
- Expenses: troop wages, garrison upkeep, construction, court costs.
- Negative treasury → morale and loyalty penalties, desertion.

### 10.5 Bridging Minecraft Items

- Physical Minecraft items (iron ingots, logs, cobblestone) can be **deposited** into a settlement stockpile and converted to trade goods at fixed ratios, and vice versa. One-way exploits (e.g. infinite cobble → money) are prevented with diminishing value and per-good demand caps.

---

## 11. Armies and Warfare

### 11.1 Parties and Armies

- **Party** — a lord (or the player) and their troops, moving on the strategic map.
- **Army** — multiple parties gathered under a marshal. Requires influence to call.
- Troops by type and tier (e.g. Ostrane Recruit → Footman → Man-at-Arms → Knight). Upgrades through XP and gold.

### 11.2 Strategic Map Movement

- The strategic layer runs on its own clock. Parties move along the road graph and through regions at speeds based on size, cavalry ratio, terrain and Scouting.
- When the player is in the physical world, nearby strategic parties are **materialised** as real entities along roads. Far ones remain abstract.

### 11.3 Sieges

- Siege phases: encirclement → siege camp construction (time) → assault or starve-out.
- **Physical sieges** use the actual castle in the world: ladders, a siege tower and a battering ram as entities; walls can be breached at designated weak points (pre-authored breach segments on templates, not arbitrary destruction).
- Siege damage persists on the physical structure until repaired (via construction system).

**As built (M8)**: a camp goes up before the walls, then ladders, a ram, a siege tower and trebuchets are built. Trebuchets bring down one stretch of the wall, block by block. Whoever serves the besieging crown can join the assault and climb the ladders with everybody else. Masons repair the walls once the owner has paid them. The breach is wherever the wall beside the gate allows it, instead of marked on a template.

### 11.4 War Lifecycle

Casus belli → declaration → campaigns → war weariness accumulates → peace with terms (tribute, territory transfer, prisoner exchange).

**As built (M8)**: crowns go to war for a reason one can read, besiege what they want, and make peace when both have had enough. The loser of a crushing war pays tribute. Prisoners are not taken, so there is nothing to exchange.

---

## 12. Diplomacy

- **Relations**: per lord-pair and per kingdom-pair (−100..100).
- **Actions**: declare war, propose peace, alliance, non-aggression pact, trade agreement, tribute, marriage, vassalage request, defection offer.
- **AI evaluation**: utility-based. Each AI kingdom scores options by strength ratio, war weariness, economic need, personality and relations. AI explains rejections ("King Aldric believes you are too weak to be a useful ally").
- **Influence**: political currency spent on calling armies, proposing laws, and diplomatic actions.
- **Council**: at Sovereign tier, the player's vassals vote on laws and war; ignoring them costs loyalty.

**As built (M8)**: the book has a page for the crowns: who they are, how they feel about each other, what they have sealed, and what your own crown would say to each proposal, with every reason. A vassal can spend influence to speak for one of them. Alliance, pact, trade, tribute, war and peace are in.

**As built (M9)**: whoever holds a castle or a town, has renown 400 and 150 influence can ask their steward for a crown. Lords who like them follow, and the old crown comes to take its land back. A sovereign's page has laws (four subjects, two answers each), the council's votes, the lords and what they hold, land to give away and envoys that wait for an answer. Lords of other crowns can be talked into changing sides, whole crowns can be asked for homage, and a lord who thinks well of you may agree to a marriage.

---

## 13. Quests and Campaigns

### 13.1 Quest Types

| Type | Source | Authoring |
|---|---|---|
| **Main campaign** ("The Sundered Crown") | Fixed arcs, procedural placement | Hand-authored, ~10–15 hours |
| **Faction questlines** | Each culture and mage order | Hand-authored, 3–6 quests each |
| **Companion quests** | Companions | Hand-authored, 1–3 each |
| **Radiant contracts** | Lords, guilds, notice boards | Ten kinds of work with 40 tales between them; targets come from the simulation |
| **Emergent** | World events (plague, invasion, succession crisis) | Systemic triggers |

### 13.2 Main Campaign Outline

The Celestine Imperium shattered a century ago when its last emperor died without heir and the Crown of Ley was broken into shards. The shards are scattered in ancient vaults. Whoever reunites them could legitimately claim imperial authority — or unleash what the Imperium sealed away. The main campaign is **optional and parallel** to the sandbox: the player can ignore it and conquer by the sword, or pursue it for a legitimacy-based path to Emperor. A late-game crisis (the Sundering — a blight invasion) triggers in either case to test the realm the player has built.

**How it begins.** Nobody meets a boss before they have learned to fight, been paid and been to a smith. Three stories lead into the game, each harder than the last, and each asks for what the one before has taught or given:

| Story | What happens | What it teaches | What it leaves the player with |
|---|---|---|---|
| **Mud to the Knees** | Thieves took the seed grain. Hob the watchman will not let anybody near them before he has seen them fight; three thieves at a fire; the grain goes home | Striking, guarding, dashing, wounds and rest, the smith | Padded armour, some coin, one Fine piece |
| **A Name Worth Knowing** | A letter to the innkeeper in town, two pieces of paid work, and the neighbouring village held against Red Hamo's band in three waves, with its people alongside | The town, the board, trading, fighting several at once and beside others | Coin for leather, a helmet, renown |
| **The Bell Below** | Odo's journal, Corvane, the two halves of the seal; then three watch-stones in the hills, each with a watch to beat, before the door turns; ten rooms, the Warden, the Prelate | Magic, exploring, puzzles, bosses | Imperial steel, storied weapons, the first shard |

Both great guards change as they weaken. The Warden calls two sentinels at 55% of his health and beats the floor again and again. The Prelate hides behind his ward and calls for help at 60%, and at 28% the floor bursts wherever somebody stands still. Both can take more for every companion who comes along. A new story of the main campaign keeps to this: smaller encounters first, one new thing at a time, the great fight last.

**How it goes on (M10).** Three more stories carry it to its end, and each asks for a decision that stays:

| Story | What happens | What it brings |
|---|---|---|
| **Twelve Bells** | A second shard in another vault, a third in a barrow, and Vesper, who wants them too | Imperial steel, allies or a rival |
| **A Crown in Pieces** | A shard worn as a brooch, one at the bottom of a drowned well, and the archive that says what the crown was for | The Last Edict |
| **The Thirteenth Stroke** | The ground opens across the land. The fires are held, the heart door opens to the crown, and somebody is already sitting on the throne | The crown is worn, broken or given away; one Crown-forged piece of the player's choice |

**The peoples and the college.** Every people and the Lantern College have a story of three quests, each with a companion of its own; the college's second companion, Decimus, has one more. They ask for different things: a tourney and an open gate in Ostrane, beacons and a shield wall in Vaelmark, false coin in Sarith, a blighted mine in Druhmar, a cohort that was never dismissed in Celestine, signal fires in Grael, an examination and a well at the college. Each ends in a choice, and each pays with a storied piece.

### 13.3 Quest Engine

- Quests are state machines defined in data: stages, objectives, triggers, rewards, failure conditions.
- Objectives reference abstract targets (a lord, a settlement, a region, an item) resolved at runtime so radiant quests can target procedural content.
- Journal UI shows active, completed and failed quests with map markers.

### 13.4 Dungeons

- Hand-authored room modules assembled procedurally (jigsaw), themed per dungeon type (Imperial vault, barrow, blighted mine, troll lair, drowned well, crypt).
- Each dungeon: entrance, 6–20 rooms, mini-boss, boss/vault, loot table tier.
- Traps, puzzles (rune doors, pressure plates, ley conduits) and environmental storytelling via lore books and notes.

---

## 14. UI and Presentation

### 14.1 Screens

| Screen | Purpose |
|---|---|
| HUD | Health, stamina, mana, compass with markers, quick-cast wheel, party status, minimal notifications |
| Character | Attributes, skills, perks, equipment |
| Party | Troops, companions, upgrades, wages |
| Campaign Map | 2D painted strategic map: regions, settlements, parties, borders, ley lines, fog-of-war. Fast-travel is "travel" (time passes, encounters possible) |
| Kingdom | Holdings, laws, vassals, finances, council |
| Diplomacy | Kingdom relations, proposals, treaties |
| Settlement | Stats, buildings, projects, governor, market |
| Journal | "Your road so far" (story, side stories, places visited, rank, level, perks, spells and deeds), quests, "What next?" (what is worth doing now, from `leads.json`), lore, encyclopedia of lords and places |
| Belongings | Everything the player owns and where it is: gear, purse, horse, trade goods, chests they filled, people and land. Opened with I; a chest clicked there shows on the compass |
| Guide | One short page for each system, opened with B or from the book. A tip shown at first contact names its page |
| Dialogue | Character portrait (rendered 3D head/bust), branching options, skill check odds |
| Battle Orders | Radial menu for troop commands |

**Free, never lost.** Nobody is made to follow the story, but there is always an answer to "what now?". With no story and no contract under way, the compass marks the first open lead. What works differently from Minecraft is said where a player meets it, such as on a vanilla sword.

### 14.2 Presentation Standards

- **Original UI art**: parchment, iron and wax-seal motif; consistent 9-slice frames; one display font + one body font (bitmap-compatible).
- **No vanilla screens visible during normal play** except the inventory where unavoidable — replaced by a DYNASTY-styled inventory.
- **Title screen**: custom main menu with "New Campaign", "Continue", "Load Campaign", "Settings". New Campaign wizard lets the player set seed, continent size, kingdom count, difficulty and character creation.
- **Camera**: optional over-the-shoulder third-person combat camera (stretch goal; default first-person).
- **Audio**: original ambient score per culture/region, combat stingers, UI sounds.

---

## 15. Saving and Progression

- A DYNASTY campaign is **one Minecraft world folder** plus a `dynasty/` subfolder containing strategic campaign data.
- **Autosave**: every in-game day (configurable), on entering/leaving settlements, before battles.
- **Manual saves**: named campaign snapshots (copy-on-write of strategic data + world region files via snapshot mechanism; see TECHNICAL_ARCHITECTURE.md §Persistence).
- **Versioned saves**: every save stamped with schema version; forward migrations required for every schema change.
- **Crash resistance**: atomic writes (write-temp → fsync → rename), rolling backups (last 5 autosaves), integrity checksum per file, recovery prompt on load if corruption is detected.
- **Difficulty**: Story, Standard, Hard, Ironblood (single save, permadeath, Dynasty mode required to continue).

---

## 16. Open Design Questions

1. Third-person combat camera as default, or first-person default? (Affects animation priority.)
2. Should the Nether be repurposed as a magical "Underrealm" or disabled entirely?
3. Hard cap on continent size for performance (proposal: 8k default, 16k max).
4. Is Dynasty mode (play as heir) a v1 feature or post-v1?
5. Romance/marriage depth: purely political, or companion romance arcs too?
