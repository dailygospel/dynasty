package dev.dynasty.mod.client.render;

import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Pose;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

/** What is to be drawn of a person. */
public final class PersonState extends EntityRenderState {
    ItemStackRenderState main;
    ItemStackRenderState off;
    Likeness likeness;
    Pose pose;
    /** From where they would stand to where they sit; null for whoever is on foot. */
    Matrix4f seat;
    /** Whose standard they carry; empty if none. */
    String standard = "";
    Flag.Shape flag;
    /** Degrees by which it leans ahead: a little in a run, and all the way when its bearer falls. */
    float tilt;
    /** What the string of their bow does; null for whoever holds none. */
    Bowstring.Look string;
    LivingEntity who;
    Bone mainHand;
    float size;
    float facing;
    /** Share of the way into the ground, for the dead. */
    float sunk;
    int overlay;

    /** Takes over all that costs much to find out, from what was found out for another look at the same moment. */
    void copy(PersonState s) {
        main = s.main;
        off = s.off;
        likeness = s.likeness;
        pose = s.pose;
        seat = s.seat;
        flag = s.flag;
        tilt = s.tilt;
        string = s.string;
        who = s.who;
    }
}
