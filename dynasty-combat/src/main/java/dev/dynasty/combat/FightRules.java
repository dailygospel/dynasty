package dev.dynasty.combat;

import dev.dynasty.combat.anim.Clip;
import java.util.Map;

/**
 * Animations that do not depend on the weapon.
 *
 * @param clips all clips by name
 */
public record FightRules(Map<String, Clip> clips) {
    private static final String[] NEEDED = {"block_shield", "dodge_f", "dodge_b", "dodge_l", "dodge_r", "draw_bow", "loose_bow",
        "stagger", "reel"};

    /** Checks that nothing is missing. */
    public FightRules {
        clips = Map.copyOf(clips);
        for (String n : NEEDED) {
            if (!clips.containsKey(n)) {
                throw new IllegalArgumentException("Missing animation '" + n + "'");
            }
        }
    }

    /** @return guard behind a shield */
    public Clip shieldBlock() {
        return clips.get("block_shield");
    }

    /**
     * @param direction where to
     * @return dash
     */
    public Clip dodge(Direction direction) {
        return clips.get(switch (direction) {
            case FORWARD -> "dodge_f";
            case LEFT -> "dodge_l";
            case RIGHT -> "dodge_r";
            default -> "dodge_b";
        });
    }

    /** @return drawing a bow */
    public Clip draw() {
        return clips.get("draw_bow");
    }

    /** @return loosing an arrow */
    public Clip loose() {
        return clips.get("loose_bow");
    }

    /** @return thrown off balance */
    public Clip stagger() {
        return clips.get("stagger");
    }

    /** @return thrown wide open */
    public Clip reel() {
        return clips.get("reel");
    }
}
