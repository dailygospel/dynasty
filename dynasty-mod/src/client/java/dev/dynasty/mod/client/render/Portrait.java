package dev.dynasty.mod.client.render;

import dev.dynasty.mod.client.mount.Gaits;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.mount.Horses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pictures of the living on a screen: the player, in clothes and with a face that they do not have yet, and horses that are for sale. */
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

    /**
     * @param g canvas
     * @param kind kind of horse
     * @param coat number of its coat
     * @param x0 left edge
     * @param y0 top edge
     * @param x1 right edge
     * @param y1 bottom edge
     */
    public static void horse(GuiGraphicsExtractor g, String kind, int coat, int x0, int y0, int x1, int y1) {
        HorseState state = new HorseState();
        state.entityType = Horses.kinds().get(kind);
        state.size = Horses.size(Combat.content().steeds().get(kind));
        state.bones = Gaits.standing(Util.getMillis() / 1000.0);
        state.coat = coat;
        state.facing = 128;
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
        state.overlay = OverlayTexture.NO_OVERLAY;
        // The biggest of them fills the frame, so that one sees how much horse there is for the money.
        float scale = Math.min((x1 - x0) / 2.75F, (y1 - y0) / 2.75F);
        g.entity(state, scale, new Vector3f(0, 1.2F, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.12F), null, x0, y0, x1, y1);
    }
}
