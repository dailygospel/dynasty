package dev.dynasty.mod.saga;

import dev.dynasty.content.Trait;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.war.Heraldry;
import dev.dynasty.rpg.standing.Moot;
import dev.dynasty.rpg.standing.Standing;
import dev.dynasty.strategy.diplomacy.Evaluation;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.diplomacy.Statecraft;
import dev.dynasty.strategy.diplomacy.Treaty;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.CommandResult;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.war.War;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What crowns are to each other as far as everybody knows, and what a vassal can have their own say to another. */
final class Council {
    private Council() {
    }

    /** @return how all crowns stand, the player's own first */
    static Topics.Crowns page(Hero hero) {
        Simulation sim = hero.campaign().sim();
        StateView s = sim.state();
        KingdomId mine = Warpath.crown(hero);
        Standing st = hero.saga().standing();
        List<Topics.Crown> all = new ArrayList<>();
        for (Kingdom k : s.standingKingdoms()) {
            all.add(crown(hero, sim, mine, k));
        }
        all.sort(Comparator.comparing((Topics.Crown c) -> c.id() != mine.value()).thenComparing(c -> -c.land()).thenComparing(Topics.Crown::id));
        return new Topics.Crowns(mine.value(), st.isSworn(), st.influence(), all);
    }

    private static Topics.Crown crown(Hero hero, Simulation sim, KingdomId mine, Kingdom k) {
        StateView s = sim.state();
        Lord ruler = s.lords().get(k.ruler());
        List<Topics.Bond> bonds = new ArrayList<>();
        for (War w : s.wars().values()) {
            if (w.involves(k.id())) {
                String other = s.kingdoms().get(w.other(k.id())).name();
                bonds.add(w.open() ? new Topics.Bond("war", w.other(k.id()).value(), Line.of("dynasty.crowns.war", other, Line.of("dynasty.cause." + w.cause().key()).nested()),
                        Line.of("dynasty.crowns.war." + (w.score(k.id()) > 0 ? "well" : w.score(k.id()) < 0 ? "badly" : "even"), s.day() - w.begun() + 1))
                        : new Topics.Bond("truce", w.other(k.id()).value(), Line.of("dynasty.crowns.truce", other), Line.of("dynasty.crowns.until", Math.max(1, w.truce() - s.day()))));
            }
        }
        for (Treaty t : s.treaties()) {
            if (t.binds(k.id())) {
                Kingdom other = s.kingdoms().get(t.other(k.id()));
                String how = t.kind() != Treaty.Kind.TRIBUTE ? t.kind().key() : t.payer().equals(k.id()) ? "pays" : "paid";
                bonds.add(new Topics.Bond(t.kind().key(), other.id().value(), Line.of("dynasty.crowns." + how, other.name(), Gossip.money(t.pence())), Line.of("dynasty.crowns.until", Math.max(1, t.until() - s.day()))));
            }
        }
        for (Siege g : s.sieges().values()) {
            KingdomId by = s.hosts().get(g.host()).crown();
            KingdomId of = s.kingdomOf(s.settlements().get(g.at()));
            if (by.equals(k.id()) || of.equals(k.id())) {
                boolean out = by.equals(k.id());
                bonds.add(new Topics.Bond("siege", (out ? of : by).value(), Line.of("dynasty.crowns.siege." + (out ? "by" : "of"), hero.name(g.at()), s.kingdoms().get(out ? of : by).name()), state(g)));
            }
        }
        boolean own = k.id().equals(mine);
        return new Topics.Crown(k.id().value(), k.name(), Heraldry.arms(s, k.id(), k.culture()), ruler.name(), trait(ruler), (int) Math.round(100 * s.share(k.id())), round(Statecraft.might(s, k.id())),
                (int) Math.round(100 * s.weariness().getOrDefault(k.id(), 0.0)), own ? 100 : (int) Math.round(s.relations().getOrDefault(KingdomPair.of(mine, k.id()), 0.0)), bonds,
                own ? List.of() : offers(hero, sim, mine, k.id()));
    }

    /** How far a siege has come, as one would see it from a hill. */
    static Line state(Siege g) {
        return Line.of("dynasty.siege." + stage(g), Math.max(1, Math.round(g.food())));
    }

    static String stage(Siege g) {
        return g.breached() ? "breached" : g.food() < 4 ? "hunger" : g.ready() ? "ready" : g.bombards() ? "stones" : "digs";
    }

    /** People count, but nobody has counted them. */
    private static int round(double spears) {
        return (int) Math.round(spears / 10) * 10;
    }

