package dev.dynasty.rpg.character;

/** What a perk can change. The amounts are shares, so 0.3 means thirty percent, unless said otherwise. */
public enum Boon {
    /** More harm with the blow after a perfect block. */
    RIPOSTE,
    /** Less stamina for strikes that follow another. */
    FLOW,
    /** More strain on guards. */
    SUNDER,
    /** More harm with heavy blows. */
    HEADLONG,
    /** Less stamina lost when a blow is blocked. */
    BULWARK,
    /** Stamina points regained by a perfect block, on top of the usual. */
    REBOUND,
    /** Arrows stray less. */
    STEADY,
    /** The bow is drawn faster. */
    SWIFT_DRAW,
    /** Fire burns longer. */
    KINDLING,
    /** More harm by frost to those already chilled. */
    SHATTER,
    /** Stamina points restored by healing. */
    SECOND_WIND,
    /** Companions nearby are healed by this share. */
    COMMUNION,

    // What follows counts only for the skill it was learnt with, unless it says otherwise.

    /** More harm with the weapons, or more power in the spells, of the skill. */
    MASTERY,
    /** Less stamina for the strikes, or less mana for the spells, of the skill. */
    THRIFT,
    /** Points of harm that a wound goes on to do. */
    BLEED,
    /** More harm to a lone enemy. */
    DUEL,
    /** More harm for every further enemy around. */
    CROWD,
    /** More harm to whoever is unhurt. */
    OPENER,
    /** More harm to whoever is nearly beaten. */
    EXECUTE,
    /** More harm just after a dash. */
    ONSLAUGHT,
    /** Stamina points regained by every hit. */
    VIGOUR,
    /** Points of health regained when an enemy falls. */
    HARVEST,
    /** Stamina points regained when an enemy falls. */
    GUSTO,
    /** Blows batter more. */
    IMPACT,
    /** Whoever is hit takes this much more harm from everybody for a while. */
    EXPOSE,
    /** Heavy blows shake the ground: share of their harm to everybody around. */
    QUAKE,
    /** Less harm taken, whatever is in hand. */
    HARDY,
    /** Points of harm to whoever strikes the guard, or the stone skin. */
    THORNS,
    /** The company nearby takes less harm. */
    SHELTER,
    /** Less harm taken by somebody who is nearly beaten. */
    LAST_STAND,
    /** Blocks around a perfect block in which enemies stagger. */
    CLAMOUR,
    /** Points of health regained by a perfect block. */
    GUARDIAN,
    /** Points of health somebody is left with by a blow that should have killed them, once in a while. */
    DEFIANCE,
    /** More harm with arrows from far away. */
    LONGSHOT,
    /** More harm with arrows from close by. */
    POINT_BLANK,
    /** Seconds an arrow slows. */
    PIN,
    /** Chance that an arrow is not used up. */
    FRUGAL,
    /** Chance that a second arrow follows the first. */
    TWIN,
    /** Spells reach further. */
    REACH,
    /** Spells last longer. */
    LASTING,
    /** Further bodies that lightning leaps to. */
    CONDUCT,
    /** Points of mana regained when an enemy falls to a spell. */
    SIPHON,
    /** Points of mana regained for every body that a spell hits. */
    LEECH,
    /** Cold slows for longer. */
    CHILLING,
    /** Every fifth spell costs nothing and is this much stronger. */
    CRESCENDO,
    /** Healing goes on for a while, by this share. */
    AFTERGLOW,
    /** Share of the healing nobody needed that becomes a ward. */
    OVERFLOW,
    /** Wounds close this much faster out of danger. */
    GRACE,
    /** Healing is this much stronger for somebody who is nearly beaten. */
    DESPERATION,
    /** Points of harm to everybody around when a ward breaks. */
    BACKLASH,
    /** Further runes on the ground, or further beasts at one's side. */
    MORE,
    /** Share of a ward that the company nearby receives too. */
    CIRCLE,
    /** Share of what a ward takes that becomes mana. */
    ABSORB,
    /** Less harm taken while a ward holds. */
    SANCTUARY,
    /** No fall hurts. */
    FEATHER,
    /** Points of harm to everybody around where a leap ends. */
    SHOCK,
    /** More harm with every blow while the skin is stone. */
    STONE_FISTS,
    /** Faster on foot under one's own spells. */
    FLEET,
    /** A second leap soon after the first costs nothing. */
    SPRING,
    /** Points of mana regained by every hit with a bound blade. */
    SOUL,
    /** Share of the harm by a bound blade that heals its bearer. */
    DRAIN,
    /** Points of harm to everybody around when something that was called goes back. */
    PARTING,

    // At the anvil and at the enchanter's table.

    /** Pieces of metal, or crystals, that a piece of work takes less, though it always takes one. */
    SPARING,
    /** The work costs this much less. */
    BARGAIN,
    /** Further pieces of work a day. */
    HOURS,
    /** Chance that a piece of work brings twice the pay. */
    YIELD,
    /** Ranks that a smith gives somebody on credit. */
    TRUST,
    /** More harm with weapons of Fine make or better. */
    TEMPER,
    /** Armour weighs less. */
    LIGHT,
    /** Enchantments become stronger. */
    POTENCY,
    /** Further enchantments that a piece can hold. */
    TWOFOLD,
    /** Mana returns faster. */
    FOUNT,
    /** Every spell costs less mana. */
    CLARITY,

    // What only enchanted gear gives.

    /** Points of fire that every hit adds. */
    EMBER,
    /** Points of frost that every hit adds, along with cold that slows. */
    RIME,
    /** Share of the harm of a hit that leaps on to others. */
    STORM,
    /** Share of the harm of a hit that heals whoever dealt it. */
    THIRST,
    /** Points of mana regained by every hit. */
    INSIGHT,
    /** Points of a ward that a perfect block raises. */
    AEGIS,
    /** Points of a ward that comes by itself out of danger. */
    RENEWAL,
    /** Faster on foot. */
    STRIDE
}
