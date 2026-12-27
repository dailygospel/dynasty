package dev.dynasty.mod.saga;

import dev.dynasty.content.Trait;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.war.Heraldry;
import dev.dynasty.rpg.standing.Moot;
import dev.dynasty.rpg.standing.Opinion;
import dev.dynasty.rpg.standing.Standing;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.diplomacy.Evaluation;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.holding.Law;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.Sovereignty;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.CrownCommand;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** A crown of one's own: how it is won, the laws it makes, the lords who keep it up, and the envoys who come to it. */
final class Throne {
    /** Influence it takes to make somebody noble. */
    static final int RAISING = 60;
    private static final int LAND = 18;
    private static final int WALLS = 32;
    private static final int RAISED = 45;
    private static final int JEALOUS = -2;
    private static final int KIN = 25;
    private static final int WEDDING = 20;
    /** Influence that kin at other courts bring, once a week. */
    private static final int WHISPERS = 5;
    /** Opinion at which a vassal thinks aloud of leaving, and at which they mean it. */
    private static final int RESTLESS = -15;
    private static final int LOST = -30;
    private static final double LEAVES = 0.08;
    private static final String GRUMBLES = "restless/";

    private Throne() {
    }

    private static StateView world(Hero hero) {
        return hero.campaign().sim().state();
    }

    private static Lord head(Hero hero, Clan c) {
        return world(hero).lords().get(c.head());
    }

    /** @return the kingdom the player rules; null if they rule none */
    static Kingdom own(Hero hero) {
        Clan c = Court.own(hero);
        if (c == null) {
            return null;
        }
        Kingdom k = world(hero).kingdoms().get(c.kingdom());
        return !k.fallen() && k.rulingClan().equals(c.id()) ? k : null;
    }

    private static List<Clan> vassals(Hero hero, KingdomId k) {
        return world(hero).clansOf(k).stream().filter(c -> !c.extinct() && !c.player()).toList();
    }

    // ---- what is the case, and what they say

    static boolean isReady(Hero hero) {
        Clan c = Court.own(hero);
        return c != null && Sovereignty.refusal(world(hero), c.id()).isEmpty();
    }

    /** Houses that would leave their crown together with the player. */
    private static List<Clan> friends(Hero hero) {
        Clan own = Court.own(hero);
        return own == null ? List.of() : vassals(hero, own.kingdom()).stream()
                .filter(c -> hero.campaign().sim().allegiance().rebel(world(hero), c.id(), Court.opinion(hero, c.head())).accepts()).toList();
    }

    static Line friendsSay(Hero hero) {
        List<Clan> all = friends(hero);
        return all.isEmpty() ? Line.of("dynasty.throne.friends.none")
                : Line.of("dynasty.throne.friends", all.stream().limit(4).map(c -> head(hero, c).name() + " " + c.name()).collect(Collectors.joining(", ")));
    }

    private static Evaluation change(Hero hero, LordId id) {
        return hero.campaign().sim().allegiance().change(world(hero), Court.house(hero, id).id(), own(hero).id(), Court.opinion(hero, id));
    }

    static boolean isWilling(Hero hero, LordId id) {
        Kingdom k = own(hero);
        return k != null && !Court.house(hero, id).kingdom().equals(k.id()) && Sovereignty.canRealign(world(hero), Court.house(hero, id).id(), k.id()) && change(hero, id).accepts();
    }

    static Lord match(Hero hero, LordId id) {
        Clan own = Court.own(hero);
        Lord m = own == null ? null : Sovereignty.match(world(hero), Court.house(hero, id).id());
        return m != null && Sovereignty.canWed(world(hero), own.id(), m.id()) ? m : null;
    }

    /** Whether a lord with nobody to give away can still say who has: only to somebody with a house of their own and nobody in it. */
    static boolean isMatchmaker(Hero hero, LordId id) {
        Clan own = Court.own(hero);
        return own != null && head(hero, own).spouse().isEmpty() && match(hero, id) == null;
    }

