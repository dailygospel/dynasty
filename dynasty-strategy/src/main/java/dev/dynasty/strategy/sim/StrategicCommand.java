package dev.dynasty.strategy.sim;

import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.SettlementId;

/**
 * A request to change the strategic world. Commands are the only way code outside the simulation can change it. Later
 * milestones add war, party and trade commands.
 */
public sealed interface StrategicCommand {
    /**
     * Sets a holding's taxes.
     *
     * @param settlement holding
     * @param policy new policy
     */
    record SetTaxPolicy(SettlementId settlement, TaxPolicy policy) implements StrategicCommand {
    }

    /**
     * Gives a holding to another clan.
     *
     * @param settlement holding
     * @param newOwner receiving clan
     */
    record TransferHolding(SettlementId settlement, ClanId newOwner) implements StrategicCommand {
    }
}
