package dev.dynasty.mod.client.render;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;

/** Draws the spirit of a wolf: a wolf one can see through, that shines in the dark. */
public final class SpiritWolfRenderer extends WolfRenderer {
    private static final Identifier PICTURE = DynastyMod.id("textures/entity/spirit_wolf.png");

    /** @param context renderer context */
    public SpiritWolfRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    @Override
    public void extractRenderState(Wolf wolf, WolfRenderState state, float partial) {
        super.extractRenderState(wolf, state, partial);
        // Nobody has put a collar on it.
        state.collarColor = null;
        state.bodyArmorItem = ItemStack.EMPTY;
        state.isSitting = false;
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    public Identifier getTextureLocation(WolfRenderState state) {
        return PICTURE;
    }

    @Override
    protected RenderType getRenderType(WolfRenderState state, boolean visible, boolean ghostly, boolean outlined) {
        return visible ? RenderTypes.entityTranslucentEmissive(PICTURE) : super.getRenderType(state, visible, ghostly, outlined);
    }
}
