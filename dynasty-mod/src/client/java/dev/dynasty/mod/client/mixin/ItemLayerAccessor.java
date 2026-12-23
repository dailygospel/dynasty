package dev.dynasty.mod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Why a mixin: see {@link ItemStackRenderStateAccessor}. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ItemLayerAccessor {
    /** @return its sides */
    @Accessor("quads")
    ItemQuads dynasty$quads();

    /** @return how it glints */
    @Accessor("foilType")
    ItemStackRenderState.FoilType dynasty$foil();

    /** @param pose moved from the fist to the item's own space */
    @Invoker("applyTransform")
    void dynasty$transform(PoseStack.Pose pose);
}