    /** Which houses close by have somebody to marry, and whom to ask. */
    static Line matches(Hero hero) {
        Clan own = Court.own(hero);
        if (own == null) {
            return Line.NONE;
        }
        StateView s = world(hero);
        var map = hero.campaign().sim().map();
        record Hope(Clan house, Lord who, Settlement seat, double far) {
        }
        List<Hope> all = new ArrayList<>();
        for (Clan c : s.clans().values()) {
            Lord m = Sovereignty.match(s, c.id());
            if (m != null && Sovereignty.canWed(s, own.id(), m.id())) {
                s.holdings(c.id()).stream().map(h -> new Hope(c, m, h, Math.hypot(map.site(h.id()).x() - hero.player().getX(), map.site(h.id()).z() - hero.player().getZ())))
                        .min(Comparator.comparingDouble(Hope::far)).ifPresent(all::add);
            }
        }
        all.sort(Comparator.comparingDouble(Hope::far));
        return all.isEmpty() ? Line.of("dynasty.throne.matches.none") : Line.of("dynasty.throne.matches", all.stream().limit(3)
                .map(h -> h.who().name() + " (" + head(hero, h.house()).name() + " " + h.house().name() + ", " + h.seat().name() + ")").collect(Collectors.joining(", ")));
    }

    /** What a lord makes of the player's crown: as their liege, or as somebody else's. */
    static Line stance(Hero hero, LordId id) {
        Kingdom k = own(hero);
        if (k == null) {
            return Line.NONE;
        }
        if (Court.house(hero, id).kingdom().equals(k.id())) {
            String mood = Opinion.mood(Court.opinion(hero, id)).name().toLowerCase(Locale.ROOT);
            var traits = Court.lord(hero, id).traits();
            Law worst = world(hero).laws(k.id()).values().stream().map(l -> laws(hero).get(l)).max(Comparator.comparingDouble(l -> Math.abs(l.pleases(traits)))).orElse(null);
            Line law = worst == null || Math.abs(worst.pleases(traits)) < 0.4 ? Line.of("dynasty.throne.vassal.law.none")
                    : Line.of("dynasty.throne.vassal.law." + (worst.pleases(traits) > 0 ? "good" : "bad"), "@dynasty.law." + worst.id());
            return Line.of("dynasty.throne.vassal." + mood, hero.sheet().name(), law.nested());
        }
        Evaluation e = change(hero, id);
        if (isWilling(hero, id)) {
            return Line.of("dynasty.throne.stance.yes", k.name());
        }
        return Line.of("dynasty.throne.stance." + e.reasons().stream().min(Comparator.comparingDouble(Evaluation.Reason::weight)).map(r -> r.motive().key()).orElse("burden"),
                world(hero).kingdoms().get(Court.house(hero, id).kingdom()).name());
    }

    private static Map<String, Law> laws(Hero hero) {
        return hero.campaign().sim().stewardship().rules().laws();
    }

    // ---- what is done

    /** Puts on a crown, and takes along whoever would rather serve it. */
    static void crown(Hero hero) {
        Clan own = Court.own(hero);
        if (own == null) {
            return;
        }
        List<ClanId> with = friends(hero).stream().map(Clan::id).toList();
        if (!hero.campaign().sim().apply(new CrownCommand.Declare(own.id(), with)).accepted()) {
            hero.notice("lost", Line.of("dynasty.throne.no"), Line.NONE);
            return;
        }
        Kingdom k = own(hero);
        hero.saga().standing().rebel(k.id().value(), hero.campaign().day());
        hero.notice("throne", Line.of("dynasty.throne.crowned", k.name()), Line.of("dynasty.throne.crowned.text", vassals(hero, k.id()).size() + 1));
        Warpath.spread(hero.campaign());
    }

    /** A lord kneels to the player and brings their land. */
    static void woo(Hero hero, LordId id) {
        Kingdom k = own(hero);
        Clan c = Court.house(hero, id);
        if (isWilling(hero, id) && hero.campaign().sim().apply(new CrownCommand.Realign(c.id(), k.id())).accepted()) {
            int land = world(hero).holdings(c.id()).size();
            hero.notice("throne", Line.of("dynasty.throne.won", c.name()), Line.of("dynasty.throne.won.text", land));
            Warpath.spread(hero.campaign());
        }
    }

