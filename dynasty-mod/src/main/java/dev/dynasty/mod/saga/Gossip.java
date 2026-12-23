package dev.dynasty.mod.saga;

import dev.dynasty.content.Good;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** What people say when they talk about the world. All of it is true: it is read off the realms as they are today. */
final class Gossip {
    private static final double NEAR = 1500;
    private static final double RUMOUR = 3200;

    private final Hero hero;
    private final Campaign c;
    private final SitePlan here;
    private final Settlement town;

    private Gossip(Hero hero) {
        this.hero = hero;
        this.c = hero.campaign();
        SitePlan at = hero.here();
        this.here = at != null ? at : c.plan(c.homeland().home());
        this.town = c.settlement(here.info().site().id());
    }

    /**
     * Fills in what a sentence needs, and remembers it for as long as the conversation lasts.
     *
     * @param hero who listens
     * @param names names so far
     * @param said what was said earlier in the conversation
     * @param text sentence with names in braces
     */
    static void fill(Hero hero, Map<String, String> names, Map<String, String> said, String text) {
        Gossip g = new Gossip(hero);
        names.put("here", g.here.info().name());
        names.put("owner", Townsfolk.holder(g.c, g.here).name());
        Map<String, Supplier<Line>> sayings = Map.of("mood", g::mood, "dear", g::dear, "gossip", g::gossip, "danger", g::danger, "realm", g::realm,
                "chat", g::chat, "tax", g::tax);
        sayings.forEach((k, v) -> {
            if (text.contains("{" + k + "}")) {
                names.put(k, said.computeIfAbsent(k, x -> v.get().nested()));
            }
        });
    }

    /**
     * @param pence an amount
     * @return it in crowns and pence, as people write it
     */
    static String money(long pence) {
        long crowns = pence / 100;
        long rest = pence % 100;
        String line = rest == 0 ? "crowns" : crowns == 0 ? "pence" : "both";
        return Line.of("dynasty.money." + line, line.equals("pence") ? rest : crowns, rest).nested();
    }

    private Line mood() {
        String key = town.hunger() > 0.12 ? "hunger" : town.security() < 35 ? "fear" : town.loyalty() < 35 ? "anger" : town.prosperity() > 62 ? "plenty"
                : town.prosperity() < 32 ? "poor" : "well";
        return Line.of("dynasty.gossip.mood." + key, town.name());
    }

    private static String good(Good g) {
        return "@dynasty.good." + g.id().path();
    }

    private Line dear() {
        List<Good> goods = c.goods();
        Good dear = goods.stream().max(Comparator.comparingDouble(g -> town.market().price().get(g) / (double) g.basePrice())).orElseThrow();
        Good cheap = goods.stream().min(Comparator.comparingDouble(g -> town.market().price().get(g) / (double) g.basePrice())).orElseThrow();
        // Where the cheap good would sell best.
        var site = here.info().site();
        String where = c.land().plans().stream().filter(p -> p != here && !p.info().ruined())
                .filter(p -> Math.hypot(p.info().site().x() - site.x(), p.info().site().z() - site.z()) < NEAR * 1.4)
                .max(Comparator.comparingDouble(p -> c.settlement(p.info().site().id()).market().price().get(cheap)))
                .map(p -> p.info().name()).orElse(town.name());
        return Line.of("dynasty.gossip.dear", good(dear), good(cheap), where);
    }

    private double far(PointOfInterest p) {
        return Math.hypot(p.x() - here.info().site().x(), p.z() - here.info().site().z());
    }

    private Line danger() {
        List<PointOfInterest> places = c.sim().map().pointsOfInterest();
        return c.sim().state().outlaws().values().stream().filter(b -> b.strength() > 0 && far(places.get(b.hideout())) < NEAR)
                .max(Comparator.comparingInt(OutlawBand::strength))
                .map(b -> Line.of(b.strength() > 5 ? "dynasty.gossip.danger.many" : "dynasty.gossip.danger.few", places.get(b.hideout()).name(),
                        way(places.get(b.hideout())), b.strength()))
                .orElse(Line.of("dynasty.gossip.danger.none"));
    }

    private String way(PointOfInterest p) {
        double a = Math.toDegrees(Math.atan2(p.x() - here.info().site().x(), -(p.z() - here.info().site().z())));
        String[] names = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
        return "@dynasty.way." + names[Math.floorMod(Math.round((float) a / 45), 8)];
    }

    private Line realm() {
        StateView s = c.sim().state();
        var kingdom = s.kingdoms().get(s.kingdomOf(town));
        long holdings = s.settlements().values().stream().filter(x -> !x.ruined() && s.kingdomOf(x).equals(kingdom.id())).count();
        List<ChronicleEntry> past = s.chronicle();
        String last = past.isEmpty() ? "" : past.get(past.size() - 1).describe(c.sim().content());
        return Line.of("dynasty.gossip.realm", kingdom.name(), s.lords().get(kingdom.ruler()).name(), holdings, last);
    }

    private Line gossip() {
        StateView s = c.sim().state();
        var map = c.sim().map();
        List<Line> all = new ArrayList<>();
        for (Party p : s.parties().values()) {
            if (p.marching()) {
                double[] at = p.position(map, 0);
                if (Math.hypot(at[0] - here.info().site().x(), at[1] - here.info().site().z()) < RUMOUR) {
                    all.add(Line.of("dynasty.gossip.party", s.lords().get(p.leader()).name(), p.soldiers(), hero.name(p.goal())));
                }
            }
        }
        for (Host h : s.hosts().values()) {
            // Everybody knows somebody who was called up.
            if (h.stage() != Host.Stage.HOMEWARD && (h.crown().equals(s.kingdomOf(town)) || h.against().equals(s.kingdomOf(town)))) {
                Line news = Line.of("dynasty.gossip.host." + h.stage().name().toLowerCase(java.util.Locale.ROOT), s.kingdoms().get(h.crown()).name(), h.called().size(),
                        hero.name(h.goal()), s.kingdoms().get(h.against()).name());
                all.add(news);
                all.add(news);
            }
        }
        all.add(danger());
        all.add(dear());
        List<ChronicleEntry> past = s.chronicle();
        for (int i = Math.max(0, past.size() - 5); i < past.size(); i++) {
            all.add(Line.of("dynasty.gossip.chronicle", past.get(i).describe(c.sim().content())));
        }
        return all.get(hero.player().getRandom().nextInt(all.size()));
    }

    private Line tax() {
        return Line.of("dynasty.fief.tax." + town.tax().name().toLowerCase(java.util.Locale.ROOT));
    }

    private Line chat() {
        String when = c.isNight() ? "night" : hero.here() != null ? "town" : hero.player().getHealth() < hero.player().getMaxHealth() * 0.5 ? "hurt" : "road";
        return Line.of("dynasty.gossip.chat." + when + "." + (1 + hero.player().getRandom().nextInt(3)));
    }
}
