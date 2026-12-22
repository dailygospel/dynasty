package dev.dynasty.content;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.Season;
import java.util.List;

/**
 * A trade good.
 *
 * @param id stable id
 * @param index dense index within this content set; never saved, only used for array access
 * @param category category
 * @param basePrice price in pence (100 pence = 1 crown) when stock exactly covers demand
 * @param coverDays days of demand a healthy market keeps in stock
 * @param perCapita units one person wants per day (non-food uses)
 * @param perSoldier units one garrison soldier wants per day
 * @param courtShare share of noble court spending that goes to this good
 * @param nutrition person-days of food per unit; 0 if not food
 * @param spoilage fraction of stock lost per day
 * @param seasonYield raw production multiplier per {@link Season}, in season order
 */
public record Good(DynastyId id, int index, GoodCategory category, long basePrice, double coverDays, double perCapita,
                   double perSoldier, double courtShare, double nutrition, double spoilage, List<Double> seasonYield) {
    /** Defensive copy. */
    public Good {
        seasonYield = List.copyOf(seasonYield);
    }

    /** @return whether people can eat it */
    public boolean isFood() {
        return nutrition > 0;
    }

    /**
     * @param season season
     * @return production multiplier in that season
     */
    public double yieldIn(Season season) {
        return seasonYield.get(season.ordinal());
    }
}
