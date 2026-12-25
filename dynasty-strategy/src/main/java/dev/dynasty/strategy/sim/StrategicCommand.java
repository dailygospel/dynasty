package dev.dynasty.strategy.sim;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.war.Toll;

/**
 * A request to change the strategic world. Commands are the only way code outside the simulation can change it.
 */
public sealed interface StrategicCommand permits StrategicCommand.ShiftAether, StrategicCommand.SetTaxPolicy, StrategicCommand.TransferHolding, StrategicCommand.Buy, StrategicCommand.Sell,
        StrategicCommand.Spend, StrategicCommand.Reward, StrategicCommand.PaySword, StrategicCommand.SwearFealty, StrategicCommand.ChangeFealty,
        StrategicCommand.GrantFief, StrategicCommand.DrawIncome, StrategicCommand.FillChest, StrategicCommand.StrikeOutlaws, StrategicCommand.StrikeParty,
        StrategicCommand.Provoke, StrategicCommand.HoldBattle, StrategicCommand.ConcludeBattle, StrategicCommand.Counsel, StrategicCommand.Scourge, HoldingCommand, CrownCommand {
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
     * A crown pays somebody who serves it.
     *
     * @param kingdom who pays
     * @param pence how much; refused if the treasury cannot bear it
     */
    record PaySword(KingdomId kingdom, long pence) implements StrategicCommand {
    }

    /**
     * Somebody who plays founds a house and swears fealty. The new house is the last one in {@code StateView.clans()}.
     *
     * @param name given name
     * @param female sex
     * @param house name of the house
     * @param culture where they come from
     * @param kingdom crown they swear to
     */
    record SwearFealty(String name, boolean female, String house, DynastyId culture, KingdomId kingdom) implements StrategicCommand {
    }

    /**
     * A house that is played breaks its oath and swears another; its fiefs fall back to the crown it leaves.
     *
     * @param clan house
     * @param kingdom new crown
     */
    record ChangeFealty(ClanId clan, KingdomId kingdom) implements StrategicCommand {
    }

    /**
     * A crown gives a holding to one of its own houses.
     *
     * @param settlement holding
     * @param clan receiving house, of the same realm
     */
    record GrantFief(SettlementId settlement, ClanId clan) implements StrategicCommand {
    }

    /**
     * Somebody who plays takes coin from the chest of their house.
     *
     * @param clan house
     * @param pence how much
     */
    record DrawIncome(ClanId clan, long pence) implements StrategicCommand {
    }

    /**
     * Somebody who plays puts coin of their own into the chest of their house.
     *
     * @param clan house
     * @param pence how much
     */
    record FillChest(ClanId clan, long pence) implements StrategicCommand {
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

    /**
     * A crown falls out with a neighbour: somebody who plays has lived there long enough without a war.
     *
     * @param kingdom crown
     */
    record Provoke(KingdomId kingdom) implements StrategicCommand {
    }

    /**
     * Somebody who plays has come to a battle: it waits to be fought in the world.
     *
     * @param battle id
     * @param until strategic tick up to which it is not decided without them
     */
    record HoldBattle(int battle, long until) implements StrategicCommand {
    }

    /**
     * A battle has been fought in the world.
     *
     * @param battle id
     * @param toll how it ended
     */
    record ConcludeBattle(int battle, Toll toll) implements StrategicCommand {
    }

    /**
     * Somebody of standing urges their crown to propose something to another. It is refused with the {@code Motive} that weighs
     * heaviest against it, after {@code ours:} or {@code theirs:} for whose it is.
     *
     * @param kingdom crown that is urged
     * @param other crown it is about
     * @param proposal what
     */
    record Counsel(KingdomId kingdom, KingdomId other, Proposal proposal) implements StrategicCommand {
    }

    /**
     * A house that is played comes by aether, or uses it up at a table of its own. What finds no room in its jars is lost.
     *
     * @param clan house
     * @param amount how much there is to be more of, or less if negative
     */
    record ShiftAether(ClanId clan, double amount) implements StrategicCommand {
    }

    /**
     * Something that has nothing to do with any crown comes over a settlement: some of its people are gone in the morning, and
     * the rest bar their doors.
     *
     * @param settlement where
     */
    record Scourge(SettlementId settlement) implements StrategicCommand {
    }
}