    static void wed(Hero hero, LordId id) {
        Lord m = match(hero, id);
        Clan own = Court.own(hero);
        if (m == null) {
            return;
        }
        long before = own.treasury();
        String from = Court.house(hero, id).name();
        if (hero.campaign().sim().apply(new CrownCommand.Wed(own.id(), m.id())).accepted()) {
            Court.relation(hero, id, KIN);
            hero.renown(WEDDING);
            hero.notice("wedding", Line.of("dynasty.throne.wed", m.name(), from), Line.of("dynasty.throne.wed.text", Gossip.money(Court.own(hero).treasury() - before)));
        }
    }

    /** What war costs at court, with the lords' consent or without. */
    static int price(Hero hero, Proposal p) {
        return p == Proposal.WAR && own(hero) != null ? war(hero).price(p.influence()) : p.influence();
    }

    static Moot war(Hero hero) {
        return Moot.ask(world(hero), own(hero).id(), Moot::war, l -> Court.opinion(hero, l));
    }

    private static Moot about(Hero hero, KingdomId k, Law law, String now) {
        Law old = laws(hero).get(now);
        return Moot.ask(world(hero), k, t -> law == null ? -old.pleases(t) : law.pleases(t) - (old == null ? 0 : old.pleases(t) / 2), l -> Court.opinion(hero, l));
    }

    /** The lords remember whether anybody listened to them. */
    static void heed(Hero hero, Moot m) {
        m.voices().forEach(v -> hero.saga().standing().regard(v.lord().value(), m.mark(v)));
    }

    /**
     * An order from the throne.
     *
     * @param hero who gives it
     * @param words {@code law <subject> <law or ->}, {@code envoy <crown> <proposal> <yes or no>}, {@code grant <settlement> <house>},
     *     {@code raise <settlement>}, {@code rite <ritual> <settlement or ->} or {@code coffers}
     */
    static void order(Hero hero, String words) {
        String[] w = words.split(" ");
        Kingdom k = own(hero);
        if (k == null) {
            return;
        }
        try {
            switch (w[0]) {
                case "law" -> enact(hero, k, w[1], w[2].equals("-") ? "" : w[2]);
                case "envoy" -> answer(hero, k, new KingdomId(Integer.parseInt(w[1])), w[2], w[3].equals("yes"));
                case "grant" -> grant(hero, k, new SettlementId(Integer.parseInt(w[1])), new ClanId(Integer.parseInt(w[2])));
                case "raise" -> raise(hero, new SettlementId(Integer.parseInt(w[1])));
                case "rite" -> Rites.begin(hero, k, w[1], w[2].equals("-") ? Optional.empty() : Optional.of(new SettlementId(Integer.parseInt(w[2]))));
                case "coffers" -> {
                    if (hero.campaign().sim().apply(new StrategicCommand.PaySword(k.id(), k.treasury())).accepted()) {
                        hero.coin(k.treasury());
                    }
                }
                default -> {
                }
            }
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            // Somebody else's client; nothing the game would send.
            return;
        }
    }

    private static void enact(Hero hero, Kingdom k, String subject, String id) {
        Law law = laws(hero).get(id);
        String now = world(hero).laws(k.id()).getOrDefault(subject, "");
        if (law == null && (!id.isEmpty() || now.isEmpty()) || law != null && !law.subject().equals(subject) || id.equals(now)) {
            return;
        }
        Moot m = about(hero, k.id(), law, now);
        Standing st = hero.saga().standing();
        if (st.influence() < m.price(Moot.LAW) || !hero.campaign().sim().apply(new CrownCommand.Enact(k.id(), subject, id)).accepted()) {
            return;
        }
        st.influence(-m.price(Moot.LAW));
        heed(hero, m);
        hero.notice("law", law == null ? Line.of("dynasty.throne.law.gone", "@dynasty.law." + now) : Line.of("dynasty.throne.law.made", "@dynasty.law." + id),
                Line.of(m.voices().isEmpty() ? "dynasty.throne.law.alone" : m.carried() ? "dynasty.throne.law.carried" : "dynasty.throne.law.overruled"));
    }

