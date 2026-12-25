package dev.dynasty.mod.saga;

import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.stage.Cues;
import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.holding.Boons;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.magic.Arcana;
import dev.dynasty.strategy.magic.Rite;
import dev.dynasty.strategy.magic.Ritual;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.CrownCommand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** What a crown of the player's does with aether: the rituals it can hold, and what becomes of them. */
final class Rites {
    /** What it costs somebody's good name to curse a field. */
    private static final int SHAME = -10;
    /** How many parts of each enemy's land one can choose from. */
    private static final int FIELDS = 3;
    private static final String BEGUN = "rite/begun/";
    private static final String HELD = "rite/held/";

    private Rites() {
    }

    private static StateView world(Hero hero) {
        return hero.campaign().sim().state();
    }

    private static Arcana arcana(Hero hero) {
        return hero.campaign().sim().arcana();
    }

    /**
     * @param hero a player
     * @return aether their house has
     */
    static double aether(Hero hero) {
        var own = Court.own(hero);
        return own == null ? 0 : world(hero).aether().getOrDefault(own.id(), 0.0);
    }

    private static Optional<Ritual> held(Hero hero, KingdomId k, String id) {
        return world(hero).rituals().stream().filter(r -> r.by().equals(k) && r.rite().equals(id)).findFirst();
    }

    /** Has the magisters begin. */
    static void begin(Hero hero, Kingdom k, String id, Optional<SettlementId> at) {
        Rite r = arcana(hero).rites().get(id);
        var st = hero.saga().standing();
        if (r == null || st.influence() < r.influence() || !hero.campaign().sim().apply(new CrownCommand.Invoke(k.id(), id, at)).accepted()) {
            return;
        }
        st.influence(-r.influence());
        if (r.curse()) {
            st.honour(SHAME);
        }
        hero.saga().flags().add(BEGUN + id);
        hero.notice("rite", Line.of("dynasty.rite.begun", "@dynasty.rite." + id), Line.of("dynasty.rite.begun.text", world(hero).settlements().get(Arcana.seat(world(hero), k.rulingClan()).orElseThrow()).name(), r.gathers()));
        Cues.play(hero, "rite_" + id, null);
    }

    /** Tells the player when a ritual begins to work, fades or fails. */
    static void daily(Hero hero, Kingdom k) {
        Set<String> flags = hero.saga().flags();
        for (String id : arcana(hero).rites().keySet()) {
            Ritual r = k == null ? null : held(hero, k.id(), id).orElse(null);
            String name = "@dynasty.rite." + id;
            if (flags.contains(BEGUN + id) && (r == null || r.works(world(hero).day()))) {
                flags.remove(BEGUN + id);
                if (r == null) {
                    hero.notice("lost", Line.of("dynasty.rite.broken", name), Line.of("dynasty.rite.broken.text"));
                } else {
                    flags.add(HELD + id);
                    hero.notice("rite", Line.of("dynasty.rite.held", name), Line.of("dynasty.rite." + id + ".held"));
                    Cues.play(hero, "rite_" + id, null);
                }
            } else if (r == null && flags.remove(HELD + id)) {
                hero.notice("rite", Line.of("dynasty.rite.over", name), Line.NONE);
            }
        }
    }

    /** Parts of enemy land that a curse could fall on, each named after the greatest place in it. */
    private static List<Topics.Land> fields(Hero hero, Kingdom k) {
        StateView s = world(hero);
        List<Topics.Land> out = new ArrayList<>();
        s.wars().keySet().stream().filter(p -> p.a().equals(k.id()) || p.b().equals(k.id())).map(p -> p.a().equals(k.id()) ? p.b() : p.a()).forEach(foe -> {
            Set<Object> seen = new HashSet<>();
            s.holdings(foe).stream().filter(h -> !h.ruined()).sorted(Comparator.comparingInt((Settlement h) -> -h.type().weight()).thenComparing(Settlement::id))
                    .filter(h -> seen.add(hero.campaign().sim().map().site(h.id()).region())).limit(FIELDS)
                    .forEach(h -> out.add(new Topics.Land(h.id().value(), h.name(), s.kingdoms().get(foe).name())));
        });
        return out;
    }

    /**
     * @param b what something changes in a holding
     * @return the same by name, without what stays as it is
     */
    static Map<String, Double> effects(Boons b) {
        Map<String, Double> m = new TreeMap<>();
        for (Boon x : Boon.values()) {
            if (b.get(x) != 0) {
                m.put(x.key(), b.get(x));
            }
        }
        return m;
    }

    /** @return what the page of the crown says about aether and rituals */
    static Topics.Arcane page(Hero hero, Kingdom k) {
        StateView s = world(hero);
        ClanId own = k.rulingClan();
        List<Topics.Land> fields = fields(hero, k);
        List<Topics.Ritual> all = new ArrayList<>();
        for (Rite r : arcana(hero).rites().values()) {
            Ritual now = held(hero, k.id(), r.id()).orElse(null);
            String stage = now == null ? "" : now.works(s.day()) ? "works" : "gathers";
            long left = now == null ? 0 : (now.works(s.day()) ? now.ends() : now.wakes()) - s.day();
            Optional<SettlementId> at = r.curse() ? fields.stream().findFirst().map(f -> new SettlementId(f.id())) : Optional.empty();
            all.add(new Topics.Ritual(r.id(), r.aether(), r.influence(), r.gathers(), r.lasts(), r.curse(), stage, (int) Math.max(1, left), arcana(hero).refusal(s, k.id(), r.id(), at), effects(r.boons())));
        }
        return new Topics.Arcane(aether(hero), arcana(hero).room(s, own), arcana(hero).flow(s, own), all, fields);
    }
}
