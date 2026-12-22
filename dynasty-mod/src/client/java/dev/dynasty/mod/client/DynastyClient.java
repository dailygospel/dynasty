package dev.dynasty.mod.client;

import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.anim.PlayerPoseAnimator;
import dev.dynasty.mod.client.render.WandererRenderer;
import dev.dynasty.mod.entity.DynastyEntities;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** Client-only entrypoint: rendering, UI, input. */
public final class DynastyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Spike B: press V to play the one-handed light attack on your own player (third person: F5).
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, "dev"));
        KeyMapping testAttack = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.dynasty.test_attack", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (testAttack.consumeClick()) {
                if (client.player != null) {
                    PlayerPoseAnimator.play(client.player.getId(), "attack_one_handed_light_1");
                }
            }
        });

        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DynastyEntities.WANDERER, WandererRenderer::new);

        // Spike D: replace the vanilla main menu whenever it would be shown (startup, after leaving a world).
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen.getClass() == TitleScreen.class) {
                client.gui.setScreen(new DynastyTitleScreen());
            }
        });
    }
}
