package dev.dynasty.mod.client.render;

import com.geckolib.renderer.GeoEntityRenderer;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.WandererNpc;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/**
 * GeckoLib renderer for {@link WandererNpc}. Assets resolve by convention:
 * {@code geckolib/models/entity/wanderer.geo.json}, {@code geckolib/animations/entity/wanderer.animation.json},
 * {@code textures/entity/wanderer.png}.
 */
public final class WandererRenderer extends GeoEntityRenderer<WandererNpc, EntityRenderState> {
    /** @param ctx renderer context */
    public WandererRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, DynastyEntities.WANDERER);
    }
}
