package dev.dynasty.mod.client.render;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.entity.DynastyEntities;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.core.Registry;

/** Hooks everything that is drawn in a fight into the game. */
public final class CombatRendering {
    private CombatRendering() {
    }

    /** Registers renderers. */
    public static void register() {
        DynastyEntities.people().forEach((role, type) ->
                EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, type, context -> new PersonRenderer(context, role)));
        Horses.kinds().forEach((kind, type) -> EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, type,
                context -> new HorseRenderer(context, Combat.content().steeds().get(kind).weight())));
        Horses.wild().forEach((kind, type) -> EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, type,
                context -> new HorseRenderer(context, Combat.content().steeds().get(kind).weight())));
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.ARROW, ArrowRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.BOLT, BoltRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.KEEPSAKE, KeepsakeRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.BAGGAGE, BaggageRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.SIEGE_ENGINE, SiegeEngineRenderer::new);
        // A sign on the ground is nothing but light: see Arcana.
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.SIGN, NoopRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.SPIRIT_WOLF, SpiritWolfRenderer::new);
        Registry.register(BuiltInClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, DynastyMod.id("draw"), BowDraw.CODEC);
        Registry.register(BuiltInClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, DynastyMod.id("grade"), GradeLook.CODEC);
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, layers, context) -> {
            if (renderer instanceof AvatarRenderer<?> r) {
                layers.register(new WandererLayer(r));
            }
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(Trail::submit);
        Fleck.register();
    }
}
