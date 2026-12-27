package dev.dynasty.mod.saga;

import dev.dynasty.content.Trait;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.rpg.Saga;
import dev.dynasty.rpg.standing.Opinion;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.standing.Standing;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.rpg.work.Errands;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Fiefs;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** How a player gets on with lords and crowns, and what comes of it: pay, oaths, land and taxes. */
final class Court {
    /** Remembers that a crown owes the player land it did not have to give when they knelt. */
    private static final String PROMISED = "fief_promised";
    /** Honour for work done as agreed, and lost for work dropped. */
    private static final int KEPT = 1;
    private static final int DROPPED = -2;
    /** What a lord thinks of somebody who saw to an errand of theirs, or did not. */
    private static final int GRATEFUL = 9;
    /** What the Crown of Ley on somebody's head is worth to every lord there is. */
    private static final int ANOINTED = 18;
    private static final int LET_DOWN = -6;

    private Court() {
    }

    // ---- who is who

    private static StateView world(Hero hero) {
        return hero.campaign().sim().state();
    }

    static Lord lord(Hero hero, LordId id) {
        return world(hero).lords().get(id);
    }

    static Clan house(Hero hero, LordId id) {
        return world(hero).clans().get(lord(hero, id).clan());
    }

    /** @return the player's own house; null before they swore fealty */
    static Clan own(Hero hero) {
        Standing s = hero.saga().standing();
        return s.isSworn() ? world(hero).clans().get(new ClanId(s.clan())) : null;
    }

    /** @return land the player holds */
    static List<Settlement> fiefs(Hero hero) {
        Clan c = own(hero);
        return c == null ? List.of() : world(hero).holdings(c.id());
    }

    private static boolean same(Hero hero, LordId id) {
        return house(hero, id).kingdom().value() == hero.saga().standing().crown();
    }

    static int opinion(Hero hero, LordId id) {
        Standing s = hero.saga().standing();
        int plain = Opinion.of(s.regard(id.value()), lord(hero, id).traits(), s.honour(), hero.sheet().renown(), same(hero, id));
        // It is the oldest crown there is, and somebody wears it again.
        return hero.saga().flags().contains("crown_worn") ? Math.min(100, plain + ANOINTED) : plain;
    }

    // ---- what is the case

    /**
     * @param subject something only true of the lord one speaks to
     * @param id that lord
     * @return its value; NaN if it is not about them
     */
    static double value(Hero hero, LordId id, String subject) {
        if (subject.equals("relation")) {
            return opinion(hero, id);
        }
        if (subject.startsWith("trait:")) {
            return lord(hero, id).traits().contains(Trait.valueOf(subject.substring(6).toUpperCase(Locale.ROOT))) ? 1 : 0;
        }
        return switch (subject) {
            case "crown:same" -> same(hero, id) ? 1 : 0;
            case "crown:castle" -> seat(hero, house(hero, id).kingdom(), SettlementType.CASTLE).isPresent() ? 1 : 0;
            case "crown:town" -> seat(hero, house(hero, id).kingdom(), SettlementType.TOWN).isPresent() ? 1 : 0;
            case "crown:land" -> land(hero, house(hero, id).kingdom()).isPresent() ? 1 : 0;
            case "work:lord" -> Counters.due(hero, house(hero, id)).size();
            case "lord:match" -> Throne.match(hero, id) != null ? 1 : 0;
            case "lord:matchmaker" -> Throne.isMatchmaker(hero, id) ? 1 : 0;
            case "lord:willing" -> Throne.isWilling(hero, id) ? 1 : 0;
            case "lord:met" -> hero.saga().standing().acquaintances().containsKey(id.value()) ? 1 : 0;
            case "lord:road" -> world(hero).parties().get(id) instanceof Party p && p.marching() ? 1 : 0;
            case "lord:errand" -> errand(hero, id).filter(w -> free(hero, w)).isPresent() ? 1 : 0;
            case "lord:brooch" -> id.equals(Townsfolk.holder(hero.campaign(), hero.campaign().plan(hero.campaign().homeland().castle())).id()) ? 1 : 0;
            case "lord:gifted" -> hero.saga().isSpent("gift/" + id.value(), hero.campaign().day()) ? 1 : 0;
            default -> Double.NaN;
        };
    }

