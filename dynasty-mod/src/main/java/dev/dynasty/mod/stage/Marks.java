package dev.dynasty.mod.stage;

import dev.dynasty.mod.band.Raid;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.vault.Crown;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Sundered;
import dev.dynasty.terrain.Vault;
import dev.dynasty.terrain.people.Resident;
import java.util.Optional;
import net.minecraft.world.phys.Vec3;

/** Knows where the places of the stories are. */
public final class Marks {
    private Marks() {
    }

    /**
     * @param c campaign
     * @param mark name of a place in a quest
     * @return where it is just now; null if it has no place
     */
    public static Vec3 where(Campaign c, String mark) {
        Vault v = c.land().vault();
        return switch (mark) {
            case "chapel" -> point(spot(c.plan(c.homeland().home()), "chapel", "relic").orElseThrow());
            case "cael" -> point(spot(c.plan(c.homeland().home()), "longhouse", "floor").orElseThrow());
            case "keep" -> middle(c, c.homeland().castle());
            case "maud" -> person(c, c.homeland().home(), "reeve");
            case "smith" -> person(c, c.homeland().home(), mark);
            case "neighbour" -> person(c, c.homeland().neighbour(), "reeve");
            case "hob" -> Cast.here(mark) == null ? Vec3.atBottomCenterOf(Grounds.green(c)) : Cast.here(mark).position();
            case "thieves" -> Vec3.atBottomCenterOf(Grounds.thieves(c));
            case "raid" -> Raid.foremost().orElseGet(() -> person(c, c.homeland().neighbour(), "reeve"));
            case "stone_1", "stone_2", "stone_3" -> Vec3.atBottomCenterOf(Grounds.stone(c, mark.charAt(mark.length() - 1) - '0'));
            case "corvane" -> person(c, c.homeland().town(), "magister");
            case "captain" -> person(c, c.homeland().castle(), "captain");
            case "innkeeper", "merchant" -> person(c, c.homeland().town(), mark);
            case "shard_vault" -> thing(c, mark, Sundered.IMPERIAL);
            case "shard_barrow" -> thing(c, mark, Sundered.BARROW);
            case "shard_well" -> thing(c, mark, Sundered.WELL);
            case "vesper" -> thing(c, mark, Sundered.BARROW);
            case "archive" -> thing(c, "vesper_archive", Sundered.ARCHIVE);
            case "heart" -> thing(c, "", Sundered.HEART);
            case "heart_crown" -> thing(c, mark, Sundered.HEART);
            case "brooch" -> Cast.here("shard_lord") == null ? person(c, c.homeland().castle(), "lord") : Cast.here("shard_lord").position();
            case "rising" -> Raid.foremost().orElseGet(() -> person(c, c.homeland().home(), "reeve"));
            case "rook" -> hideout(c, c.homeland().camp());
            case "vane" -> hideout(c, c.homeland().den());
            case "vault" -> point(v.spot("step"));
            case "delve" -> DelveDirector.next(c).map(d -> point(d.step())).orElse(null);
            case "odo" -> point(v.spot("odo"));
            case "bell" -> point(v.spot("foe/bell/prelate"));
            default -> Scenery.where(c, mark);
        };
    }

    /** Something that lies at the end of a place under the land; its door as long as nobody is close enough for it to be there. */
    private static Vec3 thing(Campaign c, String name, Sundered part) {
        return Cast.here(name) != null ? Cast.here(name).position() : Crown.place(c, part) == null ? null : point(Crown.step(c, part));
    }

    /**
     * @param plan a settlement
     * @param building part of a building's name
     * @param kind what to look for in it
     * @return the first such place
     */
    static Optional<Spot> spot(SitePlan plan, String building, String kind) {
        for (SitePlan.Piece p : plan.pieces()) {
            if (p.blueprint().id().contains(building)) {
                for (Anchor a : p.blueprint().anchors()) {
                    if (a.kind().equals(kind)) {
                        return Optional.of(p.spot(a));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static Vec3 person(Campaign c, SettlementId home, String role) {
        Optional<Resident> who = c.folk(c.plan(home)).stream().filter(r -> r.role().equals(role)).findFirst();
        if (who.isPresent()) {
            HumanoidNpc npc = Townsfolk.find(home, who.get().slot());
            return npc != null ? npc.position() : point(Townsfolk.whereabouts(c, c.plan(home), who.get()).spot());
        }
        return middle(c, home);
    }

    private static Vec3 middle(Campaign c, SettlementId at) {
        SettlementSite s = c.sim().map().site(at);
        return new Vec3(s.x(), s.groundY(), s.z());
    }

    /**
     * @param c campaign
     * @param place position among the places of interest
     * @return where it is
     */
    static Vec3 hideout(Campaign c, int place) {
        PointOfInterest p = c.sim().map().pointsOfInterest().get(place);
        return Vec3.atBottomCenterOf(Footing.guess(p.x(), p.z()));
    }

    static Vec3 point(Spot s) {
        return new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5);
    }
}
