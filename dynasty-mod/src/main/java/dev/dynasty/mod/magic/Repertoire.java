package dev.dynasty.mod.magic;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.rpg.magic.Spell;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * The spells somebody other than a player throws at their enemies, and when. What a mage does with a staff at arm's length is up
 * to whoever moves them; from here comes what they do before anybody is that close.
 */
public final class Repertoire {
    /** Closer than this there is no time to shape anything. */
    public static final double NEAR = 4.5;
    /** From here on a mage goes no nearer of their own will. */
    public static final double STAND = 14;
    /** Blocks over which they dare to throw something. */
    public static final double FAR = 30;
    /** Ticks between two spells, at least, and how many more it can be. */
    private static final int PAUSE = 46;
    private static final int MORE = 44;
    /** The great ones have other things to throw as well, and their fists. */
    private static final double GREAT = 300;
    private static final int SELDOM = 3;

    private final HumanoidNpc self;
    private final List<String> bolts;
    private int rest;

    private Repertoire(HumanoidNpc self, List<String> bolts) {
        this.self = self;
        this.bolts = bolts;
        this.rest = 8 + self.getRandom().nextInt(MORE);
    }

    /**
     * @param who somebody
     * @return what they can throw; null if it is nothing
     */
    public static Repertoire of(HumanoidNpc who) {
        List<String> bolts = who.role().spells().stream().filter(s -> Campaign.rules().spells().get(s).shape() == Spell.Shape.BOLT).toList();
        return bolts.isEmpty() ? null : new Repertoire(who, bolts);
    }

    /** @return whether they are in the middle of a spell, and should neither walk nor look elsewhere */
    public boolean isShaping() {
        return fighter().act() == Act.CAST;
    }

    /** @return whether they would rather keep away from their enemies, unlike the great ones, who come closer between two spells */
    public boolean keepsAway() {
        return self.role().health() < GREAT;
    }

    /**
     * Lets time go by, and begins a spell if there is a good moment for one.
     *
     * @param distance blocks to whom it is meant for
     * @param clear whether they can be seen
     */
    public void tick(double distance, boolean clear) {
        if (rest > 0) {
            rest--;
        }
        if (rest > 0 || !clear || distance < NEAR || distance > FAR || fighter().act() != Act.READY) {
            return;
        }
        RandomSource random = self.getRandom();
        fighter().cast(Magic.casting(bolts.get(random.nextInt(bolts.size()))));
        rest = (PAUSE + random.nextInt(MORE)) * (keepsAway() ? 1 : SELDOM);
    }

    private Fighter fighter() {
        return Combat.of(self).fighter();
    }
}