    private static Optional<Contract> errand(Hero hero, LordId id) {
        return Errands.of(hero.campaign().sim(), house(hero, id).id(), hero.campaign().goods(), hero.campaign().told());
    }

    private static boolean free(Hero hero, Contract w) {
        return !hero.saga().took(w.id()) && hero.saga().contracts().size() < Saga.CONTRACTS;
    }

    // ---- what they say

    /** Names of the player's place in the realm. */
    static void names(Hero hero, Map<String, String> m) {
        StateView s = world(hero);
        Standing st = hero.saga().standing();
        Clan own = own(hero);
        m.put("myhouse", own != null ? own.name() : houseName(hero));
        List<Settlement> land = fiefs(hero);
        m.put("fief", land.isEmpty() ? Line.of("dynasty.fief.promised").nested() : land.stream().map(Settlement::name).collect(Collectors.joining(", ")));
        m.put("chest", Gossip.money(own == null ? 0 : own.treasury()));
        m.put("retainer", Gossip.money(Standing.retainer(hero.saga().company().soldiers())));
        m.put("friends", Throne.friendsSay(hero).nested());
        if (st.crown() >= 0) {
            m.put("liege", s.kingdoms().get(new KingdomId(st.crown())).name());
        }
    }

    /** Names of the lord one speaks to. */
    static void names(Hero hero, LordId id, Map<String, String> m) {
        Clan house = house(hero, id);
        Kingdom k = world(hero).kingdoms().get(house.kingdom());
        m.put("self", lord(hero, id).name());
        m.put("house", house.name());
        m.put("crown", k.name());
        m.put("ruler", lord(hero, k.ruler()).name());
        m.putIfAbsent("liege", k.name());
        String self = trait(lord(hero, id));
        String mood = Opinion.mood(opinion(hero, id)).name().toLowerCase(Locale.ROOT);
        m.put("greeting", Line.of("dynasty.lord.greeting." + self + "." + mood, m.get("player")).nested());
        m.put("stance", Throne.stance(hero, id).nested());
        Lord match = Throne.match(hero, id);
        m.put("match", match == null ? "" : match.name());
        m.put("matches", Throne.matches(hero).nested());
        m.put("nature", Line.of("dynasty.lord.nature." + self).nested());
        Optional<Contract> w = errand(hero, id);
        m.put("errand", (w.isEmpty() ? Line.of("dynasty.lord.errand.none") : hero.saga().took(w.get().id()) ? Line.of("dynasty.lord.errand.taken")
                : hero.saga().contracts().size() >= Saga.CONTRACTS ? Line.of("dynasty.lord.errand.busy")
                : w.get().kind() == Contract.Kind.CLEAR ? Line.of("dynasty.lord.errand.clear", Counters.hideout(hero, w.get()).name(),
                hero.name(new SettlementId(w.get().from())), w.get().units(), Gossip.money(w.get().pay()))
                : Line.of("dynasty.lord.errand.fetch", w.get().units(), "@dynasty.good." + DynastyId.parse(w.get().good()).path(),
                        hero.name(new SettlementId(w.get().to())), Gossip.money(w.get().pay()))).nested());
    }

    /** What strikes one first about somebody: their loudest trait. */
    private static String trait(Lord l) {
        List<Trait> loud = List.of(Trait.CRUEL, Trait.WRATHFUL, Trait.GREEDY, Trait.HONOURABLE, Trait.GENEROUS, Trait.AMBITIOUS, Trait.SCHOLARLY, Trait.CAUTIOUS, Trait.PATIENT);
        return loud.stream().filter(l.traits()::contains).findFirst().map(t -> t.name().toLowerCase(Locale.ROOT)).orElse("patient");
    }

    /** A wanderer's house is called by their own last name, and after the village they come from if they have only one. */
    private static String houseName(Hero hero) {
        if (!hero.isMade()) {
            return "";
        }
        String name = hero.sheet().name().strip();
        return name.contains(" ") ? name.substring(name.lastIndexOf(' ') + 1) : hero.name(hero.campaign().homeland().home());
    }

    // ---- what is done

