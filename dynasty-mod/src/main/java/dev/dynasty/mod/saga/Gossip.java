package dev.dynasty.mod.saga;

import dev.dynasty.content.Good;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** What people say when they talk about the world. All of it is true: it is read off the realms as they are today. */
final class Gossip {
    private static final double NEAR = 1500;
    private static final double RUMOUR = 3200;
    /** In how many ways people say each thing. The language file has them all, numbered from 1. */
    static final Map<String, Integer> WAYS = Map.ofEntries(
            Map.entry("mood.hunger", 6), Map.entry("mood.fear", 6), Map.entry("mood.anger", 6), Map.entry("mood.plenty", 8), Map.entry("mood.poor", 6),
            Map.entry("mood.well", 8), Map.entry("life.village", 8), Map.entry("life.town", 8), Map.entry("life.castle", 6), Map.entry("life.tax.light", 3),
            Map.entry("life.tax.standard", 3), Map.entry("life.tax.heavy", 3), Map.entry("life.spring", 3), Map.entry("life.summer", 3),
            Map.entry("life.autumn", 3), Map.entry("life.winter", 3), Map.entry("life.past", 3), Map.entry("dear", 4), Map.entry("danger.many", 3),
            Map.entry("danger.few", 3), Map.entry("danger.none", 3), Map.entry("delve.vault", 3), Map.entry("delve.barrow", 3), Map.entry("delve.mine", 3), Map.entry("delve.lair", 3), Map.entry("delve.well", 3), Map.entry("delve.crypt", 3), Map.entry("chat.night", 7), Map.entry("chat.town", 8), Map.entry("chat.village", 8),
            Map.entry("chat.castle", 5), Map.entry("chat.hurt", 4), Map.entry("chat.road", 5));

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
        names.put("owner", Townsfolk.styled(g.c, Townsfolk.holder(g.c, g.here)));
        Map<String, Supplier<Line>> sayings = Map.of("life", g::life, "mood", () -> g.fresh(g.mood()), "dear", () -> g.fresh(g.dear()), "gossip", g::gossip, "danger", () -> g.fresh(g.danger()), "realm", g::realm,
                "chat", () -> g.fresh(g.chat()), "tax", g::tax);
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
        String line = crowns == 0 ? rest == 1 ? "penny" : "pence" : rest != 0 ? "both" : crowns == 1 ? "crown" : "crowns";
        return Line.of("dynasty.money." + line, crowns == 0 ? rest : crowns, rest).nested();
    }

    /** Every way of saying one thing. */
    private static List<Line> ways(String what, Object... args) {
        return IntStream.rangeClosed(1, WAYS.get(what)).mapToObj(i -> Line.of("dynasty.gossip." + what + "." + i, args)).toList();
    }

    /** Picks something this player has not heard from anybody yet. Only when nothing is left does it all start over. */
    private Line fresh(List<Line> all) {
        Set<String> heard = hero.heard();
        List<Line> news = all.stream().filter(l -> !heard.contains(l.key())).toList();
        if (news.isEmpty()) {
            // The last thing said is remembered longest, and is not said twice running.
            String last = "";
            for (String k : heard) {
                last = all.stream().anyMatch(l -> l.key().equals(k)) ? k : last;
            }
            String latest = last;
            all.forEach(l -> heard.remove(l.key()));
            news = all.size() == 1 ? all : all.stream().filter(l -> !l.key().equals(latest)).toList();
        }
        Line said = news.get(hero.player().getRandom().nextInt(news.size()));
        heard.remove(said.key());
        heard.add(said.key());
        return said;
    }

    /** How life is here: how people fare, what sort of place it is, who takes the taxes, what the season brings and what they remember. */
    private Line life() {
        String owner = Townsfolk.styled(c, Townsfolk.holder(c, here));
        String season = CampaignDate.fromTick(c.sim().state().day() * CampaignDate.HOURS_PER_DAY).season().name().toLowerCase(Locale.ROOT);
        List<Line> all = new ArrayList<>(mood());
        all.addAll(ways("life." + town.type().name().toLowerCase(Locale.ROOT), town.name()));
        all.addAll(ways("life.tax." + town.tax().name().toLowerCase(Locale.ROOT), town.name(), owner));
        all.addAll(ways("life." + season, town.name()));
        if (outlaws().isPresent()) {
            all.addAll(danger());
        }
        c.sim().state().chronicle().reversed().stream().filter(e -> e.args().contains(town.name())).findFirst()
                .ifPresent(e -> all.addAll(ways("life.past", past(e), town.name())));
        return fresh(all);
    }

    private List<Line> mood() {
        String key = town.hunger() > 0.12 ? "hunger" : town.security() < 35 ? "fear" : town.loyalty() < 35 ? "anger" : town.prosperity() > 62 ? "plenty"
                : town.prosperity() < 32 ? "poor" : "well";
        return ways("mood." + key, town.name());
    }

    private static String good(Good g) {
        return "@dynasty.good." + g.id().path();
    }

    private List<Line> dear() {
        List<Good> goods = c.goods();
        Good dear = goods.stream().max(Comparator.comparingDouble(g -> town.market().price().get(g) / (double) g.basePrice())).orElseThrow();
        Good cheap = goods.stream().min(Comparator.comparingDouble(g -> town.market().price().get(g) / (double) g.basePrice())).orElseThrow();
        // Where the cheap good would sell best.
        var site = here.info().site();
        String where = c.land().plans().stream().filter(p -> p != here && !p.info().ruined())
                .filter(p -> Math.hypot(p.info().site().x() - site.x(), p.info().site().z() - site.z()) < NEAR * 1.4)
                .max(Comparator.comparingDouble(p -> c.settlement(p.info().site().id()).market().price().get(cheap)))
                .map(p -> p.info().name()).orElse(town.name());
        return ways("dear", good(dear), good(cheap), where);
    }

    private double far(PointOfInterest p) {
        return Math.hypot(p.x() - here.info().site().x(), p.z() - here.info().site().z());
    }

    private Optional<OutlawBand> outlaws() {
        List<PointOfInterest> places = c.sim().map().pointsOfInterest();
        return c.sim().state().outlaws().values().stream().filter(b -> b.strength() > 0 && far(places.get(b.hideout())) < NEAR)
                .max(Comparator.comparingInt(OutlawBand::strength));
    }

    /** The nearest place under the land that nobody has cleared yet, if people here would know of it. */
    private Optional<Delve> delve() {
        List<PointOfInterest> places = c.sim().map().pointsOfInterest();
        return c.land().delves().stream().filter(d -> far(places.get(d.place())) < NEAR && !DelveDirector.isCleared(c, d.place()))
                .min(Comparator.comparingDouble(d -> far(places.get(d.place()))));
    }

    private List<Line> danger() {
        List<PointOfInterest> places = c.sim().map().pointsOfInterest();
        return outlaws().map(b -> ways(b.strength() > 5 ? "danger.many" : "danger.few", places.get(b.hideout()).name(),
                        way(places.get(b.hideout())), b.strength()))
                .orElseGet(() -> ways("danger.none"));
    }

    private String way(PointOfInterest p) {
        double a = Math.toDegrees(Math.atan2(p.x() - here.info().site().x(), -(p.z() - here.info().site().z())));
        String[] names = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
        return "@dynasty.way." + names[Math.floorMod(Math.round((float) a / 45), 8)];
    }

    /** What the chronicle says, in whatever language the player reads. */
    private String past(ChronicleEntry e) {
        Map<String, String> names = new HashMap<>();
        for (int i = 0; i < e.args().size(); i++) {
            names.put(Integer.toString(i), e.args().get(i));
        }
        return Line.fill("dynasty.chronicle." + e.kind().key(), c.sim().content().text().get(e.kind().key()), names).nested();
    }

    private Line realm() {
        StateView s = c.sim().state();
        var kingdom = s.kingdoms().get(s.kingdomOf(town));
        long holdings = s.settlements().values().stream().filter(x -> !x.ruined() && s.kingdomOf(x).equals(kingdom.id())).count();
        List<ChronicleEntry> past = s.chronicle();
        String last = past.isEmpty() ? "" : past(past.get(past.size() - 1));
        return Line.of("dynasty.gossip.realm", kingdom.name(), Townsfolk.styled(c, s.lords().get(kingdom.ruler())), holdings, last);
    }

    private Line gossip() {
        StateView s = c.sim().state();
        var map = c.sim().map();
        List<Line> all = new ArrayList<>();
        for (Party p : s.parties().values()) {
            if (p.marching()) {
                double[] at = p.position(map, 0);
                if (Math.hypot(at[0] - here.info().site().x(), at[1] - here.info().site().z()) < RUMOUR) {
                    all.add(Line.of("dynasty.gossip.party", Townsfolk.styled(c, s.lords().get(p.leader())), p.soldiers(), hero.name(p.goal())));
                }
            }
        }
        for (Host h : s.hosts().values()) {
            // Everybody knows somebody who was called up.
            if (h.stage() != Host.Stage.HOMEWARD && (h.crown().equals(s.kingdomOf(town)) || h.against().equals(s.kingdomOf(town)))) {
                Line news = Line.of("dynasty.gossip.host." + h.stage().name().toLowerCase(Locale.ROOT), s.kingdoms().get(h.crown()).name(), h.called().size(),
                        hero.name(h.goal()), s.kingdoms().get(h.against()).name());
                all.add(news);
                all.add(news);
            }
        }
        all.add(fresh(danger()));
        delve().ifPresent(d -> {
            // What lies under a hill is a better story than any price.
            Line tale = fresh(ways("delve." + d.kind(), map.pointsOfInterest().get(d.place()).name(), way(map.pointsOfInterest().get(d.place()))));
            all.add(tale);
            all.add(tale);
        });
        all.add(fresh(dear()));
        List<ChronicleEntry> past = s.chronicle();
        for (int i = Math.max(0, past.size() - 5); i < past.size(); i++) {
            all.add(Line.of("dynasty.gossip.chronicle", past(past.get(i))));
        }
        return all.get(hero.player().getRandom().nextInt(all.size()));
    }

    private Line tax() {
        return Line.of("dynasty.fief.tax." + town.tax().name().toLowerCase(Locale.ROOT));
    }

    private List<Line> chat() {
        String when = c.isNight() ? "night" : hero.here() != null ? town.type().name().toLowerCase(Locale.ROOT) : hero.player().getHealth() < hero.player().getMaxHealth() * 0.5 ? "hurt" : "road";
        return ways("chat." + when);
    }
}
