package dev.dynasty.combat;

/**
 * How far a fighter's skill and gifts bend the ordinary rules. Plain fighters have {@link #ORDINARY}.
 *
 * @param harm multiplies the harm of every blow and arrow
 * @param heavy multiplies the harm of heavy blows further
 * @param effort multiplies the stamina an attack, a dash or running costs
 * @param flow multiplies the stamina of strikes that follow another
 * @param guarding multiplies the stamina a blocked blow costs
 * @param sunder multiplies the strain on the guards of others
 * @param riposte share of extra harm in the blow after a perfect block
 * @param rebound extra stamina regained by a perfect block
 * @param draw multiplies the speed of drawing a bow
 * @param stray multiplies how far arrows stray
 * @param breath stamina on top of the usual {@link Fighter#STAMINA}
 */
public record Prowess(double harm, double heavy, double effort, double flow, double guarding, double sunder, double riposte,
                      double rebound, double draw, double stray, double breath) {
    /** Nothing out of the ordinary. */
    public static final Prowess ORDINARY = new Prowess(1, 1, 1, 1, 1, 1, 0, 0, 1, 1, 0);

    /**
     * @param weight multiplies the stamina an attack or dash costs further
     * @return the same prowess under that weight
     */
    public Prowess burdened(double weight) {
        return weight == 1 ? this : new Prowess(harm, heavy, effort * weight, flow, guarding, sunder, riposte, rebound, draw, stray, breath);
    }

    /**
     * @param more points of stamina
     * @return the same with that much more breath
     */
    public Prowess nourished(double more) {
        return more == 0 ? this : new Prowess(harm, heavy, effort, flow, guarding, sunder, riposte, rebound, draw, stray, breath + more);
    }
}