    static void relation(Hero hero, LordId id, int change) {
        if (change == 0) {
            return;
        }
        hero.saga().standing().regard(id.value(), change);
        hero.notice(change > 0 ? "favour" : "slight", Line.of(change > 0 ? "dynasty.notice.relation.up" : "dynasty.notice.relation.down", lord(hero, id).name()),
                Line.of("dynasty.notice.relation.text", change > 0 ? "+" + change : "" + change, opinion(hero, id)));
    }

    /** Word of it gets around: whoever rules one people, and everybody of it who has met the player, thinks better or worse of them. */
    static void favour(Hero hero, String culture, int change) {
        var state = world(hero);
        java.util.Set<Integer> who = new java.util.HashSet<>(hero.saga().standing().acquaintances().keySet());
        state.kingdoms().values().stream().filter(k -> k.culture().path().equals(culture)).forEach(k -> who.add(k.ruler().value()));
        who.removeIf(n -> {
            var lord = state.lords().get(new LordId(n));
            return lord == null || !lord.alive() || !state.clans().get(lord.clan()).culture().path().equals(culture);
        });
        who.forEach(n -> hero.saga().standing().regard(n, change));
        if (!who.isEmpty()) {
            hero.notice(change > 0 ? "favour" : "slight", Line.of(change > 0 ? "dynasty.notice.favour.up" : "dynasty.notice.favour.down", Line.of("dynasty.culture." + culture + ".people").nested()),
                    Line.of("dynasty.notice.favour.text", change > 0 ? "+" + change : "" + change));
        }
    }

    static void gift(Hero hero, LordId id, int crowns) {
        if (!hero.coin(-100L * crowns)) {
            return;
        }
        world(hero).holdings(house(hero, id).id()).stream().findFirst().ifPresent(s -> hero.campaign().sim().apply(new StrategicCommand.Spend(s.id(), 100L * crowns)));
        hero.saga().spend("gift/" + id.value(), hero.campaign().day());
        relation(hero, id, Opinion.gift(lord(hero, id).traits(), crowns));
    }

    static void accept(Hero hero, LordId id) {
        errand(hero, id).filter(w -> free(hero, w) && hero.saga().accept(w))
                .ifPresent(w -> hero.notice("work", Counters.title(hero, w), Counters.text(hero, w)));
    }

    static void enlist(Hero hero, LordId id) {
        KingdomId k = house(hero, id).kingdom();
        hero.saga().standing().enlist(k.value(), hero.campaign().day());
        hero.notice("crown", Line.of("dynasty.notice.enlisted", world(hero).kingdoms().get(k).name()),
                Line.of("dynasty.notice.enlisted.text", Gossip.money(Standing.retainer(hero.saga().company().soldiers()))));
    }

    static void discharge(Hero hero) {
        Standing s = hero.saga().standing();
        if (!s.isHired()) {
            return;
        }
        String crown = world(hero).kingdoms().get(new KingdomId(s.crown())).name();
        int cost = s.discharge(hero.campaign().day());
        hero.notice(cost > 0 ? "lost" : "crown", Line.of("dynasty.notice.discharged", crown), cost > 0 ? Line.of("dynasty.notice.honour.down", cost) : Line.NONE);
    }

    static void swear(Hero hero, LordId id) {
        var sim = hero.campaign().sim();
        Standing s = hero.saga().standing();
        Kingdom k = world(hero).kingdoms().get(house(hero, id).kingdom());
        ClanId house;
        if (s.isCrowned()) {
            return;
        }
        if (s.isSworn()) {
            house = new ClanId(s.clan());
            if (!sim.apply(new StrategicCommand.ChangeFealty(house, k.id())).accepted()) {
                return;
            }
        } else {
            if (!sim.apply(new StrategicCommand.SwearFealty(hero.sheet().name(), false, houseName(hero), DynastyId.parse(hero.sheet().culture()), k.id())).accepted()) {
                return;
            }
            house = world(hero).clans().values().stream().map(Clan::id).max(Comparator.naturalOrder()).orElseThrow();
        }
        s.swear(k.id().value(), house.value(), hero.campaign().day());
        hero.notice("crown", Line.of("dynasty.notice.sworn", k.name()), Line.of("dynasty.notice.sworn.text", Rank.VASSAL.soldiers()));
    }

