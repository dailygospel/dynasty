package dev.dynasty.strategy.war;

import dev.dynasty.strategy.id.SettlementId;

/**
 * A host sits before the walls of a castle or a town.
 *
 * @param at what is besieged
 * @param host who besieges it
 * @param begun strategic tick at which it began
 * @param works how far camp, ladders, ram and trebuchets are, 0 to 1
 * @param wall how much of the stretch of wall the trebuchets aim at still stands, 0 to 1
 * @param food days for which those inside still have bread
 * @param storms how often the walls have been stormed in vain
 */
public record Siege(SettlementId at, int host, long begun, double works, double wall, double food, int storms) {
    /** Share of the works at which the first trebuchet stands. */
    public static final double ENGINES = 0.55;

    /** @return whether there is a hole in the wall */
    public boolean breached() {
        return wall <= 0;
    }

    /** @return whether trebuchets are at work */
    public boolean bombards() {
        return works >= ENGINES && wall > 0;
    }

    /** @return whether everything is ready for an assault */
    public boolean ready() {
        return works >= 1;
    }

    Siege with(double newWorks, double newWall, double newFood) {
        return new Siege(at, host, begun, newWorks, newWall, newFood, storms);
    }

    Siege repelled() {
        // Ladders burn, and somebody has to cut new ones.
        return new Siege(at, host, begun, Math.min(works, 0.7), wall, food, storms + 1);
    }
}
