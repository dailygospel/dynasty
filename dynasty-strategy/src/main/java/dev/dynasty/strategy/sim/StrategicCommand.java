package dev.dynasty.strategy.sim;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;

/**
 * A request to change the strategic world. Commands are the only way code outside the simulation can change it. Later
 * milestones add war and diplomacy.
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

    /**
     * A traveller buys goods. The coin comes from outside the ledger, so it is minted into the town's purse.
     *
     * @param settlement where
     * @param good what
     * @param units how much
     * @param most what the traveller is ready to pay at most, in pence
     */
    record Buy(SettlementId settlement, DynastyId good, int units, long most) implements StrategicCommand {
    }

    /**
     * A traveller sells goods. The coin leaves the ledger with them.
     *
     * @param settlement where
     * @param good what
     * @param units how much
     * @param least what the traveller expects at least, in pence
     */
    record Sell(SettlementId settlement, DynastyId good, int units, long least) implements StrategicCommand {
    }

    /**
     * A traveller spends coin on something that is not a trade good: a bed, a blade, a recruit's bounty.
     *
     * @param settlement who is paid
     * @param pence how much
     */
    record Spend(SettlementId settlement, long pence) implements StrategicCommand {
    }

    /**
     * A settlement pays a traveller for a service.
     *
     * @param settlement who pays
     * @param pence how much; refused if the settlement cannot afford it
     */
    record Reward(SettlementId settlement, long pence) implements StrategicCommand {
    }

    /**
     * An outlaw band loses people to somebody outside the simulation.
     *
     * @param hideout position in {@code ContinentMap.pointsOfInterest()}
     * @param fallen how many
     */
    record StrikeOutlaws(int hideout, int fallen) implements StrategicCommand {
    }

    /**
     * A lord's party loses people to somebody outside the simulation.
     *
     * @param leader who leads it
     * @param fallen how many
     */
    record StrikeParty(LordId leader, int fallen) implements StrategicCommand {
    }
}
