package dev.dynasty.mod.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Why a mixin: what an item is made of is private, and a crowd's weapons have to be drawn more cheaply than one by one. */
@Mixin(ItemStackRenderState.class)
public interface ItemStackRenderStateAccessor {
    /** @return layers, of which only the first {@link #dynasty$count()} are in use */
    @Accessor("layers")
    ItemStackRenderState.LayerRenderState[] dynasty$layers();

    /** @return how many layers there are */
    @Accessor("activeLayerCount")
    int dynasty$count();
}
