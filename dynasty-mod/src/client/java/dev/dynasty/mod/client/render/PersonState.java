package dev.dynasty.mod.client.render;

import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.joml.Matrix4f;

/** What is to be drawn of a person. */
public final class PersonState extends EntityRenderState {
    final ItemStackRenderState main = new ItemStackRenderState();
    final ItemStackRenderState off = new ItemStackRenderState();
    Likeness likeness;
    Pose pose;
    /** From where they would stand to where they sit; null for whoever is on foot. */
    Matrix4f seat;
    /** Whose standard they carry; empty if none. */
    String standard = "";
    Flag.Shape flag;
    /** Degrees by which it leans ahead: a little in a run, and all the way when its bearer falls. */
    float tilt;
    Bone mainHand;
    float size;
    float facing;
    /** Share of the way into the ground, for the dead. */
    float sunk;
    int overlay;
}
