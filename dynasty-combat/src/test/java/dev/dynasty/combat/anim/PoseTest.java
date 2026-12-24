package dev.dynasty.combat.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.combat.CombatContent;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Half of a body can do one thing while the other half does another. */
class PoseTest {
    private static final Map<String, Clip> CLIPS = CombatContent.loadBundled().rules().clips();

    private static Pose clip(String name, double at) {
        return CLIPS.get(name).sample(at, new Pose());
    }

    private static double apart(Pose a, Pose b, Bone bone) {
        Quaternionf d = a.turn(bone).difference(b.turn(bone), new Quaternionf());
        return Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(d.w))));
    }

    @Test
    void oneArmCarriesAStandardWhileTheOtherSwings() {
        Pose swings = clip("attack_one_handed_light_1", 0.2);
        Pose carries = clip("bear_standard", 0);
        Pose both = clip("attack_one_handed_light_1", 0.2).blendLeftArm(carries, 1);
        for (Bone b : new Bone[] {Bone.ARM_L, Bone.FOREARM_L, Bone.HAND_L}) {
            assertEquals(0, apart(both, carries, b), 0.1, b + " carries");
        }
        for (Bone b : new Bone[] {Bone.ARM_R, Bone.FOREARM_R, Bone.CHEST, Bone.HIPS, Bone.HEAD}) {
            assertEquals(0, apart(both, swings, b), 0.1, b + " swings");
        }
    }

    @Test
    void aRiderSitsStillBelowAndFightsAbove() {
        Pose saddle = clip("ride", 0);
        Pose rides = clip("attack_one_handed_light_1", 0.2).sit(saddle, 0);
        for (Bone b : Bone.values()) {
            if (b.isLeg() || b == Bone.HIPS || b == Bone.ROOT) {
                assertEquals(0, apart(rides, saddle, b), 0.1, b + " is the rider's");
                assertEquals(0, rides.shift(b).distance(saddle.shift(b)), 1e-4, b + " is where the saddle is");
            }
        }
        assertEquals(0, apart(rides, clip("attack_one_handed_light_1", 0.2), Bone.ARM_R), 0.1, "the arm swings as it would on foot");
        Pose turned = clip("attack_one_handed_light_1", 0.2).sit(saddle, 60);
        assertTrue(apart(rides, turned, Bone.CHEST) > 20 && apart(rides, turned, Bone.HIPS) < 0.1, "only the trunk follows the eyes");
    }

    /** The eyes stay level while the legs run and the shoulders swing, and neither aim nor saddle takes the head along. */
    @Test
    void theHeadIsHeldStillAboveTheTrunk() {
        for (String name : new String[] {"idle", "walk", "run", "strafe"}) {
            for (int i = 0; i < 20; i++) {
                Pose p = clip(name, i / 20.0 * CLIPS.get(name).length());
                assertEquals(0, tilt(p, Bone.HEAD), 9, name + " tilts the head");
                assertTrue(tilt(p, Bone.CHEST) < 32, name + " throws the trunk about");
            }
        }
        Quaternionf held = clip("run", 0.2).facing(Bone.HEAD);
        for (Pose p : new Pose[] {clip("run", 0.2).aim(40), clip("run", 0.2).sit(clip("ride", 0), 60)}) {
            assertEquals(0, Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(held.difference(p.facing(Bone.HEAD), new Quaternionf()).w)))), 0.2);
        }
    }

    /** A drawn bow points where the eyes look, however far round the shoulders are turned. */
    @Test
    void aDrawnBowFollowsTheEyes() {
        for (float down : new float[] {-60, -25, 0, 30, 55}) {
            Pose p = clip("draw_bow", 1.1).level(down);
            // It lies over the left fist and past the side of the bow.
            Vector3f arrow = p.transform(Bone.HAND_L, new Matrix4f()).transformPosition(new Vector3f(0, 0, 1.8F)).sub(0.9F, 0, 0)
                    .sub(p.transform(Bone.HAND_R, new Matrix4f()).getTranslation(new Vector3f()));
            assertEquals(down, Math.toDegrees(Math.atan2(-arrow.y, Math.hypot(arrow.x, arrow.z))), 2, "aims too high or too low");
            assertEquals(0, Math.toDegrees(Math.atan2(arrow.x, Math.abs(arrow.z))), 2, "aims past the target at " + down);
        }
    }

    private static double tilt(Pose p, Bone bone) {
        return Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(p.facing(bone).w))));
    }
}
