package dev.dynasty.strategy.sim;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Garrison;
import dev.dynasty.strategy.holding.Governor;
import dev.dynasty.strategy.holding.Policy;
import dev.dynasty.strategy.id.SettlementId;
import java.util.Optional;

/** What somebody who plays can do in a holding of theirs. All of it is refused anywhere else. */
public sealed interface HoldingCommand extends StrategicCommand {
    /** @return the holding */
    SettlementId settlement();

    /**
     * Hires builders. Wages and missing materials are paid from the chest of the house.
     *
     * @param settlement holding
     * @param function kind of building
     * @param plan blueprint
     * @param box where it will stand; whether there is room in the world has been checked there
     * @param turns quarter turns of the blueprint, clockwise
     * @param crew number of builders
     */
    record Raise(SettlementId settlement, String function, String plan, Box box, int turns, int crew) implements HoldingCommand {
    }

    /**
     * Enters a building that was put up by hand.
     *
     * @param settlement holding
     * @param function kind of building
     * @param box where it stands
     */
    record Register(SettlementId settlement, String function, Box box) implements HoldingCommand {
    }

    /**
     * Notes whether a building still has what it needs.
     *
     * @param settlement holding
     * @param building number
     * @param sound whether it does
     */
    record Inspect(SettlementId settlement, int building, boolean sound) implements HoldingCommand {
    }

    /**
     * Notes how much of a blueprint has been laid in the world.
     *
     * @param settlement holding
     * @param building number
     * @param laid number of blocks
     */
    record Lay(SettlementId settlement, int building, int laid) implements HoldingCommand {
    }

    /**
     * Takes a building off the books. Whatever stands there stays.
     *
     * @param settlement holding
     * @param building number
     */
    record Strike(SettlementId settlement, int building) implements HoldingCommand {
    }

    /**
     * Puts materials into the stores of its lord.
     *
     * @param settlement holding
     * @param good what
     * @param units how much
     */
    record Store(SettlementId settlement, DynastyId good, int units) implements HoldingCommand {
    }

    /**
     * Gives a standing order, or ends it.
     *
     * @param settlement holding
     * @param policy order
     * @param on whether it holds from now on
     */
    record Order(SettlementId settlement, Policy policy, boolean on) implements HoldingCommand {
    }

    /**
     * Decides how many soldiers to pay for.
     *
     * @param settlement holding
     * @param garrison how many
     */
    record Man(SettlementId settlement, Garrison garrison) implements HoldingCommand {
    }

    /**
     * Puts somebody in charge, or nobody.
     *
     * @param settlement holding
     * @param governor who
     */
    record Appoint(SettlementId settlement, Optional<Governor> governor) implements HoldingCommand {
    }

    /**
     * Answers what waits for an answer.
     *
     * @param settlement holding
     * @param choice position of the choice
     */
    record Decide(SettlementId settlement, int choice) implements HoldingCommand {
    }
}
