package dev.dynasty.mod.client.anim;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.anim.KeyframeAnimation;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;

/**
 * M0 spike B: DYNASTY's own player body animator (fallback chosen because no Player Animation Library build for
 * Minecraft 26.4 exists yet). Plays Blockbench/GeckoLib-format animations on the vanilla player model.
 *
 * <p>Third-person only in M0. Bone mapping onto the vanilla model: {@code head, chest|torso -> body, arm_r, arm_l,
 * leg_r, leg_l}. Bedrock is Y-up and the Java model is Y-down, so X rotations keep their sign and Y/Z flip.
 */
public final class PlayerPoseAnimator {
    private static final Map<String, KeyframeAnimation> LIBRARY = load("/assets/dynasty/player_animations/player.animation.json");
    private static final Map<Integer, Playing> ACTIVE = new HashMap<>();

    private record Playing(KeyframeAnimation anim, long startNanos) {
    }

    private PlayerPoseAnimator() {
    }

    /**
     * Starts an animation on an entity.
     *
     * @param entityId the player's entity id
     * @param name animation name
     * @return false if the animation is unknown
     */
    public static boolean play(int entityId, String name) {
        KeyframeAnimation a = LIBRARY.get(name);
        if (a == null) {
            DynastyMod.LOG.warn("Unknown player animation {}", name);
            return false;
        }
        ACTIVE.put(entityId, new Playing(a, System.nanoTime()));
        return true;
    }

    /**
     * Applies the active animation, if any, after vanilla has posed the model.
     *
     * @param entityId entity id from the render state
     * @param model the player model
     */
    public static void apply(int entityId, PlayerModel model) {
        Playing p = ACTIVE.get(entityId);
        if (p == null) {
            return;
        }
        double elapsed = (System.nanoTime() - p.startNanos()) / 1e9;
        if (p.anim().isFinished(elapsed)) {
            ACTIVE.remove(entityId);
            return;
        }
        double t = p.anim().localTime(elapsed);
        float[] v = new float[3];
        for (Map.Entry<String, KeyframeAnimation.BoneChannels> e : p.anim().bones().entrySet()) {
            ModelPart part = switch (e.getKey()) {
                case "head" -> model.head;
                case "chest", "torso" -> model.body;
                case "arm_r" -> model.rightArm;
                case "arm_l" -> model.leftArm;
                case "leg_r" -> model.rightLeg;
                case "leg_l" -> model.leftLeg;
                default -> null;
            };
            if (part == null) {
                continue;
            }
            e.getValue().rotation().sample(t, v);
            part.xRot += (float) Math.toRadians(v[0]);
            part.yRot -= (float) Math.toRadians(v[1]);
            part.zRot -= (float) Math.toRadians(v[2]);
        }
    }

    private static Map<String, KeyframeAnimation> load(String path) {
        try (InputStream in = PlayerPoseAnimator.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            return KeyframeAnimation.parseFile(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load " + path, e);
        }
    }
}
