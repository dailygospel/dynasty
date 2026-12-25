package dev.dynasty.mod.client.fx;

import dev.dynasty.combat.Role;
import dev.dynasty.mod.entity.HumanoidNpc;
import net.minecraft.world.entity.Entity;

/**
 * What comes out of somebody who is cut, and what is left of them in the end.
 *
 * @param fresh its colour
 * @param late the colour it dries to
 * @param light the light of the cut
 */
record Essence(int fresh, int late, int light) {
    private static final Essence BLOOD = new Essence(0x9A1712, 0x4A0706, 0xFF8A66);
    private static final Essence ICHOR = new Essence(0x4E2A3E, 0x1E1018, 0xE0A0B0);
    private static final Essence WATER = new Essence(0x9CCBDD, 0x3C6C80, 0x9CDCF5);
    private static final Essence EMBERS = new Essence(0xFF9A3C, 0x5A1A08, 0xFFC26A);
    private static final Essence DUST = new Essence(0xC9B88F, 0x6E5F42, 0xEBDCA8);
    private static final Essence ROT = new Essence(0xB4E04A, 0x3C4A14, 0xD6FF7A);
    private static final Essence LIGHT = new Essence(0xC8B4FF, 0x4A3A9C, 0xE2D6FF);

    /**
     * @param who anybody
     * @return what they are filled with
     */
    static Essence of(Entity who) {
        return who instanceof HumanoidNpc n ? switch (n.role().nature()) {
            case LIVING -> BLOOD;
            case BEAST -> ICHOR;
            case WATER -> WATER;
            case ASH -> EMBERS;
            case DUST -> DUST;
            case BLIGHT -> ROT;
            case STAR -> LIGHT;
        } : BLOOD;
    }

    /**
     * @param who anybody
     * @return what they are made of
     */
    static Role.Nature nature(Entity who) {
        return who instanceof HumanoidNpc n ? n.role().nature() : Role.Nature.LIVING;
    }
}
