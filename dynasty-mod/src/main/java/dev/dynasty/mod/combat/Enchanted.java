package dev.dynasty.mod.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.net.Line;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.work.Enchantment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Magic that was worked into a piece of gear. Like its make it is noted on the piece itself; what it does is in {@code data/dynasty/rpg/crafts.json}. */
public final class Enchanted {
    /**
     * One enchantment on one piece.
     *
     * @param id which
     * @param power how many times as strong as at its plainest
     */
    public record Mark(String id, float power) {
        private static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("id").forGetter(Mark::id),
                Codec.floatRange(0, 100).fieldOf("power").forGetter(Mark::power)).apply(i, Mark::new));

        /** @return the enchantment; null if there is none of that name any more */
        public Enchantment enchantment() {
            return Campaign.rules().enchantments().get(id);
        }
    }

    private static final DataComponentType<List<Mark>> MARKS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, DynastyMod.id("enchantments"),
            DataComponentType.<List<Mark>>builder().persistent(Mark.CODEC.listOf())
                    .networkSynchronized(StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Mark::id, ByteBufCodecs.FLOAT, Mark::power, Mark::new).apply(ByteBufCodecs.list())).build());
    private static final EquipmentSlot[] WORN = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    private Enchanted() {
    }

    /** Makes the game aware of it. */
    public static void register() {
        DynastyMod.LOG.debug("Enchantments are kept as {}", BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(MARKS));
    }

    /**
     * @param stack anything
     * @return what was worked into it, the oldest first
     */
    public static List<Mark> of(ItemStack stack) {
        return stack.getOrDefault(MARKS, List.<Mark>of()).stream().filter(m -> m.enchantment() != null).toList();
    }

    /**
     * @param stack anything
     * @return where on somebody it would be enchanted for; null if it cannot be
     */
    public static Enchantment.Place place(ItemStack stack) {
        return switch (stack.getItem()) {
            case WeaponItem w when !BoundBlade.is(stack) -> Enchantment.Place.WEAPON;
            case ShieldItem s -> Enchantment.Place.SHIELD;
            case ArmourItem a -> a.isHelmet() ? Enchantment.Place.HELMET : Enchantment.Place.SUIT;
            default -> null;
        };
    }

    /**
     * Works an enchantment into a piece. The same one is laid anew; if there is no room left, the oldest gives way.
     *
     * @param stack a piece of gear, which is changed
     * @param id which enchantment
     * @param power how strong
     * @param room how many it can hold
     */
    public static void lay(ItemStack stack, String id, double power, int room) {
        List<Mark> marks = new ArrayList<>(of(stack));
        marks.removeIf(m -> m.id().equals(id));
        while (marks.size() >= Math.max(1, room)) {
            marks.removeFirst();
        }
        marks.add(new Mark(id, (float) power));
        stack.set(MARKS, List.copyOf(marks));
    }

    /**
     * @param who anybody
     * @param slot what they hold or wear where
     * @return what is worked into it, if it is where it belongs; a sword in the left hand does nothing
     */
    private static List<Mark> on(LivingEntity who, EquipmentSlot slot) {
        ItemStack stack = who.getItemBySlot(slot);
        Enchantment.Place at = switch (slot) {
            case MAINHAND -> Enchantment.Place.WEAPON;
            case OFFHAND -> Enchantment.Place.SHIELD;
            case CHEST -> Enchantment.Place.SUIT;
            default -> Enchantment.Place.HELMET;
        };
        return stack.isEmpty() || place(stack) != at ? List.of() : of(stack);
    }

    /**
     * @param who anybody
     * @param boon kind of gift
     * @return what the gear they hold and wear gives them of it
     */
    public static double boon(LivingEntity who, Boon boon) {
        double sum = 0;
        for (EquipmentSlot slot : WORN) {
            for (Mark m : on(who, slot)) {
                sum += m.enchantment().boons().getOrDefault(boon, 0.0) * m.power();
            }
        }
        return sum;
    }

    /**
     * @param who anybody
     * @return the enchantments of the weapon in their hand
     */
    public static List<Mark> blade(LivingEntity who) {
        return on(who, EquipmentSlot.MAINHAND);
    }

    /**
     * @param m an enchantment on some piece
     * @return what it does, with its strength filled in
     */
    public static Line text(Mark m) {
        Enchantment e = m.enchantment();
        return Line.fill("dynasty.enchantment." + e.id() + ".text", e.text(), Map.of("amount", e.amount(m.power())));
    }

    /** Adds what was worked into a piece to its description. */
    static void lines(ItemStack stack, Consumer<Component> lines) {
        for (Mark m : of(stack)) {
            Enchantment e = m.enchantment();
            lines.accept(Component.translatableWithFallback("dynasty.enchantment." + e.id(), e.title()).withColor(e.colour()));
            lines.accept(text(m).show().withColor(0xB9B2D8));
        }
    }
}