    /** What a ruler is best known for, as a text key. */
    private static String trait(Lord ruler) {
        Set<Trait> known = ruler.traits();
        return known.stream().min(Comparator.naturalOrder()).map(t -> "dynasty.trait." + t.name().toLowerCase(Locale.ROOT)).orElse("");
    }

    private static List<Topics.Offer> offers(Hero hero, Simulation sim, KingdomId mine, KingdomId other) {
        StateView s = sim.state();
        War w = s.wars().get(KingdomPair.of(mine, other));
        boolean crowned = Throne.own(hero) != null;
        List<Topics.Offer> out = new ArrayList<>();
        for (Proposal p : Proposal.values()) {
            boolean sealed = switch (p) {
                case ALLIANCE -> s.treaty(mine, other, Treaty.Kind.ALLIANCE).isPresent();
                case PACT -> s.treaty(mine, other, Treaty.Kind.PACT).isPresent() || s.treaty(mine, other, Treaty.Kind.ALLIANCE).isPresent();
                case TRADE -> s.treaty(mine, other, Treaty.Kind.TRADE).isPresent();
                default -> false;
            };
            // At war there is one thing to talk about; before it, everything else.
            boolean fits = p == Proposal.HOMAGE ? crowned && !s.isPlayed(other) : (w != null && w.open()) == (p == Proposal.PEACE);
            if (sealed || !fits) {
                continue;
            }
            Evaluation ours = sim.counselled(mine, other, p);
            Evaluation theirs = p == Proposal.WAR ? null : sim.statecraft().weigh(s, other, mine, p);
            List<Topics.Because> because = new ArrayList<>();
            ours.reasons().forEach(r -> because.add(because(true, p, r)));
            if (crowned && p == Proposal.WAR) {
                boolean eager = Throne.war(hero).carried();
                because.add(new Topics.Because(true, "dynasty.motive.war.moot." + (eager ? "for" : "against"), eager ? 2 : -3));
            }
            if (theirs != null) {
                theirs.reasons().forEach(r -> because.add(because(false, p, r)));
            }
            String no = p == Proposal.WAR && w != null ? "truce" : !crowned && !ours.accepts() ? "ours" : theirs != null && !theirs.accepts() ? "theirs" : "";
            out.add(new Topics.Offer(p.key(), Throne.price(hero, p), no, because));
        }
        return out;
    }

    static Topics.Because because(boolean ours, Proposal p, Evaluation.Reason r) {
        String about = p == Proposal.WAR ? "war" : "seal";
        return new Topics.Because(ours, "dynasty.motive." + about + "." + r.motive().key() + (r.weight() > 0 ? ".for" : ".against"), (int) Math.clamp(Math.round(Math.abs(r.weight()) * 5), 1, 5) * (r.weight() > 0 ? 1 : -1));
    }

    /**
     * Speaks up at court. Whoever holds land from a crown is heard there, and spends influence only on what is then done.
     *
     * @param hero who speaks
     * @param what name of the proposal
     * @param other the crown it is about
     */
    static void speak(Hero hero, String what, int other) {
        Standing st = hero.saga().standing();
        Proposal p = List.of(Proposal.values()).stream().filter(x -> x.key().equals(what)).findFirst().orElse(null);
        Kingdom them = hero.campaign().sim().state().kingdoms().get(new KingdomId(other));
        if (p == null || them == null || !st.isSworn() || st.influence() < Throne.price(hero, p)) {
            return;
        }
        int price = Throne.price(hero, p);
        Moot moot = p == Proposal.WAR && Throne.own(hero) != null ? Throne.war(hero) : null;
        CommandResult r = hero.campaign().sim().apply(new StrategicCommand.Counsel(new KingdomId(st.crown()), them.id(), p));
        if (r instanceof CommandResult.Rejected no) {
            String[] why = no.reason().split(":");
            hero.notice("unmoved", Line.of("dynasty.crowns.refused", them.name()), why.length < 2 ? Line.NONE
                    : Line.of("dynasty.motive." + (p == Proposal.WAR ? "war." : "seal.") + why[1] + ".against", why[0].equals("ours") ? hero.campaign().sim().state().kingdoms().get(new KingdomId(st.crown())).name() : them.name(),
                            why[0].equals("ours") ? them.name() : hero.campaign().sim().state().kingdoms().get(new KingdomId(st.crown())).name()));
            return;
        }
        st.influence(-price);
        if (moot != null) {
            Throne.heed(hero, moot);
        }
        hero.notice(p == Proposal.WAR ? "battle" : "won", Line.of("dynasty.crowns.done." + p.key(), them.name()), Line.of("dynasty.crowns.done.text"));
        Warpath.spread(hero.campaign());
    }
}
