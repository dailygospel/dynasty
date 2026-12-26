# DYNASTY — Systems Specification

Status: **Draft v0.1 — awaiting project approval**
Companion to GAME_DESIGN.md (what and why) and TECHNICAL_ARCHITECTURE.md (where). This document defines **how each system works**: data, rules, interfaces, events and dependencies.

Notation: `Layer` = Strategic (S), Physical (P), Gameplay (G), Presentation (C), Persistence (D).

---

## 0. System Index and Dependencies

| # | System | Layer | Depends on |
|---|---|---|---|
| 1 | Campaign Clock | S | core |
| 2 | Continent Generator | S | Clock, RNG |
| 3 | Physical Worldgen | P | Continent Generator (via bridge reader) |
| 4 | Kingdoms & Clans | S | Continent |
| 5 | Settlements (abstract) | S | Kingdoms, Economy |
| 6 | Economy & Markets | S | Settlements |
| 7 | Parties & Armies | S | Kingdoms, Settlements |
| 8 | Battle Resolver (auto) | S | Parties |
| 9 | Diplomacy & War | S | Kingdoms, Parties |
| 10 | Strategic AI | S | 4–9 |
| 11 | Materialisation Bridge | Bridge | 3, 5, 7 |
| 12 | Character & Progression | G | core |
| 13 | Combat | G/P/C | Progression, Animation |
| 14 | Magic | G/P/C | Progression, Combat |
| 15 | NPC Physical AI | P | Combat |
| 16 | Companions & Party UI | G/C | Progression, Parties |
| 17 | Dialogue | G/C | Quests, Relations |
| 18 | Quests | G | Most systems (via events) |
| 19 | Construction | G/P | Settlements, Economy |
| 20 | Field Battles | G/P | Combat, NPC AI, Bridge |
| 21 | Sieges | G/P | Field Battles, Construction |
| 22 | UI Toolkit | C | — |
| 23 | Campaign Map | C | Continent, Parties views |
| 24 | Persistence | D | all state owners |
| 25 | Content Loading | core | — |

---

## 1. Campaign Clock (S)

- `strategicTick` = 1 in-game hour. 24 per day, 28 days per season, 4 seasons per year.
- Driven by Minecraft's day time: every 1,000 MC ticks of daytime ⇒ 1 strategic tick (matches 24,000 ticks/day).
- `TimeSkipCommand(hours)` used by travel, rest, wound recovery; advances strategy in a loop with a per-frame time budget, showing a progress overlay.

### Tick Order (each strategic tick)

1. Clock advance, scheduled events
2. Settlement production & consumption (daily at hour 0)
3. Market price update (daily)
4. Caravan movement
5. Party movement & encounter detection
6. Battle resolution (non-player)
7. Siege progress
8. Diplomacy evaluation (time-sliced; each kingdom evaluated every 24 ticks, staggered)
9. Lord AI decisions (time-sliced)
10. Events drain (enqueued events dispatched)
11. Dirty-flag marking for persistence

Order is a tested contract; changing it requires a design note.

**Built in M1**: step 1, steps 2–3 (the economy, daily at midnight), noble lives (births, deaths, successions; right after the economy) and step 10. Steps 4–9 arrive with their systems.

---

## 2. Continent Generator (S)

**Input**: `CampaignSettings{seed, size, kingdomCount, historyYears, difficulty}`
**Output**: `ContinentMap` (immutable): heightfield sample grid (1 sample / 16 blocks), climate grid, regions, rivers, roads, settlement sites, POIs, kingdoms + initial history.

Stages (each a pure function, individually testable):

```
seed ─► LandmassStage ─► ClimateStage ─► RegionStage ─► HydrologyStage
     ─► SettlementSiteStage ─► RoadStage ─► KingdomStage ─► HistoryStage ─► POIStage
```

Each stage gets its own named RNG stream so adding a stage doesn't reshuffle earlier ones.

**As built (M1)**
- The continent is saved with the campaign, not regenerated, so later changes to the generator never alter an existing world.
- The terrain and yields per terrain are data (`data/dynasty/terrain/yields.json`).
- History simulates wars, marriages, successions, uprisings and ruined settlements year by year. The economy then runs for three settling years before day 0, so markets open in balance.
- Generation uses `StrictMath` only, so a seed gives the same world on every computer.

---

## 3. Physical Worldgen (P)

- `ContinentGenerator` builds each chunk from the surface that `dynasty-terrain` works out (TECHNICAL_ARCHITECTURE.md §4.3a). Vanilla noise is not used. Vanilla carvers and features run on top.
- Settlements are assembled from templates (`tools/structures/`) by a planner that lays out streets, plots and fields. Ruined settlements lose their roofs, floors and part of their walls.
- No two towns are alike. `CityPlanner` first chooses what kind of town to draw: small, middling or great; open, or behind a stockade, a wall, or a wall and a moat; uneven, long, L-shaped, stepped or round; with one of three gatehouses. Market and gates lie off the middle and streets turn on their way, so nobody looks from the gate straight onto the square. Great towns get a second square and some a lord's keep.
- `StrongholdPlanner` draws the castles. They outdo the towns: on a mound nine blocks high, all of stone, walls twice as high as a town's, and a keep of 60 to 70 blocks that looks over a paved court and an avenue to the gate. Four kinds (all in one line, behind a moat, with corners drawn in, or with the keep to one side), four keeps, three gatehouses, three corner towers and two towers along the walls. The lord holds court in the throne hall of the keep (anchor `throne`).
- `Undercroft` plans what lies in the ground: a gaol under a turret in every village and town that has free grass for one, and under a castle a vault of 29×29 blocks with stores, kitchen, dormitory, prison, guardroom and strongroom. A stair in the court leads down to it, and a drain that comes up in a heap of boulders at least 14 blocks outside the walls. Tunnels find their own way round foundations and moats. These pieces are `SitePlan.below`; they stand apart from `pieces` because nothing on the grass may count them as buildings. `Cellars` in `dynasty-mod` digs them in land that was made before there were any, as soon as somebody comes near and only where nobody has built.
- `SitePlanner` keeps lamps out of every gateway, 26 blocks deep on both sides, and out of the ends of streets. Lamps that older land has there are listed as `SitePlan.misplaced`, and `Cellars` takes them away.
- Every such castle keeps two level plots of 19 by 15 blocks free inside its walls: `SitePlan.lots()`. Nothing grows or is built on them until a lord does. Castles of older editions have none.
- `LandModel.vary` hands out these kinds so that neighbours have as little in common as possible. The drawing comes before the roads, so that these lead to the gates it has.
- `FortPlanner` drew the castles of the fourth edition, `TownPlanner` and `CastlePlanner` all of the third, and they still do for campaigns begun with these.
- Roads keep level with a settlement while they are near it (`RoadNetwork.bounds`), because the land follows the road beside it. Between two settlements that lie close together a road climbs as steeply as it must.
- `Settling` sweeps the snow off streets, courts and roads.
- A `Look` says what a building is made of: stone, timber, infill, roof and cloth. `looks.json` (written by `tools/structures/looks.py`) lists what each people builds with. `LookProcessor` swaps the blocks of a template as it is placed, so one drawing serves all six peoples.
- `placement_modifier_type` `dynasty:wild_land` keeps trees and boulders off roads, fields and plots. Ore veins replace plain stone only, and no masonry uses plain stone, so ore never shows in a wall.
- **Places under the land** (`Delve`): a door in the wilds, stairs, and rooms one behind the other down to whoever lives there. Six kinds, each with its own rooms, dwellers, great one and light: vault, barrow, mine, lair, well and crypt. Four tiers decide how much its dwellers can take and what lies in its strongbox (`Depth`). `vault/DelveDirector` wakes the rooms as somebody comes near, runs the riddles and the halls that must be held, and keeps with the campaign what is done; `Perils` throws what the great ones throw, and everything shows where it will strike before it does. A delve in which somebody has made a home in an older save is left alone.
- **Worn trails** (M7.5): `Trails` works out, beside the running game, where people would walk without a road: between neighbours whose road goes the long way round, from hideouts to the road, and to the doors of cleared delves. `people/WornGround` keeps how much each is used, which changes once a day with peace, outlaws and cleared delves, so a trail comes and goes where nobody is near. Real feet and hooves wear single columns; a chunk keeps its own wear (attachment `dynasty:worn`) and heals by the days gone by when it is seen again. Only ground that belongs to nobody wears: no road, field, water or settlement, and nothing somebody has dug, laid or tilled. The original block is remembered and comes back.
- No vanilla structures. No vanilla monsters, patrols, traders or phantoms: DYNASTY brings its own dangers.
- Custom `BiomeSource` mapping region climate → DYNASTY biomes.
- **Invariant**: worldgen reads only immutable map data → safe on worldgen worker threads.

