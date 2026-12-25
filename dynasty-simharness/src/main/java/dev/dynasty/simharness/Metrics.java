package dev.dynasty.simharness;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Good;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Collects balance metrics while a world runs. */
final class Metrics {
    private final GameContent content;
    private final Map<String, Double> sums = new TreeMap<>();
    private final double[] price;
    private final double[] atCeiling;
    private double peak;
    private int samples;
    private int townSamples;
    private double firstPopulation = -1;

    Metrics(GameContent content) {
        this.content = content;
        this.price = new double[content.goods().size()];
        this.atCeiling = new double[content.goods().size()];
    }

    void sample(StateView s) {
        samples++;
        double people = 0;
        double hungry = 0;
        for (SettlementType type : SettlementType.values()) {
            String key = type.name().toLowerCase(java.util.Locale.ROOT);
            List<Settlement> all = s.settlements().values().stream().filter(t -> !t.ruined() && t.type() == type).toList();
            for (Settlement t : all) {
                people += t.population();
                hungry += t.hunger() * t.population();
                add(key + ".population", (double) t.population() / all.size());
                add(key + ".prosperity", t.prosperity() / all.size());
                add(key + ".loyalty", t.loyalty() / all.size());
                add(key + ".security", t.security() / all.size());
                add(key + ".garrison", (double) t.garrison() / all.size());
                add(key + ".purse_per_head", t.purse() / 100.0 / Math.max(1, t.population()) / all.size());
                if (type == SettlementType.TOWN) {
                    townSamples++;
                    for (Good g : content.goods()) {
                        double r = (double) t.market().price().get(g) / g.basePrice();
                        price[g.index()] += r;
                        atCeiling[g.index()] += r > 3.9 ? 1 : 0;
                    }
                }
            }
        }
        if (firstPopulation < 0) {
            firstPopulation = people;
        }
        peak = Math.max(peak, s.standingKingdoms().stream().mapToDouble(k -> s.share(k.id())).max().orElse(0));
        add("sieges", s.sieges().size());
        add("open_wars", s.wars().values().stream().filter(w -> w.open()).count());
        add("treaties", s.treaties().size());
        add("weariness", s.weariness().values().stream().mapToDouble(d -> d).sum() / s.standingKingdoms().size());
        add("hunger", hungry / people);
        add("clan_treasury", s.clans().values().stream().filter(c -> !c.extinct()).mapToLong(Clan::treasury).average()
                .orElse(0) / 100);
        add("crown_treasury", s.standingKingdoms().stream().mapToLong(Kingdom::treasury).average().orElse(0) / 100);
        add("clans", s.clans().values().stream().filter(c -> !c.extinct()).count());
        add("nobles", s.living().size());
    }

    private void add(String key, double v) {
        sums.merge(key, v, Double::sum);
    }

    Map<String, Double> finish(Simulation sim) {
        Map<String, Double> out = new TreeMap<>();
        sums.forEach((k, v) -> out.put(k, v / samples));
        for (Good g : content.goods()) {
            out.put("price." + g.id().path(), price[g.index()] / townSamples);
            out.put("ceiling." + g.id().path(), atCeiling[g.index()] / townSamples);
        }
        StateView s = sim.state();
        double people = s.settlements().values().stream().mapToInt(Settlement::population).sum();
        out.put("population_growth", people / firstPopulation);
        out.put("kingdoms", (double) s.standingKingdoms().size());
        out.put("regions", (double) sim.map().regions().size());
        out.put("settlements", (double) s.settlements().size());
        out.put("ruins", (double) s.settlements().values().stream().filter(Settlement::ruined).count());
        out.put("smallest_town", s.settlements().values().stream().filter(t -> t.type() == SettlementType.TOWN)
                .mapToInt(Settlement::population).min().orElse(0) * 1.0);
        out.put("smallest_castle", s.settlements().values().stream().filter(t -> t.type() == SettlementType.CASTLE && !t.ruined())
                .mapToInt(Settlement::population).min().orElse(0) * 1.0);
        double total = s.settlements().values().stream().filter(t -> !t.ruined()).mapToInt(t -> t.type().weight()).sum();
        out.put("peak_realm_share", peak);
        out.put("largest_realm_share", s.standingKingdoms().stream().mapToDouble(k -> s.holdings(k.id()).stream()
                .mapToInt(t -> t.type().weight()).sum()).max().orElse(0) / total);
        for (ChronicleKind k : ChronicleKind.values()) {
            out.put("events." + k.key(), (double) s.chronicle().stream().filter(e -> e.kind() == k).count());
            // What has happened since the campaign began, not what the chronicles of old tell.
            out.put("live." + k.key(), (double) s.chronicle().stream().filter(e -> e.kind() == k && e.day() > 0).count());
        }
        return out;
    }
}
