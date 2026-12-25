package dev.dynasty.mod.combat;

import com.mojang.serialization.Codec;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.DynastyMod;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

/** How well a piece of gear in the world is made. It is noted on the piece itself and goes wherever that goes. */
public final class Make {
    /** Number of the {@link Grade}; plain pieces have none. */
    private static final DataComponentType<Integer> GRADE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, DynastyMod.id("grade"),
            DataComponentType.<Integer>builder().persistent(Codec.intRange(0, Grade.values().length - 1)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    private static final int[] COLOURS = {0xFFFFFF, 0xA9CBE0, 0xE8C66A, 0xF09A54, 0x8FE6FF};

    private Make() {
    }

    /** Makes the game aware of it. */
    public static void register() {
        DynastyMod.LOG.debug("Grades are kept as {}", BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(GRADE));
    }

    /**
     * @param stack anything
     * @return how well it is made
     */
    public static Grade of(ItemStack stack) {
        return Grade.of(stack.getOrDefault(GRADE, 0));
    }

    /**
     * @param stack a piece of gear, which is changed
     * @param grade how well it is made from now on
     * @return the piece
     */
    public static ItemStack set(ItemStack stack, Grade grade) {
        if (grade == Grade.PLAIN) {
            stack.remove(GRADE);
        } else {
            stack.set(GRADE, grade.ordinal());
        }
        return stack;
    }

    /**
     * @param stack a piece of gear
     * @return whether it has a name of its own, and with it a history
     */
    public static boolean isStoried(ItemStack stack) {
        return stack.hasNonDefault(DataComponents.ITEM_NAME);
    }

    /**
     * @param grade how well something is made
     * @return the colour its name is written in
     */
    public static int colour(Grade grade) {
        return COLOURS[grade.ordinal()];
    }

    /** Names a piece after its make. Those that have a name of their own keep it. */
    static Component name(ItemStack stack, Component plain) {
        Grade g = of(stack);
        if (g == Grade.PLAIN) {
            return plain;
        }
        return (isStoried(stack) ? plain.copy() : Component.translatable("dynasty.grade." + g.key() + ".name", plain)).withColor(colour(g));
    }

    /** @return the line that says how well a piece is made */
    static Component line(ItemStack stack) {
        Grade g = of(stack);
        return Component.translatable("dynasty.grade." + g.key()).withColor(g == Grade.PLAIN ? 0x8A8A8A : colour(g));
    }
}
