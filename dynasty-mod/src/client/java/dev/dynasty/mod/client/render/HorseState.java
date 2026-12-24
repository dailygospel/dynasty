package dev.dynasty.mod.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Matrix4f;

/** What is to be drawn of a horse. */
public final class HorseState extends EntityRenderState {
    Matrix4f[] bones;
    int coat;
    /** Culture whose colours it wears; empty for none. */
    String colours = "";
    /** Whether it wears them down to the knees, and steel on its face. */
    boolean barded;
    boolean ridden;
    /** Whether it wears neither saddle nor bridle. */
    boolean wild;
    float size;
    float facing;
    float sunk;
    int overlay;
}
