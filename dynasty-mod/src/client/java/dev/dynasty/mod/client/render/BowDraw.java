package dev.dynasty.mod.client.render;

import com.mojang.serialization.MapCodec;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Tells a bow's model how far it is drawn. */
public record BowDraw() implements RangeSelectItemModelProperty {
    /** For item model files: {@code "property": "dynasty:draw"}. */
    public static final MapCodec<BowDraw> CODEC = MapCodec.unit(new BowDraw());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        LivingEntity who = owner == null ? null : owner.asLivingEntity();
        Onlooker o = who == null || who.getMainHandItem() != stack ? null : Onlookers.of(who);
        return o == null ? 0 : o.drawn(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    @Override
    public MapCodec<BowDraw> type() {
        return CODEC;
    }
}
