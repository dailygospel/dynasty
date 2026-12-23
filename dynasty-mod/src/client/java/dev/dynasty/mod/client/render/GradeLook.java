package dev.dynasty.mod.client.render;

import com.mojang.serialization.MapCodec;
import dev.dynasty.mod.combat.Make;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Tells the model of a piece of gear how well it is made. */
public record GradeLook() implements RangeSelectItemModelProperty {
    /** For item model files: {@code "property": "dynasty:grade"}. */
    public static final MapCodec<GradeLook> CODEC = MapCodec.unit(new GradeLook());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        return Make.of(stack).ordinal();
    }

    @Override
    public MapCodec<GradeLook> type() {
        return CODEC;
    }
}
