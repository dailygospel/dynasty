package dev.dynasty.mod.combat;

import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.Gear;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.DynastyMod;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Consumables;

/** Weapons and shields, one item per entry in the combat data; armour, a suit and a helmet per kind; and what stories and smiths need. */
public final class DynastyItems {
    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    /** Makes a thing edible; what it does is up to the meal. */
    private static final FoodProperties BITE = new FoodProperties.Builder().alwaysEdible().build();
    /** What the bow shoots. */
    public static final Item ARROW = item("hunting_arrow", Item::new, 64);

    /** One half of the great seal. */
    public static final Item SEAL_HALF = item("seal_half", Item::new, 2);
    /** A splinter of the Crown of Ley. */
    public static final Item CROWN_SHARD = item("crown_shard", Item::new, 1);
    /** The open hand that the Fourth Cohort carried before it, and what false pennies are struck with. */
    public static final Item BRONZE_HAND = item("bronze_hand", Item::new, 1);
    public static final Item COIN_DIE = item("coin_die", Item::new, 1);
    /** The Crown of Ley, whole again. It is only ever seen lying there. */
    public static final Item CROWN_OF_LEY = item("crown_of_ley", Item::new, 1);
    /** The sexton's journal; it is only ever seen lying there. */
    public static final Item JOURNAL = item("journal", Item::new, 1);
    /** A bitter draught that closes wounds and clears the head. */
    public static final Item TONIC = item("tonic", TonicItem::new, 8);

    /** Everybody is given one when they set out. */
    public static final Item STAR_CLOCK = item("star_clock", StarClockItem::new, 1);

    /** Good steel from any forge. */
    public static final Item STEEL = item("steel_billet", Item::new, 16);
    /** Steel of the old Imperium, which nobody can make any more. */
    public static final Item IMPERIAL_STEEL = item("imperial_steel", Item::new, 16);
    /** A penny. Coins turn into money as soon as somebody pockets them. */
    public static final Item PENNY = item("penny", Item::new, 99);
    /** A hundred of them, in silver, with a crown on it. */
    public static final Item CROWN_COIN = item("crown_coin", Item::new, 99);
    /** Somebody's ring. Merchants buy silver and ask few questions. */
    public static final Item SILVER_RING = item("silver_ring", Item::new, 16);
    /** Somebody's best cup. */
    public static final Item SILVER_CUP = item("silver_cup", Item::new, 16);
    /** What stood on somebody's altar. */
    public static final Item CANDLESTICK = item("candlestick", Item::new, 16);
    /** Whatever was in the larder yesterday, hot. */
    public static final Item STEW = item("stew", p -> new Item(p.food(BITE)), 8);
    /** Venison under a crust. */
    public static final Item GAME_PIE = item("game_pie", p -> new Item(p.food(BITE)), 8);
    /** What a lord eats on a good day. It takes a while. */
    public static final Item FEAST_PLATTER = item("feast_platter", p -> new Item(p.food(BITE, Consumables.defaultFood().consumeSeconds(3).build())), 4);

    private DynastyItems() {
    }

    /** Registers everything. */
    public static void register() {
        Make.register();
        Enchanted.register();
        BoundBlade.register();
        CombatContent content = Combat.content();
        content.weapons().forEach((id, w) -> {
            if (w.type() != WeaponClass.UNARMED) {
                item(id, p -> new WeaponItem(p, w), 1);
            }
        });
        content.shields().forEach((id, g) -> item(id, p -> new ShieldItem(p, g), 1));
        for (String kind : Gear.KINDS) {
            item(kind + "_armour", p -> new ArmourItem(p, kind, false), 1);
            item(kind + "_helmet", p -> new ArmourItem(p, kind, true), 1);
        }
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(tab -> ITEMS.values().forEach(tab::accept));
    }

    /**
     * @param id name in the combat data
     * @return the item
     * @throws IllegalArgumentException if there is none
     */
    public static Item get(String id) {
        Item i = ITEMS.get(id);
        if (i == null) {
            throw new IllegalArgumentException("No item for '" + id + "'");
        }
        return i;
    }

    private static Item item(String name, Function<Item.Properties, Item> factory, int stack) {
        Identifier id = DynastyMod.id(name);
        Item i = Registry.register(BuiltInRegistries.ITEM, id,
                factory.apply(new Item.Properties().stacksTo(stack).setId(ResourceKey.create(Registries.ITEM, id))));
        ITEMS.put(name, i);
        return i;
    }
}
