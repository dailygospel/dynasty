package dev.dynasty.mod.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A picture of the player on a screen, as they would look in clothes and with a face that they do not have yet. */
public final class Portrait {
    /** A little of the ground they stand on, so that no foot touches the frame. */
    private static final float MARGIN = 0.1F;

    private Portrait() {
    }

    /**
     * @param g canvas
     * @param look name of the look
     * @param x0 left edge
     * @param y0 top edge
     * @param x1 right edge
     * @param y1 bottom edge
     * @param turned degrees they have turned away, to their left
     */
    public static void draw(GuiGraphicsExtractor g, String look, int x0, int y0, int x1, int y1, float turned) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(me).createRenderState(me, 1) instanceof AvatarRenderState state)) {
            return;
        }
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.pose = Pose.STANDING;
        state.isCrouching = false;
        state.bodyRot = 180 + turned;
        state.yRot = 0;
        state.xRot = 0;
        state.walkAnimationSpeed = 0;
        PlayerRig.dress(me, state, look);
        float tall = 2.1F + 2 * MARGIN;
        g.entity(state, (y1 - y0) / tall, new Vector3f(0, tall / 2 - MARGIN, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.1F), null, x0, y0, x1, y1);
    }
}