---

## 4. Kingdoms & Clans (S)

```java
record Kingdom(KingdomId id, String name, CultureId culture, ClanId rulingClan,
               Set<ClanId> clans, Laws laws, Treasury treasury, Set<SettlementId> holdings,
               KingdomPersonality personality) {}
record Clan(ClanId id, String name, Optional<KingdomId> kingdom, Set<LordId> members,
            int tier, int renown, int influence) {}
record Lord(LordId id, String name, ClanId clan, CultureId culture, Traits traits,
            Skills skills, Optional<PartyId> party, LordGoals goals, boolean alive, Age age) {}
```

**As built (M1)**: every notable event is a `ChronicleEntry{day, kind, args}`. The same record is saved as the campaign's history and posted on the event bus, so the chronicle and what other systems hear can't disagree. Text comes from translation keys (`lang/chronicle.en_us.json`).

**As built (M5)**: a player who swears fealty founds a house (`Clan.player`). Nobody marries it off, rides out for it or spends its coin. `StrategicCommand` has `PaySword`, `SwearFealty`, `ChangeFealty`, `GrantFief` and `DrawIncome`; nothing else touches the world. `Fiefs` finds a village whose holder has more land besides, so nobody is made landless. A few small realms have none to give, and their lords say so before anybody kneels. A player's land leaves them about 1.5 pence a head each day at the usual tax and never more than half of what comes in; the estate spends the rest, as other houses do. The `player` mark is only written when it is set, so older saves and golden worlds read as before.