    static void fief(Hero hero) {
        Clan own = own(hero);
        if (own == null) {
            return;
        }
        Optional<Settlement> land = land(hero, own.kingdom());
        if (land.isPresent() && hero.campaign().sim().apply(new StrategicCommand.GrantFief(land.get().id(), own.id())).accepted()) {
            hero.saga().flags().remove(PROMISED);
            hero.notice("triumph", Line.of("dynasty.notice.fief", land.get().name()), Line.of("dynasty.notice.fief.text"));
        } else {
            hero.saga().flags().add(PROMISED);
        }
    }

    /** @return the village a crown would give the player: their own if it can, else one close by */
    private static Optional<Settlement> land(Hero hero, KingdomId crown) {
        Campaign c = hero.campaign();
        var here = hero.here();
        var home = c.homeland().home();
        return Fiefs.village(c.sim().state(), c.sim().map(), crown, home, here == null ? home : here.info().site().id());
    }

    /** A crown gives a proven vassal one of its castles or towns. */
    static void seat(Hero hero, String type) {
        Clan own = own(hero);
        if (own == null) {
            return;
        }
        seat(hero, own.kingdom(), SettlementType.valueOf(type.toUpperCase(Locale.ROOT)))
                .filter(s -> hero.campaign().sim().apply(new StrategicCommand.GrantFief(s.id(), own.id())).accepted())
                .ifPresent(s -> {
                    seated(hero);
                    hero.notice("triumph", Line.of("dynasty.notice.fief", s.name()), Line.of("dynasty.notice.seat.text"));
                });
    }

    private static Optional<Settlement> seat(Hero hero, KingdomId crown, SettlementType type) {
        Campaign c = hero.campaign();
        var here = hero.here();
        // The castle of the first story keeps the lord it is about.
        return Fiefs.seat(c.sim().state(), c.sim().map(), crown, type, here == null ? c.homeland().home() : here.info().site().id(), Set.of(c.homeland().castle()));
    }

    /** Whoever holds a castle or a town is a lord, for as long as they hold it. */
    private static void seated(Hero hero) {
        Rank before = hero.saga().rank();
        hero.saga().standing().seat(fiefs(hero).stream().anyMatch(s -> s.type() != SettlementType.VILLAGE));
        hero.saga().standing().reign(Throne.own(hero) != null);
        Rank now = hero.saga().rank();
        if (now.compareTo(before) > 0) {
            hero.notice("triumph", Line.of("dynasty.rank." + now.key()), Line.of("dynasty.notice.rank.text", now.soldiers()));
        }
    }

    static void tithe(Hero hero) {
        Clan own = own(hero);
        long free = own == null ? 0 : own.treasury() - Ledger.reserve(hero);
        if (free > 0 && hero.campaign().sim().apply(new StrategicCommand.DrawIncome(own.id(), free)).accepted()) {
            hero.coin(free);
        } else {
            hero.notice("lost", Line.of("dynasty.holding.no"), Line.of("dynasty.holding.no.reserve"));
        }
    }

    static void tax(Hero hero, String policy) {
        var here = hero.here();
        if (here != null && isMine(hero, here.info().site().id())) {
            hero.campaign().sim().apply(new StrategicCommand.SetTaxPolicy(here.info().site().id(), TaxPolicy.valueOf(policy.toUpperCase(Locale.ROOT))));
        }
    }

    static boolean isMine(Hero hero, SettlementId at) {
        Clan own = own(hero);
        return own != null && hero.campaign().settlement(at).owner().equals(own.id());
    }

    // ---- work and its rewards

    static void paid(Hero hero, Contract w) {
        Standing s = hero.saga().standing();
        s.honour(KEPT);
        StateView world = world(hero);
        KingdomId crown = w.patron() >= 0 ? world.clans().get(new ClanId(w.patron())).kingdom()
                : world.kingdomOf(hero.campaign().settlement(new SettlementId(w.payer())));
        if (w.patron() >= 0) {
            relation(hero, world.clans().get(new ClanId(w.patron())).head(), GRATEFUL);
        }
        if (crown.value() == s.crown() && s.serve(w.renown())) {
            hero.notice("influence", Line.of("dynasty.notice.influence", w.renown()), Line.of("dynasty.notice.influence.text", s.influence()));
        }
    }

