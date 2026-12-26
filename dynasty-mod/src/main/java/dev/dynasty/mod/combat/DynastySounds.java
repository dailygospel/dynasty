package dev.dynasty.mod.combat;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.entity.Guise;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;

/** Every sound of the game. Made from recordings by {@code tools/art/recordings.py}. */
public final class DynastySounds {
    private static final Map<String, SoundEvent> SPELLS = new HashMap<>();

    /** A light blade through the air. */
    public static final SoundEvent SWING = sound("combat.swing");
    /** A heavy one. */
    public static final SoundEvent SWING_HEAVY = sound("combat.swing_heavy");
    /** A blade in flesh and cloth. */
    public static final SoundEvent HIT = sound("combat.hit");
    /** The same, but worse. */
    public static final SoundEvent HIT_HEAVY = sound("combat.hit_heavy");
    /** A blow on somebody in mail or plate. */
    public static final SoundEvent HIT_MAIL = sound("combat.hit_mail");
    /** Somebody goes down for good. */
    public static final SoundEvent FALL = sound("combat.fall");
    /** A blade leaves its sheath. */
    public static final SoundEvent DRAW = sound("combat.draw");
    /** A blade is put away. */
    public static final SoundEvent SHEATHE = sound("combat.sheathe");
    /** A blow on a wooden shield. */
    public static final SoundEvent BLOCK_WOOD = sound("combat.block_wood");
    /** Steel on steel. */
    public static final SoundEvent BLOCK_STEEL = sound("combat.block_steel");
    /** A blow turned at the last moment. */
    public static final SoundEvent PERFECT = sound("combat.perfect");
    /** A guard beaten down. */
    public static final SoundEvent GUARD_BREAK = sound("combat.guard_break");
    /** Steel on stone or timber. */
    public static final SoundEvent WALL = sound("combat.wall");
    /** A heavy attack is ready. */
    public static final SoundEvent WARNING = sound("combat.warning");
    /** A dash. */
    public static final SoundEvent DODGE = sound("combat.dodge");
    /** Out of breath. */
    public static final SoundEvent EXHAUSTED = sound("combat.exhausted");
    /** A bow being drawn. */
    public static final SoundEvent BOW_DRAW = sound("combat.bow_draw");
    /** A bow string let go. */
    public static final SoundEvent BOW_LOOSE = sound("combat.bow_loose");
    /** An arrow in wood or earth. */
    public static final SoundEvent ARROW_HIT = sound("combat.arrow_hit");

