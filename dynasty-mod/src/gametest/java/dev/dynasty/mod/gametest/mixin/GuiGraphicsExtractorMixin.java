package dev.dynasty.mod.gametest.mixin;

import dev.dynasty.mod.gametest.Ledger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Writes down where everything on the screen is drawn, so that {@link Ledger} can say what touches what. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
    @Shadow
    public abstract Matrix3x2fStack pose();

    @Inject(method = "<init>(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/renderer/state/gui/GuiRenderState;II)V", at = @At("RETURN"))
    private void dynasty$begin(Minecraft client, GuiRenderState state, int mouseX, int mouseY, CallbackInfo info) {
        Ledger.begin();
    }

    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"))
    private void dynasty$text(Font font, FormattedCharSequence text, int x, int y, int colour, boolean shadow, CallbackInfo info) {
        StringBuilder said = new StringBuilder();
        text.accept((i, style, c) -> {
            said.appendCodePoint(c);
            return true;
        });
        // The last column of a letter is the gap to the next one.
        Ledger.note(Ledger.Kind.TEXT, said.toString(), pose(), x, y, x + font.width(text) - 1, y + 8, colour);
    }

    @Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"))
    private void dynasty$sprite(GuiPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int tint, CallbackInfo info) {
        Ledger.sprite(sprite.getPath(), pose(), x, y, width, height, tint);
    }

    @Inject(method = "fill(IIIII)V", at = @At("HEAD"))
    private void dynasty$fill(int x0, int y0, int x1, int y1, int colour, CallbackInfo info) {
        Ledger.fill(pose(), x0, y0, x1, y1, colour);
    }

    @Inject(method = "outline(IIIII)V", at = @At("HEAD"))
    private void dynasty$outline(int x, int y, int width, int height, int colour, CallbackInfo info) {
        Ledger.pause(true);
    }

    @Inject(method = "outline(IIIII)V", at = @At("RETURN"))
    private void dynasty$outlined(int x, int y, int width, int height, int colour, CallbackInfo info) {
        Ledger.pause(false);
    }

    /** Tooltips lie on top of everything on purpose. */
    @Inject(method = "extractDeferredElements()V", at = @At("HEAD"))
    private void dynasty$tooltip(CallbackInfo info) {
        Ledger.pause(true);
    }

    @Inject(method = "extractDeferredElements()V", at = @At("RETURN"))
    private void dynasty$tooltipDone(CallbackInfo info) {
        Ledger.pause(false);
    }

    @Inject(method = "enableScissor(IIII)V", at = @At("HEAD"))
    private void dynasty$clip(int x0, int y0, int x1, int y1, CallbackInfo info) {
        Ledger.clip(pose(), x0, y0, x1, y1);
    }

    @Inject(method = "disableScissor()V", at = @At("HEAD"))
    private void dynasty$unclip(CallbackInfo info) {
        Ledger.unclip();
    }
}