    private static void answer(Hero hero, Kingdom k, KingdomId from, String what, boolean yes) {
        Proposal p = List.of(Proposal.values()).stream().filter(x -> x.key().equals(what)).findFirst().orElse(null);
        Kingdom them = world(hero).kingdoms().get(from);
        if (p == null || them == null) {
            return;
        }
        if (!hero.campaign().sim().apply(new CrownCommand.Answer(from, k.id(), p, yes)).accepted()) {
            hero.notice("unmoved", Line.of("dynasty.crowns.refused", them.name()), Line.of("dynasty.throne.envoy.late"));
        } else if (yes) {
            hero.notice("won", Line.of("dynasty.crowns.done." + p.key(), them.name()), Line.of("dynasty.throne.envoy.yes"));
            Warpath.spread(hero.campaign());
        } else {
            hero.notice("unmoved", Line.of("dynasty.throne.envoy.no", them.name()), Line.NONE);
        }
    }

    /** Land the player could give away: all of theirs but the seat of the crown, and nothing that is under siege. */
    private static List<Settlement> gifts(Hero hero, Kingdom k) {
        return Court.fiefs(hero).stream().filter(s -> !s.id().equals(k.capital()) && !world(hero).sieges().containsKey(s.id())).toList();
    }

    private static void grant(Hero hero, Kingdom k, SettlementId at, ClanId to) {
        Settlement s = gifts(hero, k).stream().filter(x -> x.id().equals(at)).findFirst().orElse(null);
        Clan c = vassals(hero, k.id()).stream().filter(x -> x.id().equals(to)).findFirst().orElse(null);
        if (s == null || c == null || !hero.campaign().sim().apply(new StrategicCommand.GrantFief(at, to)).accepted()) {
            return;
        }
        envy(hero, k, to);
        Court.relation(hero, c.head(), s.type() == SettlementType.VILLAGE ? LAND : WALLS);
        hero.notice("throne", Line.of("dynasty.throne.granted", s.name(), c.name()), Line.NONE);
    }

    private static void raise(Hero hero, SettlementId at) {
        Kingdom k = own(hero);
        Settlement s = gifts(hero, k).stream().filter(x -> x.id().equals(at)).findFirst().orElse(null);
        if (s == null || hero.saga().standing().influence() < RAISING || !hero.campaign().sim().apply(new CrownCommand.RaiseHouse(at)).accepted()) {
            return;
        }
        hero.saga().standing().influence(-RAISING);
        Clan c = world(hero).clans().get(hero.campaign().settlement(at).owner());
        envy(hero, k, c.id());
        hero.saga().standing().regard(c.head().value(), RAISED);
        hero.notice("throne", Line.of("dynasty.throne.raised", c.name()), Line.of("dynasty.throne.raised.text", head(hero, c).name(), s.name()));
    }

    /** Whoever likes land for its own sake would sooner have had it themselves. */
    private static void envy(Hero hero, Kingdom k, ClanId but) {
        for (Clan c : vassals(hero, k.id())) {
            var t = head(hero, c).traits();
            if (!c.id().equals(but) && (t.contains(Trait.GREEDY) || t.contains(Trait.AMBITIOUS))) {
                hero.saga().standing().regard(c.head().value(), JEALOUS);
            }
        }
    }

    // ---- as days go by

