package dev.dynasty.mod.client.render;

import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** What is to be drawn of a person. */
public final class PersonState extends EntityRenderState {
    final ItemStackRenderState main = new ItemStackRenderState();
    final ItemStackRenderState off = new ItemStackRenderState();
    Likeness likeness;
    Pose pose;
    Bone mainHand;
    float size;
    float facing;
    /** Share of the way into the ground, for the dead. */
    float sunk;
    int overlay;
}