    /** A spell that finds no mana. */
    public static final SoundEvent FIZZLE = sound("magic.fizzle");
    /** The bell under the ground. */
    public static final SoundEvent TOLL = sound("vault.toll");
    /** The same bell, very far away. */
    public static final SoundEvent TOLL_FAR = sound("vault.toll_far");
    /** A ring of force running along the ground. */
    public static final SoundEvent WAVE = sound("vault.wave");
    /** Lights waking up, one after the other. */
    public static final SoundEvent WAKE = sound("vault.wake");
    /** A great seal turning and opening. */
    public static final SoundEvent SEAL = sound("vault.seal");
    /** Bars falling into place. */
    public static final SoundEvent GATE_SHUT = sound("vault.gate_shut");
    /** Bars drawn up. */
    public static final SoundEvent GATE_OPEN = sound("vault.gate_open");
    /** A rune about to strike. */
    public static final SoundEvent RUNE = sound("vault.rune");
    /** A rune striking. */
    public static final SoundEvent RUNE_BURST = sound("vault.rune_burst");
    /** A ward taking a blow. */
    public static final SoundEvent WARD = sound("vault.ward");
    /** A ward bursting. */
    public static final SoundEvent WARD_BREAK = sound("vault.ward_break");
    /** The drowned rising. */
    public static final SoundEvent RISE = sound("vault.rise");
    /** The drowned, breathing. */
    public static final SoundEvent DROWNED = sound("vault.drowned");
    /** The drowned, falling apart. */
    public static final SoundEvent DROWNED_DEATH = sound("vault.drowned_death");
    /** The crown shard, humming. */
    public static final SoundEvent SHARD = sound("vault.shard");
    /** Stone and tile breaking under a great weight. */
    public static final SoundEvent SLAM = sound("vault.slam");
    /** A strongbox opening. */
    public static final SoundEvent STRONGBOX = sound("item.strongbox");
    /** Coin changing hands. */
    public static final SoundEvent COIN = sound("item.coin");
    /** Drinking a tonic. */
    public static final SoundEvent DRINK = sound("item.drink");
    /** Pages. */
    public static final SoundEvent PAGE = sound("item.page");
    /** Something was chosen. */
    public static final SoundEvent UI_CLICK = sound("ui.click");
    /** Something is pointed at. */
    public static final SoundEvent UI_TICK = sound("ui.tick");
    /** The wheel of spells opens. */
    public static final SoundEvent UI_WHEEL = sound("ui.wheel");
    /** It cannot be done. */
    public static final SoundEvent UI_REFUSE = sound("ui.refuse");
    /** A campaign begins. */
    public static final SoundEvent UI_BEGIN = sound("ui.begin");
    /** A story begins or goes on. */
    public static final SoundEvent UI_QUEST = sound("ui.quest");
    /** Something was brought to an end. */
    public static final SoundEvent UI_DONE = sound("ui.done");
    /** The player has grown. */
    public static final SoundEvent UI_LEVEL = sound("ui.level");
    /** A place is reached. */
    public static final SoundEvent UI_PLACE = sound("ui.place");
    /** A spell was learnt. */
    public static final SoundEvent UI_SPELL = sound("ui.spell");
    /** Something was lost. */
    public static final SoundEvent UI_LOST = sound("ui.lost");
    /** A small piece of news. */
    public static final SoundEvent UI_NOTE = sound("ui.note");
    /** An oath is sworn. */
    public static final SoundEvent OATH = sound("ui.oath");
    /** Somebody puts on a crown of their own. */
    public static final SoundEvent CROWN = sound("ui.crown");
    /** Two houses become one. */
    public static final SoundEvent WEDDING = sound("ui.wedding");
    /** Magisters begin a ritual, or have finished one. */
    public static final SoundEvent RITE = sound("ui.rite");
    /** A mage tower at work. */
    public static final SoundEvent BEACON = sound("magic.beacon");
    /** Somebody was convinced. */
    public static final SoundEvent UI_WON = sound("ui.won");
    /** Somebody was not. */
    public static final SoundEvent UI_UNMOVED = sound("ui.unmoved");
    /** A friend thinks better of one. */
    public static final SoundEvent UI_WARM = sound("ui.warm");
    /** A friend thinks worse of one. */
    public static final SoundEvent UI_COLD = sound("ui.cold");
    /** An enchantment is laid. */
    public static final SoundEvent INSCRIBE = sound("magic.inscribe");
    /** What a weapon is enchanted with flares up. */
    public static final SoundEvent BRAND_FIRE = sound("magic.brand.fire");
    /** The same, in frost. */
    public static final SoundEvent BRAND_FROST = sound("magic.brand.frost");
    /** The same, in lightning. */
    public static final SoundEvent BRAND_STORM = sound("magic.brand.storm");
    /** The same, for whatever only shines. */
    public static final SoundEvent BRAND_LIGHT = sound("magic.brand.light");
    /** A smith's hammer comes down. */
    public static final SoundEvent HAMMER = sound("life.hammer");
    /** A hoe bites. */
    public static final SoundEvent HOE = sound("life.hoe");
    /** A broom draws. */
    public static final SoundEvent BROOM = sound("life.broom");

