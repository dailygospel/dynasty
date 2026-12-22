package dev.dynasty.terrain;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.worldgen.SettlementSite;

/**
 * What world generation needs to know about a settlement, frozen when the campaign is opened.
 *
 * @param site place on the map
 * @param name display name
 * @param culture culture of its people
 * @param ruined whether it was destroyed before the campaign began
 */
public record SettlementInfo(SettlementSite site, String name, DynastyId culture, boolean ruined) {
}
