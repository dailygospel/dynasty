package dev.dynasty.strategy.sim;

import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import java.util.List;
import java.util.Optional;

/** What somebody who plays does with a crown, or to get one. */
public sealed interface CrownCommand extends StrategicCommand {
    /**
     * A house that is played and holds a castle or a town takes back its oath, keeps its land and puts on a crown of its own.
     * The crown it leaves goes to war over it. The new realm is the last one in {@code StateView.kingdoms()}.
     *
     * @param clan house
     * @param followers houses of the old realm that go with it, land and all; those that cannot leave stay
     */
    record Declare(ClanId clan, List<ClanId> followers) implements CrownCommand {
        /** Defensive copy. */
        public Declare {
            followers = List.copyOf(followers);
        }
    }

    /**
     * A crown that is played makes a law, or goes back to what was always done.
     *
     * @param kingdom realm
     * @param subject what it is about
     * @param law which; empty for old custom
     */
    record Enact(KingdomId kingdom, String subject, String law) implements CrownCommand {
    }

    /**
     * A crown that is played answers an envoy.
     *
     * @param from crown that sent them
     * @param to crown that answers
     * @param what what they came with
     * @param yes whether it is agreed
     */
    record Answer(KingdomId from, KingdomId to, Proposal what, boolean yes) implements CrownCommand {
    }

    /**
     * A house takes its land over to another crown.
     *
     * @param clan house; not a royal one and not one that is played
     * @param to crown it swears to
     */
    record Realign(ClanId clan, KingdomId to) implements CrownCommand {
    }

    /**
     * A crown that is played makes somebody noble and gives them a holding of its own.
     *
     * @param at the holding
     */
    record RaiseHouse(SettlementId at) implements CrownCommand {
    }

    /**
     * A crown that is played has its magisters hold a ritual.
     *
     * @param kingdom crown
     * @param rite which
     * @param at a holding in the land to be cursed, if it is a curse
     */
    record Invoke(KingdomId kingdom, String rite, Optional<SettlementId> at) implements CrownCommand {
    }

    /**
     * Somebody who plays marries. The spouse joins their house and brings a tenth of what is in their family's chest.
     *
     * @param clan house that is played
     * @param spouse whom; an unmarried adult who leads no house
     */
    record Wed(ClanId clan, LordId spouse) implements CrownCommand {
    }
}