    /** Hooves on grass, at a walk or a trot. */
    public static final SoundEvent HOOVES_WALK = sound("horse.walk");
    /** Hooves on stone. */
    public static final SoundEvent HOOVES_STONE = sound("horse.stone");
    /** Hooves at a gallop. */
    public static final SoundEvent HOOVES_GALLOP = sound("horse.gallop");
    /** Leather and buckles, as somebody gets into the saddle. */
    public static final SoundEvent SADDLE = sound("horse.saddle");
    /** Two fingers and a lot of breath. */
    public static final SoundEvent WHISTLE = sound("horse.whistle");
    /** A horse blowing through its nose. */
    public static final SoundEvent HORSE_SNORT = sound("horse.snort");
    /** A horse that has nothing to do. */
    public static final SoundEvent HORSE_IDLE = sound("horse.idle");
    /** A horse in pain. */
    public static final SoundEvent HORSE_HURT = sound("horse.hurt");
    /** A horse goes down. */
    public static final SoundEvent HORSE_DEATH = sound("horse.death");
    /** A lance strikes home and breaks. */
    public static final SoundEvent LANCE = sound("war.lance");
    /** Somebody is ridden down. */
    public static final SoundEvent TRAMPLE = sound("war.trample");
    /** The horns that begin a battle. */
    public static final SoundEvent HORN_CHARGE = sound("war.horn_charge");
    /** The horns that bring up a reserve. */
    public static final SoundEvent HORN_RESERVE = sound("war.horn_reserve");
    /** The horn of a host that is beaten. */
    public static final SoundEvent HORN_RETREAT = sound("war.horn_retreat");
    /** A player's own horn. */
    public static final SoundEvent HORN_SHORT = sound("war.horn_short");
    /** Everybody who has won, at once. */
    public static final SoundEvent VICTORY = sound("war.victory");
    /** Many arrows leaving at once. */
    public static final SoundEvent VOLLEY = sound("war.volley");
    /** A line of soldiers that begins to run. */
    public static final SoundEvent ROAR = sound("war.roar");
    /** A battle beyond the next hill. */
    public static final SoundEvent DIN = sound("war.din");
    /** A ram meets a gate. */
    public static final SoundEvent SIEGE_RAM = sound("war.ram");
    /** A gate gives way. */
    public static final SoundEvent SIEGE_GATE = sound("war.gate");
    /** Something heavy is pushed along on wheels of solid wood. */
    public static final SoundEvent SIEGE_ROLL = sound("war.roll");
    /** A ladder meets a wall. */
    public static final SoundEvent SIEGE_LADDER = sound("war.ladder");
    /** A ladder is pushed over. */
    public static final SoundEvent SIEGE_TOPPLE = sound("war.topple");
    /** The bridge of a siege tower comes down. */
    public static final SoundEvent SIEGE_BRIDGE = sound("war.bridge");
    /** A stone dropped from a wall. */
    public static final SoundEvent SIEGE_STONE = sound("war.stone");
    /** A trebuchet lets go. */
    public static final SoundEvent TREBUCHET = sound("war.trebuchet");
    /** Its stone meets a wall. */
    public static final SoundEvent IMPACT = sound("war.impact");
    /** A stretch of wall comes down. */
    public static final SoundEvent COLLAPSE = sound("war.collapse");

    /** What a throat can do. Men and women have voices of their own. */
    public enum Voice {
        /** A cry of pain. */
        HURT,
        /** A last breath. */
        DEATH,
        /** A battle cry. */
        CRY,
        /** Strain, as a heavy blow is swung. */
        EFFORT,
        /** Speech without words. */
        MURMUR;

        private final SoundEvent man = sound("voice." + name().toLowerCase(Locale.ROOT));
        private final SoundEvent woman = sound("voice." + name().toLowerCase(Locale.ROOT) + "_woman");

        /**
         * @param who anybody
         * @return the sound of them doing it
         */
        public SoundEvent of(Entity who) {
            boolean female = who instanceof HumanoidNpc npc ? npc.isWoman() : Guise.isWoman(who);
            return female ? woman : man;
        }
    }

    private DynastySounds() {
    }

    /**
     * @param spell spell id
     * @return the sound of it being gathered
     */
    public static SoundEvent gather(String spell) {
        return SPELLS.computeIfAbsent("magic.gather." + kind(spell), DynastySounds::known);
    }

    /**
     * @param spell spell id
     * @return the sound of it leaving the hand
     */
    public static SoundEvent cast(String spell) {
        return SPELLS.computeIfAbsent("magic.cast." + kind(spell), DynastySounds::known);
    }

    /**
     * @param spell spell id
     * @return the sound of it striking
     */
    public static SoundEvent impact(String spell) {
        return SPELLS.computeIfAbsent("magic.impact." + kind(spell), DynastySounds::known);
    }

    private static String kind(String spell) {
        return switch (spell) {
            case "firebolt" -> "fire";
            case "frost_lance" -> "frost";
            case "mend", "cleanse", "radiant_burst" -> "light";
            case "chain_lightning" -> "storm";
            case "starfall" -> "star";
            case "ward", "runic_trap", "mirror" -> "ward";
            case "stoneflesh", "leap", "earthshape" -> "stone";
            case "bound_blade", "wolf_spirit", "thrall" -> "call";
            default -> "bell";
        };
    }

    private static SoundEvent known(String name) {
        return BuiltInRegistries.SOUND_EVENT.getValue(DynastyMod.id(name));
    }

    /** Forces class init. */
    public static void register() {
        Voice.values();
        for (String air : List.of("day", "night", "town", "vault", "shore", "heights", "woods", "sands", "marsh")) {
            sound("air." + air);
        }
        for (String piece : List.of("title", "road", "fields", "hearth", "night", "vault", "battle", "prelate", "war", "court", "vaelmark", "sarith", "druhmar", "grael", "celestine")) {
            sound("music." + piece);
        }
        for (String kind : List.of("fire", "frost", "light", "bell", "storm", "star", "ward", "stone", "call")) {
            sound("magic.gather." + kind);
            sound("magic.cast." + kind);
            sound("magic.impact." + kind);
        }
    }

    private static SoundEvent sound(String name) {
        var id = DynastyMod.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }
}