    static void dropped(Hero hero, Contract w) {
        hero.saga().standing().honour(DROPPED);
        hero.notice("honour_lost", Line.of("dynasty.notice.honour.down", -DROPPED), Line.of("dynasty.notice.honour.text"));
        if (w.patron() >= 0) {
            relation(hero, world(hero).clans().get(new ClanId(w.patron())).head(), LET_DOWN);
        }
    }

    // ---- as days go by

    /** Errands of houses that are no more come to nothing; crowns fall and land changes hands. */
    static void look(Hero hero) {
        StateView world = world(hero);
        for (Contract w : List.copyOf(hero.saga().contracts())) {
            if (w.patron() >= 0 && (world.clans().get(new ClanId(w.patron())) == null || world.clans().get(new ClanId(w.patron())).extinct())) {
                hero.saga().close(w);
            }
        }
        seated(hero);
        Standing s = hero.saga().standing();
        Clan own = own(hero);
        if (own != null && own.kingdom().value() != s.crown()) {
            s.pass(own.kingdom().value());
            hero.notice("crown", Line.of("dynasty.notice.passed", world.kingdoms().get(own.kingdom()).name()), Line.of("dynasty.notice.passed.text"));
        } else if (s.isHired() && world.kingdoms().get(new KingdomId(s.crown())).fallen()) {
            hero.notice("crown", Line.of("dynasty.notice.crown_fallen", world.kingdoms().get(new KingdomId(s.crown())).name()), Line.NONE);
            s.pass(-1);
        }
    }

    /** What a new day brings: silver for those who serve, land for those who wait for it. */
    static void daily(Hero hero) {
        Standing s = hero.saga().standing();
        if (s.isHired()) {
            long pay = Standing.retainer(hero.saga().company().soldiers());
            if (hero.campaign().sim().apply(new StrategicCommand.PaySword(new KingdomId(s.crown()), pay)).accepted()) {
                hero.coin(pay);
            } else {
                hero.notice("lost", Line.of("dynasty.notice.no_pay"), Line.NONE);
            }
        }
        if (hero.saga().flags().contains(PROMISED) && !s.isCrowned()) {
            fief(hero);
        }
        Throne.daily(hero);
    }

    // ---- what the player may know about it

    /** @return the page about the realm in the player's book */
    static Topics.Court page(Hero hero) {
        StateView world = world(hero);
        Standing s = hero.saga().standing();
        Kingdom k = s.crown() < 0 ? null : world.kingdoms().get(new KingdomId(s.crown()));
        Clan own = own(hero);
        List<Topics.Acquaintance> lords = new ArrayList<>();
        for (int id : s.acquaintances().keySet()) {
            Lord l = lord(hero, new LordId(id));
            if (l == null || !l.alive()) {
                continue;
            }
            int opinion = opinion(hero, l.id());
            lords.add(new Topics.Acquaintance(l.name(), house(hero, l.id()).name(), world.kingdoms().get(house(hero, l.id()).kingdom()).name(), opinion,
                    whereabouts(hero, l), "@dynasty.trait." + trait(l)));
        }
        lords.sort(Comparator.comparingInt(Topics.Acquaintance::opinion).reversed().thenComparing(Topics.Acquaintance::name));
        return new Topics.Court(hero.saga().rank().key(), k == null ? "" : k.name(), k == null ? "" : lord(hero, k.ruler()).name() + " " + house(hero, k.ruler()).name(), own == null ? "" : own.name(),
                s.served(hero.campaign().day()), Standing.retainer(hero.saga().company().soldiers()), own == null ? 0 : own.treasury(),
                fiefs(hero).stream().map(f -> new Topics.Fief(f.name(), "dynasty.zone." + f.type().name().toLowerCase(Locale.ROOT),
                        f.tax().name().toLowerCase(Locale.ROOT), (int) Math.round(f.loyalty()), (int) Math.round(f.prosperity()))).toList(), lords);
    }

    private static Line whereabouts(Hero hero, Lord l) {
        Party p = world(hero).parties().get(l.id());
        return p == null ? Line.of("dynasty.court.unknown") : Line.of(p.marching() ? "dynasty.court.riding" : "dynasty.court.resting", hero.name(p.marching() ? p.goal() : p.at()));
    }
}