What a player stands for is in `rpg/standing`: `Standing` (hired or sworn, honour, influence, merit, regard of each lord), `Rank` (how many soldiers follow) and `Opinion` (regard, the lord's traits, honour, renown and shared crown make one number from -100 to 100).

---

## 5. Settlements (abstract) (S)

```java
record Settlement(SettlementId id, SettlementType type, String name, RegionId region,
                  Optional<ClanId> owner, int prosperity, int loyalty, int security,
                  FoodStock food, Garrison garrison, Militia militia,
                  Set<BuildingInstance> buildings, Policies policies,
                  PhysicalTemplateState physical /* tier, damage flags, variant */) {}
```

Daily update: production (by buildings + region resources) → consumption → food delta → prosperity/loyalty drift toward targets driven by policies, owner culture match, security, food.

---

## 6. Economy & Markets (S)

- `Market(settlementId, Map<GoodId, MarketEntry{stock, demand, price}>)`.
- Price: `price = base × clamp((demand / max(stock, ε))^k, 0.25, 4.0)`, k = 0.6 default.
- Caravans: owned by a clan or player; route chosen by expected profit; carry goods; vulnerable to raids (encounter rules).
- Player trade transactions are `TradeCommand`s; slippage applied per unit.
- Minecraft item bridge: `StockpileExchange` with per-good conversion ratio and daily demand cap.

Invariants (property-tested): no negative stock; money in all purses and treasuries equals coin minted minus coin worn out. Taxes, wages, upkeep and trade only move coin between purses.

**As built (M1)**
- Money is counted in whole pence and goods in whole thousandths. There is no rounding drift.
- Until caravans exist, each village and castle trades with its market town over the road; towns don't trade with each other.
- Food comes first: people buy food before anything else, work the fields harder when stores run low, and a town lets food out of its gates only once it has three weeks in store.
- People move between a town and its villages, towards food, work and room.

---

## 7. Parties & Armies (S)

```java
record Party(PartyId id, PartyLeader leader, TroopRoster roster, Position2D pos,
             MovementOrder order, Morale morale, FoodStock food, Optional<ArmyId> army) {}
record TroopRoster(Map<TroopTypeId, TroopStack{count, wounded, xp}>) {}
```

- Movement on road graph (fast) or cross-country (slow), speed from roster composition and terrain.
- Encounter detection via spatial hash; triggers `EncounterEvent` → battle resolver or player prompt.

**As built (M6)**: `strategy/war`. `Warfare` runs once an hour.
- Two crowns fall out (the first time on day 3, and always with one of the home people in it), and each raises a `Host`: a marshal and up to six lords with a `Contingent` each, who ride in while the host gathers for 44 hours. The attacker marches on the nearest holding of the enemy, the defender to where the blow will fall, at 150 blocks an hour. Where they meet, `Fields` finds open, dry and even ground, and they draw up at least five hours before a battle that begins between 8 and 15 o'clock.
- A host is gathering, marching, waiting, facing or homeward (`Host.Stage`). A lord brings the soldiers of the household and calls up the villages; the more militia they have, the more come. The dead are missing there afterwards.
- A battle is decided by the resolver unless somebody plays it; then `StrategicCommand` hands the outcome back. After a few battles both crowns have had enough, and a truce of 24 days follows. What the winner does next is a matter of land: see §9 and §21.
- `Heraldry` gives the oldest crown of a people its arms, and every later one the same sign in other colours. When two crowns of one people meet, all their soldiers also wear a sash and armbands in their own colour.

### 7.1 Field battles

`combat/battle` holds the rules and knows nothing of Minecraft. A `Field` is told every tick where everybody stands and answers with a `Motion` for each soldier; `FieldBattle` in the mod gives them bodies, and `Meadow` fights the same battle without the game, which is what the resolver is measured with.
- **Groups**: foot, bows, horse and leaders on each side, and a group of their own for a player's company. Each has an `Order` (follow, hold, charge, retreat, or left to the captain) and a `Formation` (line, shield wall, loose, wedge).
- **Captain**: leads every group no player has asked for: walks up in good order, lets the archers work, sends the foot in at the right moment and the riders round the end of the enemy's line. A bold marshal attacks sooner.
- **Nerve**: falls where the enemy is in the majority, when friends nearby fall or run, when a captain falls, when a horse breaks in, when one's own side has lost more than the other, and with time. It comes back away from the enemy, and when an enemy falls close by. Whoever has none left runs, and a side breaks when too many do.
- **Spirit** (`Force.spirit`): no day is like another. Each side throws for its day once, before the battle: on a good one nerves hold longer, blows come sooner, guards stay up and the whole side stays when fewer are left; on a bad one the reverse. The marshal's skill shifts the throw. Without it, a host with a tenth more soldiers won 98 battles of 100; now it wins about 70. Marshals say in their own words how the day looks, and a player who has joined them may speak to the host once. If they want to hear it, their spirit rises by 30 %.
- **Waves**: at most 150 soldiers are on the field at once, shared out by the size of both hosts. The rest come up behind their own line in groups, a fair share of every kind each time.
- **Horses** (`combat/mounted`): `Gallop` gives a horse speed over many strides and makes it turn wider the faster it goes. `Impact` turns speed into harm, for a couched lance and for the horse's chest. A shield wall that faces a horse wounds it. Players and soldiers ride by the same rules.
- **Ground** (`Terrain`, `Detour`): soldiers steer straight at their place and round small things as they come to them. The heights they go by are kept in sixteenths of a block, because a field is a step up from a trodden path. Whoever has come less than a third of the way they walked looks for a path as any other creature does, at most three soldiers of a battle in one tick, and takes the leaves off a tree if nothing else helps. In a house they go by its floor instead of its roof, and open doors. Whoever cannot get to their place, because it lies in a wall, stays near it after a while. The winners of a battle gather where the ground is open. `MarchGameTests` sends hosts across real country, where 4 % may be late, and straight through the middle of towns, where 15 % may end up more than 16 blocks from their place.
- **Courage** (`Field.courage`): how far a side is from running, by the same sum that makes it run: who is left, how many stand against them, and the spirit of the day.
- **Explained while it is played**: the bar shows who is left and each side's courage, and says how the fight begins. Whoever leads people, or has staged the battle, sounds the horn from the orders wheel. A line that is told to hold is drawn on the ground. In a player's first battles the `Coach` says one thing at a time, when it matters, and a lesson that can be tried is over once the player has done it.

---

## 8. Battle Resolver (S)

For battles without the player. Lanchester-style rounds:
- Each side's strength = Σ (troop tier power × morale × leader Tactics modifier × terrain modifier).
- Rounds until rout (morale < threshold) or annihilation; casualties distributed by tier weights.
- Output: `BattleResult{winner, casualties, prisoners, loot}` → applied via `ResolveBattleCommand`.
- Calibration target: auto-resolve outcome distribution within ±10% of physical battle outcomes for the same rosters (measured in M6 harness).

**As built (M6)**: `Resolver`. Each side is worth the sum of its soldiers, each kind of each people with a worth of its own; archers are worth more behind foot, riders more against archers, and the marshal's skill adds to all of it. The ratio of both, sharper in larger battles, gives the odds; one throw of the dice decides, and rounds after that decide how many fall. The worths are not guessed: `BattleHarness` fights random hosts soldier by soldier on the `Meadow`, and `Fitting` finds the numbers in `strengths.json` that explain the outcomes best. They are checked against battles that crowns gave each other in simulated worlds and that the fitting has not seen.

```bash
./gradlew :dynasty-simharness:battles --args="sample 640 8 1 mixed.txt"        # 640 battles of random hosts, each fought 8 times
./gradlew :dynasty-simharness:battles --args="wars 400 8 1 wars.txt"           # 400 battles that crowns gave each other in simulated worlds
cat mixed.txt wars.txt > fought.txt
./gradlew :dynasty-simharness:battles --args="fit fought.txt strengths.json"
./gradlew :dynasty-simharness:battles --args="wars 50 200 7001 unseen.txt"     # 50 more from other worlds, each fought 200 times
./gradlew :dynasty-simharness:battles --args="compare unseen.txt"              # how far the resolver is from them
```

The last fit is 4.5 points from those fifty on average, and within ten points in 44 of them. Two are more than fifteen points off: what one people's archers do to another's riders is not in the numbers. As many fall in the reckoning as on the field: 22 % of the winners and 52 % of the losers.

Whoever changes a weapon, an animation, a troop or a rule of battle has to do this again; `AutoResolveTest` fails if they do not and it matters.

---

## 9. Diplomacy & War (S)

- `Relations`: sparse matrix (kingdom×kingdom, lord×lord), decays toward baseline.
- `WarState{attackers, defenders, startDay, warScore, weariness}`.
- Proposals: `DiplomaticProposal{from, to, type, terms}` evaluated by `ProposalEvaluator` returning `Evaluation{accept, utility, reasons[]}` (reasons are shown to the player).

**As built (M8)**: `strategy/diplomacy` for what crowns agree on, `strategy/war` for what they fight over.
- `Statecraft.weigh` is the only place where a crown makes up its mind. It returns an `Evaluation`: a list of `Motive`s with weights, whose sum is the answer. The page of the crowns and the chancellors show the same reasons that moved the crown, so an explanation can never differ from the decision.
- `Embassies` runs once a day. Neighbours send envoys now and then; a `Treaty` is an alliance (112 days), a pact (56), trade (84, worth silver to both treasuries) or tribute. Whoever attacks a crown with an ally has to deal with both. Feelings fade towards nothing.
- A war has a `Cause`, a score and the weariness of both sides. It ends when both have had enough; whoever is behind can sweeten it with silver, and a crushing defeat costs tribute. Afterwards both crowns leave each other alone for 24 days.
- A village opens its gates to a host that has won. A castle or a town has to be besieged (§21). What has been taken stays taken: whoever led the host holds it, unless they have plenty.
- Three things keep a realm from swallowing the continent. A crown with more than 27 % of all land makes everybody uneasy, its own lords included (`Statecraft.GREAT`); fewer of its lords answer a call to arms; and a strong vassal house may walk out with its lands (`Secession`).
- A player who has sworn an oath can speak at court for war, peace or a treaty. It costs influence and becomes one more reason, `COUNSEL`, in the next decision.
- Prisoners are not exchanged, because there are none.

### Crowns that are played (M9)

- **Taking one.** `Sovereignty.refusal` is the only list of what stands in the way: no land with walls, a siege, or a crown already worn. The steward of a holding says it in words. `rpg` asks for the rank (`Rank.SOVEREIGN`: renown 400) and the influence, and `Allegiance.rebel` asks every other house of the realm whether it would ride along. `CrownCommand.Declare` founds the realm, moves those houses over and starts a war with `Cause.REBELLION`, which the old crown may win: a rebellion that has lost its last wall is over, and the house is buried as a crown (`Warfare.bury`).
- **Laws.** `strategy/laws.json` has four subjects with two answers each. One law can hold for each subject, or none. A law is a set of the same boons that buildings give (`Stewardship.boons`), a factor on the levy, and what each `Trait` thinks of it. Only crowns that are played have laws, so a world in which nobody rules runs exactly as before.
- **Council.** `Moot` lets the vassals vote on a law or a war. A vote weighs as much as the house's land. A crown may overrule its lords at twice the influence, and every lord remembers how the vote went. The page shows each voice before anything is spent.
- **Envoys.** A crown that wants something of a player sends an `Envoy`, who waits six days for an answer; silence is a no. The player's own proposals are weighed by `Statecraft` like anybody's, homage included.
- **Vassals.** `Allegiance.change` is what the head of a house answers when a sovereign asks them in person to change sides: regard, might, character, laws, borders. `CrownCommand.RaiseHouse` makes a new house for a holding. A vassal house that is unhappy with its sovereign may leave by the rules of `Secession`.
- **Marriage.** A lord of good standing may give away a grown and unmarried relative (`Sovereignty.match`). It brings a dowry, renown, and better feelings between two crowns.
- In the mod, `saga/Throne` turns answers and buttons into commands, and `screen/Throne` is the page of the book.

---

## 10. Strategic AI (S)

**Utility AI** with time-slicing:

- Kingdom level (every 24 ticks): consider declare war / peace / alliance / call army. Each option scored by weighted considerations (strength ratio, weariness, treasury, relations, personality).
- Lord level (every 6 ticks): choose a behaviour — patrol, raid, besiege, defend, recruit, trade, return home, join army.
- Budget: AI may consume at most 1 ms per strategic tick; work beyond that is deferred to next tick.
- Debug: `/dynasty ai explain <lord>` prints the last decision's scored options.

---

## 11. Materialisation Bridge

States per strategic object: `ABSTRACT → MATERIALISING → MATERIALISED → DEMATERIALISING → ABSTRACT`.

- **Party**: on materialise, spawn up to N representative entities (cap per party, e.g. 12 when merely travelling, all troops up to on-field cap in battle). Remaining troops are tracked as "off-screen reserve".
- **Settlement**: spawn role NPCs (merchants, guards, builders) and ambient NPCs at schedule anchor points; ensure physical template tier matches abstract tier (upgrade only on chunk load, never mid-view).
- **Write-back**: casualties, item transfers and positions folded into abstract state on dematerialise or at save.
- **Hysteresis**: materialise at 128 blocks, dematerialise at 160, to avoid thrashing.

---

## 12. Character & Progression (G)

```java
record CharacterSheet(Attributes attrs, Map<SkillId, SkillProgress> skills,
                      Set<PerkId> perks, int level, int renown, int honour,
                      int unspentAttributePoints) {}
```

**As built (M4)**: `Sheet` in `dynasty-rpg`. Six attributes, six backgrounds, skills that grow by use (One-Handed, Two-Handed, Archery, Shield, Evocation, Restoration) and perks that come by themselves when a skill is high enough. All numbers are in `data/dynasty/rpg/`.

- `SkillUseEvent(skill, magnitude)` from combat/magic/trade/etc. → XP = magnitude × attributeScaling × diminishing(skillLevel).
- Level threshold curve defined in data; tested for monotonicity and pacing (target level 30 at ~40 hours).
- Same sheet type used for companions and lords (lords' sheets are coarse but compatible).

---

## 13. Combat (G/P/C)

The rules live in `dynasty-combat`, which knows nothing of Minecraft. `dynasty-mod` gives them bodies: `Combatant` on the server, `Onlooker` and `OwnFight` on the client.

### Data (`dynasty-combat/src/main/resources/data/dynasty/combat/`)

| File | Contents |
|---|---|
| `weapons.json` | class, damage per type, reach and haft in blocks from the fist, weight on the feet |
| `movesets.json` | per weapon class: stance, block, and for each attack its animation, stamina, force, poise and guard damage, lunge |
| `shields.json`, `armours.json` | stability and arc of a guard; resistances and poise |
| `roles.json` | who a person is: equipment, health, speed, and the temper of its brain |
| `humanoid.animation.json` | poses for the shared skeleton, written by `tools/anim/build.py` from `tools/anim/clips.py`. Timing is read from the markers `charge`, `active_start`, `active_end` and `combo` |

Health and stamina count to 100; one Minecraft health point is five.

**Breath**: a dash costs 28 stamina and holds back recovery for 10 ticks longer than other efforts. Running (`Fighter.run`) costs 0.3 a tick, multiplied by `Prowess.effort` like everything else. Client and server both count it from Minecraft's own sprinting state; `LocalPlayerMixin` keeps whoever is exhausted from sprinting.

**The first horse**: `Mount.FIRST`, a sumpter, is given by `Stable.first` when a character is made, and to characters from older saves that have no horse. No shop sells it, and for stories and hints it does not count as having bought a horse.

**Horses for sale**: `Stalls` draws three to five for every inn from the campaign's seed, the town and the day, so nothing about them is saved; every four days others stand there. One is always of the cheapest kind and costs no more than `rpg/shops.json` says, so that the hint to buy one keeps its word, and one is of another kind. Names come from `rpg/horses.json`. A `Breed` is what sets a horse apart from its kind, up to 8 % of speed and 15 % of everything else, and moves its price. It is saved with the `Mount` and synced by `Warhorse`, because the rider's own game moves the horse. `Points` turns a `Steed` into the numbers from 1 to 100 that the player sees, and says what it is built for. A horse one has is taken in at half its worth.

**Wild horses**: `Horses.wild` has a type of its own for rounceys and coursers, because the game counts and saves roaming animals by type. They spawn from the biomes in `tools/gen_worldgen_data.py`. Minecraft's horses, donkeys and mules do not exist in a campaign: `Wildness` turns those that were saved before into ours when their chunk loads, except tamed ones. `Wildness` also keeps a horse's trust. Food raises it; from 50 on one may get on, and after a few seconds of bucking it gives in with a chance of its trust in per cent, or throws the rider and trusts them a little more. `Stable.tame` then makes it theirs. The horse they had goes to `Saga.stabled`, which every town's stable counter shows first.

**Meals**: `rpg/meals.json`, the plainest first; the first stands for any food nobody named. `Saga` keeps the last meal and the game time at which it ends. `Meals` in `dynasty-mod` puts its health on the body as an attribute modifier of its own, beside the base value that `Sheet` decides, and its stamina into `Prowess.breath`, which client and server both read, so the predicted `Fighter` agrees with the real one.

**Loot and the law**: `rpg/loot.json` says what each kind of building stores and what things are worth; `Loot` rolls it. `Stores` in `dynasty-mod` finds out whose a container is from the settlement's templates (or the distance to a camp's fire), fills it when it is first opened, and compares its contents while the lid is up. `Law` looks for a witness, keeps the alarm and decides what a guard's word does; `ArrestGoal` walks a guard to the thief. `Rap`, part of `Saga`, holds the fines by settlement and which cell the player sits in, so both are saved. `Cell` is one of the cells in a gaol or undercroft. Where nothing could be dug it fits out the hollow ground floor of a `tower` piece of at least 9×9 blocks instead, so layouts must keep one such tower in every castle. Weapons the guards keep are saved with the player as an attachment.

### Flow

1. Client: input → `FightIntent{wish, direction}`, and the same wish goes to a predicted `Fighter`, so the swing starts at once. A payload never names a target.
2. Server: `Fighter` checks stamina and state. In every tick between `active_start` and `active_end`, `Swing` samples the animation five times and follows the blade from each position to the next. Whoever it touches is claimed once per swing. Walls stop blades.
3. `health = Σ_type(raw × (1 − resistance_type))`. Guard, perfect block (guard raised at most 5 ticks before the blow), dodge (safe in ticks 1 to 6) and poise decide the `Outcome`.
4. `FighterState` tells everybody who watches what a fighter does; `CombatFx` is the cue for sparks, hit-stop and a shaken camera.

The client draws the same animation the server cuts with, so a blade hits where it is seen. `CombatGameTests` holds the two within 0.05 blocks.

Vanilla's attack does nothing with a DYNASTY weapon in hand or against a DYNASTY person. Vanilla mobs' blows can be blocked and dodged.

### Gear

**As built.** `Gear` and `Grade` in `dynasty-combat` hold the rules, `data/dynasty/rpg/smithing.json` what the smith asks for, and `dynasty-mod` the items.

- **Armour** is a suit for the chest slot and a helmet for the head slot, in four kinds. The numbers of a kind are those that soldiers have in `armours.json`; a suit gives 80% of them and a helmet 20%. `gear.json` says how much more stamina a kind costs. Soldiers are not burdened, so battles are as calibrated as before.
- **Minecraft's own armour** counts only for somebody who wears none of DYNASTY's: 1% per point, 20% at most.
- **Grade** is the item component `dynasty:grade`, 0 to 3, absent when plain. It lives on the item and needs no change to the campaign's save.

| Grade | Blows | Armour lets through | Poise of a full set | Shield: share of the force still felt |
|---|---|---|---|---|
| Plain | ×1.00 | ×1.00 | +0 | ×1.00 |
| Fine | ×1.12 | ×0.94 | +6 | ×0.92 |
| Superb | ×1.25 | ×0.88 | +12 | ×0.84 |
| Masterwork | ×1.40 | ×0.82 | +18 | ×0.76 |

- **The forge** is a counter like the others. A row is one carried or worn piece; `Smithing.Work.refusal` says why it cannot be bettered yet. The server finds the piece again by its slot and checks everything itself.
- **Storied pieces** are entries in `smithing.json`: an item, a grade, a name and a line of history. The deed `award <id>` hands one over, so any quest or dungeon can.
- **What it looks like**: the client reads armour from the synced equipment and dresses the character in `outfit/gear_<kind>` and `hat/gear_<kind>`. From Superb on it is the `gear_fine_<kind>` make, and weapons show gilt fittings and brighter steel.

---

## 14. Magic (G/P/C)

Spell definition (data):

```json
{
  "id": "dynasty:firebolt",
  "discipline": "evocation",
  "cast": { "type": "instant", "mana": 18, "cooldown_ms": 600 },
  "shape": { "type": "projectile", "speed": 1.6, "gravity": 0.0, "max_range": 48 },
  "effects": [ { "type": "damage", "damage_type": "fire", "amount": 14 },
               { "type": "ignite", "seconds": 3 } ],
  "skill_scaling": { "skill": "evocation", "per_point": 0.004 },
  "visuals": "dynasty:vfx/firebolt", "sound": "dynasty:spell.firebolt"
}
```

**As built (M4)**: Firebolt, Frost Lance and Mend, in `rpg/spells.json`: school, mana, gesture, and a `bolt` or a `heal`. A cast is an act of the `Fighter` like a blow: it has a wind-up in which it can be broken, and leaves the left hand at the frame where the animation opens it. The server checks and pays; the client shows `SpellFx`. All light, frost and smoke is made of `Mote`s, drawn from one painted sheet (`tools/art/effects.py`), at most 400 for one spell.

**As built (M9)**: sixteen spells in five schools, and a wheel of eight places.

| School | Spells |
|---|---|
| Evocation | Firebolt, Frost Lance, Chain Lightning, Starfall |
| Restoration | Mend, Cleanse, Radiant Burst |
| Warding | Ward, Runic Trap, Mirror |
| Alteration | Stoneflesh, Leap, Earthshape |
| Conjuration | Bound Blade, Wolf Spirit, Raise Thrall |

- `rpg/spells.json` gives each spell a shape (`Spell.Shape`) and its numbers; `magic/Sorcery` has one branch for each shape. `Spell.cost` and `Spell.power` fold in skill and perks.
- What a spell leaves on somebody (a ward, a mirror, stone skin, laid bare, bleeding, called) is kept by `magic/Auras` and sent as `AuraState`; `client/fx/Halos` shows it, and the display draws a frame round the health bar and an emblem for each mark.
- **Lasting things clean up after themselves.** Runes and falling stars are `SpellSign` entities, a raised wall is made of `ConjuredStone`, which remembers when to crumble, replaces only air and plants, and drops nothing. A bound blade belongs to the hand that called it and is gone from any other.
- **Perks**: `rpg/perks.json`, twelve for each skill in six pairs. A pair opens once the one before it is complete; the first point spent on it is a choice, the second takes the other. `Sheet.boon` adds up what they give, `saga/Gifts` is where a fight asks for it.
- A perfect block throws a bolt back. A mirror does it without a block, and at whoever cast it.

- `SpellShape` and `SpellEffect` are registries; new spells are mostly data.
- Terrain-affecting effects (Earthshape) go through a `WorldEditGuard` that respects protected zones (settlement buildings, quest structures).
- Strategic magic (rituals) are `StrategicCommand`s with costs and durations.

---

### Mages who are not players (M10)

A role lists the `spells` it knows. `magic/Repertoire` decides when somebody throws one: at an enemy in plain sight, 4.5 to 30 blocks away, with a pause of two to four seconds; the great ones, who have other things to throw, take three times as long. `FightGoal` and `BattleGoal` keep a mage at a distance and still while a spell is shaped; closer than that they fight with their staff. In a battle bolts between soldiers do half their harm, like arrows, and mages hold them back when their group is told to hold its fire. Once the Lantern College lends out its mages (flag `college_open`), some stand among the archers of every host.

### Magic of a whole realm (M9)

**As built.** `strategy/magic/Arcana` has the rules, `strategy/rituals.json` the rituals, `saga/Rites` turns them into orders and news, and `holding/Beacons` lights the tower.

- **Aether** is kept by a house that is played, and by nobody else, so a world without a player runs as before. Each holding gives what the ley beneath it is worth (`ContinentMap.leyAt`), twice as much with a `mage_tower`, and the tower a little of its own. The jars of a house hold 40, and 60 more for each tower.
- **A mage tower** stands in a castle or town. Books, a lectern, a ley crystal and 18 blocks of height make one, whoever built it. A magister keeps it, and its owner lays enchantments there for aether instead of crystals.
- **Rituals** are `CrownCommand.Invoke`: a price in aether and influence, days in which the tower burns, and days in which it works. One is prepared at a time. A tower that falls takes the ritual with it. What a ritual gives are boons like those of a building or a law; a ward also stops plunder (`Warfare`). A curse falls on one region of a crown one is at war with, costs honour, and the cursed crown and all others remember it.
- **Laws on magic** are a fifth subject in `laws.json`. Under `witch_hunts` no magister of the realm opens the table, except in a tower of one's own.
- **To add a ritual**, write it into `rituals.json`, give it an emblem `rite_<id>`, its light in `Hues.of`, a cue `rite_<id>`, and its lines `dynasty.rite.<id>`, `.text` and `.held`.
- The crystal in the corner of the campaign map lays the ley over it (`LeyLayer`).
- A book pauses a game of one player. What an order in it changes is therefore sent with the answer (`Presence.answer`), not at the next look.

### Enchanting and work with one's own hands

**As built.** `data/dynasty/rpg/crafts.json` holds both; `Enchantment` and `Toil` in `dynasty-rpg` are the rules, `Crafts` the two workshops, `Enchanted` what is noted on a piece and `Gifts` what it does.

- **An enchantment** gives whoever holds or wears the piece *boons*, the same numbers a perk gives, times its power. Power is 1 at the skill it needs, grows by 1 with every 200 points beyond and by the perk Archenchanter. The piece keeps the power it was laid with. A piece holds one, or two with Written Twice; the oldest gives way.
- **It takes** a Masterwork (`Make`), the rank of a lord, ley crystals and a price in proportion to the piece's worth. Few markets ever see a crystal, so the magister sells what is missing out of a drawer, dearer than the market.
- **It only works where it belongs**: a sword in the left hand gives nothing.
- **A toil** is a piece of work at the anvil (Smithing) or at the table (Enchanting). Three of each kind a day. Services pay a wage; goods are bought and sold on the town's real market, and whoever owns the workshop keeps half of the gain unless that is the player.
- **To add an enchantment**, write it into `crafts.json`, give it an emblem in `tools/gen_icons.py` (`ENCHANTMENTS`), its light in `Hues.of`, and two lines in the language file. If it needs a new boon, `Gifts` is the place that acts on it.
- Whatever changes what a move costs must go through `Combatant.effort`, because the player's own game foretells its fighter with the same sum.

## 15. NPC Physical AI (P)

- DYNASTY humanoid entity base `HumanoidNpc` with: equipment, `CharacterSheet` reference, faction, combat brain.
- **Decision (M3)**: fighting is steered by DYNASTY's own `Brain` in `dynasty-combat`, which sees only what a person could see and may only do what a player may do. It keeps its distance, waits for openings, blocks and dodges after a human reaction time, and learns the rhythm of somebody who swings without pause. Because it is pure Java, thousands of duels run in a unit test. Minecraft goals carry it (`FightGoal`) and cover idling; Minecraft's own `Brain` stays the plan for daily schedules, when people get them.
- **Turns**: of a band, one attacks at a time, two from four fighters up; the others circle. Archers keep away and do not shoot through comrades.
- **Bands** (`Bands`, `BandLedger`): every hideout on the map gets a camp and four to six outlaws when a player comes near. A beaten camp stays empty for five days. Now and then two or three wait beside a road, away from settlements.
- **LOD**: units beyond 48 blocks from the player in battles run simplified AI (formation keeping, target selection every 20 ticks instead of every tick).
- Formation system: group target slots computed per formation type; units path to slots.

**Daily life (M4)**: `Folk` in `dynasty-terrain` gives every settlement its people, with a bed, a hearth and a place to work, decided by the seed. `Townsfolk` puts them into the world near the player and sends them where the hour says: work, market, inn, chapel, bed.

**The vault (M4)**: `VaultDirector` runs the Vault of the Drowned Bell: the sealed door, lamps that wake as somebody passes, runes that burst in a rhythm, the drowned, the Warden Below and the Drowned Prelate. Both fights announce every blow: a wave along the floor can be jumped, and the Prelate cannot be hurt until the braziers around them are out. What is done stays done and is saved.

---

## 16–17. Companions, Dialogue (G/C)

- Companion = Lord-like record with `CompanionData{approval, personalQuestState, likes, dislikes}`.
- Approval changes from `ApprovalTrigger` rules matched against gameplay events.

**As built (M4)**: one companion, Isolde Marrek, with a quest of her own, and up to four hired soldiers in two ranks. They follow, wait or attack on order, take wages every dawn and leave if they are not paid. A companion who falls is only down for a while; a soldier is dead. Dialogue is in `rpg/dialogue/*.json`: conditions (`needs`), effects (`do`), and greetings chosen by what has happened. All text goes through translation keys.

**As built (M5)**: four companions, each with a quest, likes and dislikes (`rpg/companions.json`): Isolde, Brannoc, Esmeray and Evander. An answer can carry a `mood` such as honesty or greed, and every companion who is there thinks better or worse of the player for it. One who is devoted fights with 15% more health; one who has had enough leaves. Thirty kinds of soldier, five for each of the six cultures (`rpg/troops.json`), rise in rank for coin once they have fought enough.

**As built (M10)**: twelve companions. Six more come from the six peoples, one each, and two with the mages: Maelis, Sigrun, Idris, Wren, Cassian, Dace, Ysolt and Decimus. Each belongs to a story of their people or their order and joins in the course of it. The Lantern College lends out its own mages: troops with an `order` are hired from that order (deed `enrol`), never from a settlement.

An answer can also be a gamble (`Gamble`): flattery, reason, honesty or threat, with the chance shown, which depends on the player's gifts and the lord's traits. Whoever was not convinced will not hear the same attempt again for 5 days. Lords ask for errands of their own (`Errands`), drawn from what ails their land.

An oath (`cue oath`) is played while the conversation is still open: the client's `Vow` keeps the words back for six seconds, lowers the eyes to those of somebody kneeling and tells `Spectacle` and `Curtain` when the blade touches and when the hall answers, at the same ticks as in the recording. A key or a click goes on at once.

`Audit` reads every conversation when the content is loaded and refuses it if a node cannot be reached or never ends, an answer leads nowhere, a condition can never be so, a deed is unknown, or more than seven answers can be open at once.

- Dialogue graphs: nodes `{speaker, text_key, conditions[], effects[], options[]}`; all text via translation keys (localisation-ready).

---

## 18. Quests (G)

```json
{
  "id": "dynasty:contract/clear_bandit_camp",
  "type": "radiant",
  "params": { "camp": "poi:bandit_camp[near:giver, max_dist:1500]", "giver": "lord" },
  "stages": [
    { "id": "travel", "objective": { "type": "reach", "target": "$camp" } },
    { "id": "clear", "objective": { "type": "kill_all", "group": "$camp.occupants" } },
    { "id": "return", "objective": { "type": "talk", "target": "$giver" } }
  ],
  "rewards": [ { "type": "gold", "amount": "200 + 50*tier" }, { "type": "relation", "target": "$giver", "amount": 5 } ],
  "fail": [ { "type": "timeout_days", "days": 14 } ]
}
```

**As built (M4)**: `rpg/quests.json`. A stage has goals, a goal waits for an event such as `take:journal` or `slay:prelate` and says where the compass points. `band/Thieves`, `band/Raid`, `stage/Sparring` and `vault/Stones` put the people of the first stories where they belong while somebody is near and needs them, take them away again, and send the events. Stages are saved by their id, so new ones can be put between old ones. Contracts are drawn from the simulation, see below.

**As built (M10)**: 32 quests. `rpg/scenes.json` says what a story needs of the world, without code: `places` (a spot indoors in a settlement of a people, open ground near one, or a delve of a kind), `parts` (who stands there or what lies there, and when) and `fights` (waves, who fights beside the player, what is said). `stage/Scenery` finds each place once per campaign, remembers it as a mark and finds another if it is lost; `Sets` builds what stands in the open; `Raid` runs the fights and `Duellist` the duels that end on a knee. Texts name a place by its id in braces. `vault/Crown` places the parts of the crown, and `band/Rifts` runs the crisis of the last act.

- Quest engine subscribes to events; objectives are pluggable `ObjectiveType`s.
- Quest state persisted per instance; quest definitions are versioned so in-progress quests survive content updates (stage ids are stable keys).

### Work from notice boards

`Board` hangs up four notices of four different kinds in every settlement and changes them every three days. A board goes through all kinds that suit the place, in an order of its own, before one comes back. Towns have no wolves and no raiders, castles have nobody who needs herbs or a night's watch. Every notice tells a `Tale` (`rpg/work.json`), and a board goes through all tales of a kind before one is told again. Foes and pay grow with the reader's rank.

| Kind | What to do | What makes it different |
|---|---|---|
| `CLEAR` | Drive outlaws from a hideout | The band is one of the simulation's |
| `DELIVER` | Buy goods, bring them somewhere | Asks for what is dear there |
| `ESCORT` | Bring somebody somewhere | Two of the tales have robbers lying in wait on the road, once |
| `BOUNTY` | Find an outlaw and win the fight | They kneel; bring them in, take their silver or let them go |
| `HUNT` | Kill a pack of wolves | In one tale the last is a huge grey one |
| `SEARCH` | Find something lost | The compass only knows roughly where; it can be kept instead, for coin |
| `LETTER` | Hand a letter to one person by name | Half as much again until the day after it was taken; paid on the spot |
| `FORAGE` | Gather herbs, mushrooms, flowers or honeycomb | No fighting |
| `RESCUE` | Beat the guards, cut a prisoner loose, walk them home | The prisoner can die on the way |
| `WATCH` | Be in the settlement after dark | The paymaster lets one rest until then; whoever leaves has to try again the next night |

`work/Worksites` puts all of this into the world for the player who took the work, wakes it within 84 blocks and takes it away beyond 140, or when the work is over and nobody looks. The band remembers who has fallen; nothing but the contract itself is saved. `Counters.step` always names the one next thing to do; the notice, the journal and the tracker on the screen all show it.

A new tale is an entry in `work.json`. `SEARCH` and `LETTER` also need a greeting in `dialogue/found.json` or `letter.json`, and the content check says so if it is missing.

### Keeping track

`Chronicle` is the part of a saga that remembers: places visited, feats that are counted (`Feat`), and stashes. It is saved with the saga; sagas from before it start with an empty one.

- **Stashes.** `Belongings` compares a chest, barrel or shulker box when it is opened and when it is closed. What the player adds is theirs, what they take they take from their own first, and nobody owns more than there is (`Stash.settle`). So a chest with somebody else's things in it never appears by being looked into. In the wilds, away from settlements, ruins, outlaw camps and the vault, everything in a chest is the player's. A stash is forgotten when it is empty, or when its chest is gone the next time its chunk is loaded. What other people or hoppers change shows when the player closes the chest again.
- **Places** are the settlements that still stand, the outlaw camps and the vault: wherever the game greets the player by name.
- **Progress** (`Progress.all`) is worked out from the saga whenever it is shown and never saved.

---

## 19. Construction (G/P)

- **Blueprint**: structure template + metadata `{function, culture, tier, footprint, required_tags, material_list}`.
- **Placement**: client ghost preview → `PlaceBlueprintIntent` → server validates footprint, ownership, materials.
- **Build job**: ordered block list (foundation → walls → roof → interior), builders claim batches, place N blocks/second per builder, consume stockpile.
- **Validation**: `BuildingValidator` per function checks required blocks/volume; re-run on block change in the footprint (debounced 2 s).
- **Manual registration**: the player marks two corners → validator → `HoldingCommand.Register`.

**As built (M7)**: rules in `strategy/holding` with `holdings.json` and `matters.json`, blocks in `mod/holding`.

- An `Estate` holds what the player has changed about a place: buildings, stores, policies, garrison, governor, the matter that waits for an answer, and what has happened. Every change is a `HoldingCommand`. What it all adds up to is one `Boons`, which the daily economy reads.
- `Draft` is a template turned and dressed like the houses around it. `Plots` says whether there is room (own land, no house, road or water, ground not too steep), and the client draws the plan as a see-through building that is blue where it may stand and red where not.
- `Builders` lay the blocks in the pace of the campaign clock, so a building goes on growing while its lord is elsewhere and catches up when somebody comes near. Up to three of the crew are seen at work.
- Goods come from the stores first; what they lack is bought at the market price. 16 logs or 64 planks make one timber, 32 stones one stone. `HoldingGameTests` checks that no building yields more than it cost.
- `Survey` counts what a building needs inside its box: beds, an anvil, blocks under a roof, and so on. `Inspector` looks again two seconds after a block changed. A building that lacks something changes nothing until it is whole.
- A lord gets a castle or a town from their crown (`Fiefs.seat`). For a castle the crown pays a ward fee and the wages of the garrison, because a castle earns too little to feed one.
- A governor is a companion or a lord who thinks well of the player. They carry out orders from afar and answer matters that waited for three days.

---

## 20–21. Field Battles & Sieges (G/P)

- Battle instance: participants, deployment zones, reinforcement queues, battle-end conditions (rout/annihilation/retreat), write-back.
- Battle area: chosen around the encounter location, flattened check for suitability; if unsuitable, shift along road.
- Siege: castle template has `SiegeMarkers` (gate, breach segments, ladder points, keep). Ram targets gate; breach segments switch to "damaged" template states.

**As built (M8)**, from the map down to the stones:
- `Sieges` (strategy): a `Siege` starts with tents, then ladders, a ram, a tower and at last trebuchets, which bring one stretch of the wall down. Those inside eat what they have stored. The marshal storms between 7 and 14 o'clock once the odds are good or nothing is left to wait for, and hunger opens the gate otherwise. The owner's host may come to the rescue. `Scars` remember a broken gate or a hole in the wall until the owner has paid the masons.
- `Curtain` (terrain) finds the side of a place from which it is stormed: its gate and the straight walls beside it, measured on the very plan the place was built from. No castle or town needs markers.
- `Works` (combat) are the walls, the gate, the breach and the engines of a `Field`. There are two ways through a wall, a broken gate and a breach, and two over it, ladders and a tower. Engines are pushed by soldiers and stand still without them; ladders can be thrown down; whoever is on the wall and whoever is below cannot touch each other, but arrows find their way both ways. `Meadow` fights assaults without the game, and that is where the worth of a wall in the resolver comes from: 1.25 for a castle, 1.18 for a town, 0.7 of that where the wall has come down.
- `Leaguer`, `Masonry` and `Engines` (mod) show it: a gate that stays shut to the enemy, trebuchets that take turns, a wall that falls layer by layer with its rubble, and masons who put back every block. `Masonry` compares the world with the plan and stores nothing, so an interrupted siege cannot leave a wrong wall behind. Townspeople stay indoors, and guards leave the fighting to the garrison.
- Soldiers climb with a clip of their own.

---

## 22–23. UI Toolkit & Campaign Map (C)

- Retained-mode widget tree: `Panel`, `Label`, `Button`, `List`, `Tabs`, `Tooltip`, `ProgressBar`, `Portrait`, `MapView`. Themeable 9-slice skins. Layout: simple flex rows/columns.
- Campaign map: pre-rendered paper-style raster of the continent (generated once per campaign on the client from `ContinentMap` view, cached to disk) + vector overlays (borders, parties, markers) drawn each frame.

---

**As built (M4)**: everything is drawn by `Skin`: parchment, dark oak, iron and wax, with hand-drawn titles over Minecraft's own letters (Cinzel and Alegreya until the styles were blended before M7). Minecraft's own menus, hotbar, inventory and loading screens are redrawn in the same materials (`tools/gen_vanilla_ui.py`).

### Sound

`Score` chooses the music by place, people, hour, danger and boss, and fades between pieces: each of the six peoples has a tune of its own for its towns, castles have one, and so does a battle from the moment its lines form. Beds of air lie under it: day, night, town, vault, and in the wild the one that belongs to the land (shore, heights, woods, sands, marsh). A bed changes only after two and a half seconds in the new land, so that a border does not make it flutter. Every sound is built from real recordings by `tools/art/recordings.py`, and the music is played on sampled instruments by `tools/art/music.py`; origins are in `art-src/audio/SOURCES.md`. Music lies at -18 LUFS. Men and women have voices of their own (`DynastySounds.Voice`).

### Settings (M11)

`SettingsScreen` has three pages: comfort, reading and speed. What can be chosen is listed in `Pref`, and `Prefs` keeps it on the player's machine, for all campaigns. Effects ask for it where they are made: shake, flashes, held or pressed wheels, size of speech, how long news stay, hints, ground behind words, colours that do not rest on red and green. Conversations, news and hints go to Minecraft's narrator when that is switched on.

Speed: the player names a frame rate, and `Governor` takes away splendour one step at a time when pictures come too slowly for two seconds, and gives it back for a trial after some time without trouble. After a trial that failed it waits twice as long, so that nothing goes up and down for ever. "Measure the frame rate" (`Stopwatch`) times every frame for a minute and writes `dynasty-pace.txt`.

### Languages (M11)

Everything the game says is in `lang/en_us.json`, with gaps for names and numbers. [TRANSLATING.md](TRANSLATING.md) tells how to make another language; `LanguageTest` holds the files together.

---

## 24. Persistence (D)

- Each state-owning system implements `PersistentSection<T>{id, schemaVersion, codec, snapshot(), restore(T)}`.
- `SaveCoordinator` collects sections at a tick boundary, hands off to IO thread.
- See TECHNICAL_ARCHITECTURE.md §6 for guarantees.

---

## 25. Content Loading

- Content lives in `data/dynasty/<type>/*.json` within the mod's datapack (reloadable via `/reload` in dev).
- Every content type has a codec and a validator; cross-reference checking (e.g. a troop upgrade points to an existing troop) in a final link phase.
- `./gradlew validateContent` runs the same pipeline headless in CI.
