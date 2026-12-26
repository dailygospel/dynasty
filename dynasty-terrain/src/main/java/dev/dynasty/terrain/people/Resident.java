package dev.dynasty.terrain.people;

import dev.dynasty.terrain.SitePlan;
import java.util.List;

/**
 * Somebody who lives in a settlement.
 *
 * @param slot number within the settlement, stable for the whole campaign
 * @param role what they do, which also decides what they wear and say
 * @param name given name and last name
 * @param woman whether to dress them from the women's looks
 * @param look which face and clothes
 * @param rhythm which kind of day they keep
 * @param bed where they sleep
 * @param hearth where they are at home
 * @param work where they work, in turns
 * @param leisure where they spend an evening
 */
public record Resident(int slot, String role, String name, boolean woman, int look, Rhythm rhythm, Stop bed, Stop hearth, List<Stop> work,
                       List<Stop> leisure) {
    /** Kinds of day. */
    public enum Rhythm {
        /** Up with the sun, home by dark. */
        LABOUR,
        /** Behind a counter until the last guest has gone. */
        TAVERN,
        /** On watch every other half day. */
        WATCH,
        /** Always to be found in the same place. */
        FIXTURE
    }

    /** Defensive copies. */
    public Resident {
        work = List.copyOf(work);
        leisure = List.copyOf(leisure);
    }

    /**
     * @param plan where they live
     * @return whether they live under the ground, where nobody looks for them
     */
    public boolean isBelow(SitePlan plan) {
        return work.getFirst().spot().y() < plan.info().site().groundY() - 5;
    }

    /**
     * What they are doing.
     *
     * @param day day of the campaign
     * @param minute minute of the day, 0 to 1439
     * @return where to be
     */
    public Stop at(long day, int minute) {
        // Nobody keeps time to the minute.
        int m = minute - Math.floorMod(slot * 17 + (int) day * 5, 35);
        int turn = Math.floorMod(slot + (int) day, 1 << 16);
        return switch (rhythm) {
            case FIXTURE -> work.get(0);
            // Up before the guests, whom somebody has to wake.
            case TAVERN -> m < 320 && m > 40 ? bed : work.get(m / 100 % work.size());
            case WATCH -> watch(day, m, turn);
            case LABOUR -> {
                if (m < 360 || m >= 1290) {
                    yield bed;
                }
                if (m < 400 || m >= 720 && m < 780) {
                    yield hearth;
                }
                if (m < 1080) {
                    yield work.get((m / 95 + slot) % work.size());
                }
                yield m > 1230 || leisure.isEmpty() ? hearth : leisure.get(turn % leisure.size());
            }
        };
    }

    private Stop watch(long day, int m, int turn) {
        boolean nights = (slot & 1) == 1;
        boolean duty = nights ? m < 360 || m >= 1080 : m >= 360 && m < 1080;
        if (duty) {
            return work.get((m / 120 + slot) % work.size());
        }
        boolean asleep = nights ? m >= 400 && m < 860 : m < 330 || m >= 1290;
        return asleep ? bed : leisure.isEmpty() || (m / 160 & 1) == 0 ? hearth : leisure.get(turn % leisure.size());
    }
}
