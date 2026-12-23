package dev.dynasty.strategy.realm;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.economy.Market;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementType;

/**
 * The living state of a settlement. Its place on the map is the matching
 * {@link dev.dynasty.strategy.worldgen.SettlementSite}.
 *
 * @param id id, shared with its site
 * @param type type
 * @param name display name
 * @param culture culture of its people
 * @param owner clan that holds it
 * @param ruined whether it was destroyed; a ruin has no people, goods or coin
 * @param population civilians
 * @param garrison soldiers
 * @param prosperity 0..100
 * @param loyalty 0..100 towards its owner
 * @param security 0..100
 * @param hunger share of today's food need that went unmet, 0..1
 * @param tax tax policy
 * @param purse pence held by its people
 * @param market stores and prices
 */
public record Settlement(SettlementId id, SettlementType type, String name, DynastyId culture, ClanId owner,
                         boolean ruined, int population, int garrison, double prosperity, double loyalty,
                         double security, double hunger, TaxPolicy tax, long purse, Market market) {
    /** @return civilians who would take up arms to defend their homes */
    public int militia() {
        return (int) (population * (0.04 + 0.0008 * loyalty));
    }

    /**
     * @param clan new owner
     * @return updated settlement; a new master is met with suspicion
     */
    Settlement withOwner(ClanId clan) {
        return new Settlement(id, type, name, culture, clan, ruined, population, garrison, prosperity,
                Math.max(15, loyalty - 20), security, hunger, tax, purse, market);
    }

    /**
     * @param policy new tax policy
     * @return updated settlement
     */
    public Settlement withTax(TaxPolicy policy) {
        return new Settlement(id, type, name, culture, owner, ruined, population, garrison, prosperity, loyalty,
                security, hunger, policy, purse, market);
    }

    /**
     * Applies one day of economic change.
     *
     * @param people civilians
     * @param soldiers garrison
     * @param newProsperity prosperity
     * @param newLoyalty loyalty
     * @param newSecurity security
     * @param newHunger hunger
     * @param pence purse
     * @param stores market
     * @return updated settlement
     */
    public Settlement withEconomy(int people, int soldiers, double newProsperity, double newLoyalty, double newSecurity,
                                  double newHunger, long pence, Market stores) {
        return new Settlement(id, type, name, culture, owner, ruined, people, soldiers, newProsperity, newLoyalty,
                newSecurity, newHunger, tax, pence, stores);
    }

    /**
     * @param pence purse
     * @param stores market
     * @return updated settlement
     */
    public Settlement withTrade(long pence, Market stores) {
        return new Settlement(id, type, name, culture, owner, ruined, population, garrison, prosperity, loyalty, security, hunger,
                tax, pence, stores);
    }

    /**
     * @param change what is added to security
     * @return updated settlement
     */
    public Settlement withSafer(double change) {
        return new Settlement(id, type, name, culture, owner, ruined, population, garrison, prosperity, loyalty,
                Math.clamp(security + change, 0.0, 100.0), hunger, tax, purse, market);
    }

    /**
     * @param dead people who will not come back from a war
     * @return updated settlement; somebody always stays to light the fires
     */
    public Settlement withFewer(int dead) {
        return new Settlement(id, type, name, culture, owner, ruined, Math.max(Math.min(population, 20), population - dead), garrison, prosperity, loyalty,
                security, hunger, tax, purse, market);
    }

    Settlement razed(Market empty) {
        return new Settlement(id, type, name, culture, owner, true, 0, 0, 0, 0, 0, 0, tax, 0, empty);
    }
}