    /** Vassals who cannot stand their liege say so, and then they go. */
    static void daily(Hero hero) {
        Clan mine = Court.own(hero);
        if (mine != null && head(hero, mine).spouse().isPresent() && hero.campaign().day() % 7 == 0) {
            hero.saga().standing().influence(WHISPERS);
        }
        Kingdom k = own(hero);
        Rites.daily(hero, k);
        if (k == null) {
            return;
        }
        for (Clan c : vassals(hero, k.id())) {
            int opinion = Court.opinion(hero, c.head());
            String grumbles = GRUMBLES + c.id().value();
            if (opinion > RESTLESS) {
                hero.saga().flags().remove(grumbles);
                continue;
            }
            if (hero.saga().flags().add(grumbles)) {
                hero.notice("slight", Line.of("dynasty.throne.restless", head(hero, c).name() + " " + c.name()), Line.of("dynasty.throne.restless.text"));
            }
            if (opinion <= LOST && hero.campaign().level().getRandom().nextDouble() < LEAVES) {
                KingdomId to = refuge(hero, k, c);
                if (to != null && hero.campaign().sim().apply(new CrownCommand.Realign(c.id(), to)).accepted()) {
                    hero.saga().flags().remove(grumbles);
                    hero.notice("lost", Line.of("dynasty.throne.left", c.name()), Line.of("dynasty.throne.left.text", world(hero).kingdoms().get(to).name()));
                    Warpath.spread(hero.campaign());
                }
            }
        }
    }

    /** @return the crown next door that a house would sooner serve; null if there is none */
    private static KingdomId refuge(Hero hero, Kingdom from, Clan c) {
        Simulation sim = hero.campaign().sim();
        StateView s = sim.state();
        return s.standingKingdoms().stream().map(Kingdom::id).filter(k -> !k.equals(from.id()) && !s.isPlayed(k) && Sovereignty.canRealign(s, c.id(), k))
                .filter(k -> sim.allegiance().change(s, c.id(), k, 60).accepts())
                .min(Comparator.comparingDouble((KingdomId k) -> s.relations().getOrDefault(KingdomPair.of(k, from.id()), 0.0)).thenComparing(Comparator.naturalOrder())).orElse(null);
    }

    // ---- what the player may know about it

    /** @return the page on the player's own crown; {@link Topics.Throne#NONE} if they wear none */
    static Topics.Throne page(Hero hero) {
        Kingdom k = own(hero);
        if (k == null) {
            return Topics.Throne.NONE;
        }
        StateView s = world(hero);
        Map<String, List<Topics.Bill>> code = new java.util.LinkedHashMap<>();
        for (Law l : laws(hero).values()) {
            String now = s.laws(k.id()).getOrDefault(l.subject(), "");
            boolean on = l.id().equals(now);
            Moot m = about(hero, k.id(), on ? null : l, now);
            List<Topics.Voice> voices = m.voices().stream().map(v -> new Topics.Voice(Court.lord(hero, v.lord()).name(), v.aye(), 1 + v.land())).toList();
            Map<String, Double> boons = Rites.effects(l.boons());
            if (l.levy() != 1) {
                boons.put("levy", l.levy() - 1);
            }
            code.computeIfAbsent(l.subject(), x -> new ArrayList<>()).add(new Topics.Bill(l.id(), on, m.price(Moot.LAW), m.carried(), boons, voices));
        }
        List<Topics.Vassal> vassals = vassals(hero, k.id()).stream().map(c -> new Topics.Vassal(c.id().value(), c.name(), head(hero, c).name(), Court.opinion(hero, c.head()),
                        s.holdings(c.id()).stream().map(Settlement::name).toList())).sorted(Comparator.comparingInt(Topics.Vassal::opinion).reversed().thenComparing(Topics.Vassal::name)).toList();
        List<Topics.Guest> envoys = new ArrayList<>();
        for (Envoy e : s.envoys()) {
            if (e.to().equals(k.id())) {
                Kingdom from = s.kingdoms().get(e.from());
                envoys.add(new Topics.Guest(from.id().value(), from.name(), Heraldry.arms(s, from.id(), from.culture()), e.what().key(), (int) Math.max(1, e.until() - s.day())));
            }
        }
        Lord spouse = head(hero, Court.own(hero)).spouse().map(s.lords()::get).filter(Objects::nonNull).orElse(null);
        return new Topics.Throne(k.name(), Heraldry.arms(s, k.id(), k.culture()), s.holdings(k.id()).size(), k.treasury(), spouse == null ? "" : spouse.name(),
                code, vassals, envoys, gifts(hero, k).stream().map(x -> new Topics.Land(x.id().value(), x.name(), "dynasty.zone." + x.type().name().toLowerCase(Locale.ROOT))).toList(), Rites.page(hero, k));
    }
}
