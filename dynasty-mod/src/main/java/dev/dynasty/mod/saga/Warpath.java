package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.FieldBattle;
import dev.dynasty.mod.war.Heraldry;
import dev.dynasty.mod.war.Hosts;
import dev.dynasty.mod.war.Theatre;
import dev.dynasty.combat.battle.Captain;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.standing.Standing;
import dev.dynasty.strategy.diplomacy.Treaty;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.war.Aftermath;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.war.Warfare;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** A player's part in the wars of the realms: what they hear of them, whose side they are on, and what it earns them. */
public final class Warpath {
    /** Days of peace after which the crown a player cares for finds a reason to end it. */
    private static final int BOREDOM = 8;
    /** First day on which that may happen; before it wars begin on their own. */
    private static final int SETTLED = 14;
    /** How far news of two hosts facing each other carries to somebody with no part in it, and how far a host can be seen. */
    private static final double NEWS = 1800;
    private static final double SIGHT = 900;
    /** How near those who serve a crown have to come to be counted among its people, and how far they may stray. */
    private static final double RANKS = 105;
    private static final double STRAY = 175;
    /** Ticks a marshal needs to find the horn. */
    private static final int HORN = 160;
    /** What a follower learns from living through a battle. */
    private static final int SCARS = 40;
    private static final int SAYINGS = 6;

    /**
     * What a battle earned somebody.
     *
     * @param renown renown
     * @param influence influence with the crown they serve
     * @param coin pence
     */
    public record Reward(int renown, int influence, long coin) {
        /** A battle on no map, which nobody pays for. */
        static final Reward NONE = new Reward(0, 0, 0);
    }

    private final Hero hero;
    private final Set<String> heard = new HashSet<>();
    private final Set<Integer> fought = new HashSet<>();
    /** Whose land everything was when the player last heard. */
    private final Map<SettlementId, KingdomId> owners = new HashMap<>();
    private boolean listening;

    Warpath(Hero hero) {
        this.hero = hero;
    }

    private static StateView world(Hero hero) {
        return hero.campaign().sim().state();
    }

    /** The crown whose wars concern a player: the one they serve, or the one over the village they come from. */
    static KingdomId crown(Hero hero) {
        int k = hero.saga().standing().crown();
        return k >= 0 ? new KingdomId(k) : world(hero).kingdomOf(hero.campaign().settlement(hero.campaign().homeland().home()));
    }

    private static boolean serves(Hero hero, KingdomId k) {
        return hero.saga().standing().crown() == k.value();
    }

    /**
     * @param p a player
     * @param k a crown
     * @return whether they serve it
     */
    public static boolean serves(ServerPlayer p, KingdomId k) {
        Hero hero = Heroes.of(p);
        return hero != null && serves(hero, k);
    }

    private static String name(Hero hero, KingdomId k) {
        return world(hero).kingdoms().get(k).name();
    }

    // ---- hosts one speaks to

    private static Host host(Hero hero, LordId lord) {
        return world(hero).hosts().values().stream().filter(h -> h.has(lord)).findFirst().orElse(null);
    }

    private static Battle battle(Hero hero, Host h) {
        return h == null ? null : world(hero).battles().values().stream().filter(b -> b.attacker() == h.id() || b.defender() == h.id()).findFirst().orElse(null);
    }

    /**
     * @param hero who asks
     * @param lord the marshal of a host
     * @param who whom they speak to
     * @param subject what about, without its topic
     * @return whether it is so
     */
    static boolean is(Hero hero, LordId lord, HumanoidNpc who, String subject) {
        if (subject.equals("beaten")) {
            return who != null && who.isPermanentlyInvulnerable();
        }
        Host h = host(hero, lord);
        FieldBattle b = Battles.of(hero.player());
        return h != null && switch (subject) {
            case "ours" -> serves(hero, h.crown());
            case "foe" -> serves(hero, h.against());
            case "joined" -> b != null;
            case "spoken" -> {
                FieldBattle f = staged(hero, lord);
                yield f == null || f.spoken(side(hero, h));
            }
            case "storms" -> battle(hero, h) instanceof Battle on && on.assault() && on.attacks(h.id());
            case "holds" -> h.garrison();
            case "leads" -> b != null && b.leads(hero.player());
            default -> h.stage().name().toLowerCase(Locale.ROOT).equals(subject);
        };
    }

    /** Names a marshal or one of their soldiers uses. */
    static void names(Hero hero, LordId lord, HumanoidNpc who, Map<String, String> m) {
        Host h = host(hero, lord);
        if (h == null) {
            return;
        }
        StateView s = world(hero);
        Battle b = battle(hero, h);
        Host foe = s.hosts().values().stream().filter(o -> o.crown().equals(h.against()) && o.against().equals(h.crown())).findFirst().orElse(null);
        m.put("foe", name(hero, h.against()));
        m.put("men", Integer.toString(h.troops().size()));
        m.put("foemen", Integer.toString(foe == null ? 0 : foe.called().size()));
        m.put("field", hero.name(b == null ? h.goal() : b.near()));
        FieldBattle f = b == null ? null : Theatre.at(b.id());
        m.put("spirit", Line.of("dynasty.host.spirit." + (f == null ? 2 : spirit(f.field().force(side(hero, h)).spirit()))).nested());
        m.put("hours", hours(b == null ? 0 : Theatre.hours(hero.campaign(), b)).nested());
        m.put("pay", Gossip.money(pay(foe == null ? 0 : foe.called().size())));
        Siege siege = s.sieges().values().stream().filter(g -> g.host() == h.id()).findFirst().orElse(null);
        m.put("siege", siege == null ? "" : Line.of("dynasty.host.siege." + Council.stage(siege), Math.max(1, Math.round(siege.food()))).nested());
        String when = b != null && b.assault() ? h.garrison() ? "walls" : "storm" : h.stage() == Host.Stage.BESIEGING ? "siege" : h.stage() == Host.Stage.FACING ? "facing" : hero.campaign().isNight() || h.stage() == Host.Stage.GATHERING || h.stage() == Host.Stage.WAITING ? "camp" : "road";
        m.put("march", Line.of("dynasty.host." + when + "." + (1 + (who == null ? 0 : who.getId() % SAYINGS)), m.get("foe"), m.get("field")).nested());
    }

    private static Line hours(long hours) {
        return Line.of(hours <= 0 ? "dynasty.host.soon" : hours == 1 ? "dynasty.host.hour" : "dynasty.host.hours", hours);
    }

    /** How a marshal would put it: 1 for a bad day, 4 for one to remember. */
    private static int spirit(double s) {
        return s < 0.65 ? 1 : s < 1 ? 2 : s < 1.5 ? 3 : 4;
    }

    /** What a crown offers somebody who fights for silver. */
    private static long pay(int foes) {
        return 400 + 5L * foes;
    }

    // ---- what comes of talking

    /** @return the battle a host has come for; null if it is not in the world */
    private static FieldBattle staged(Hero hero, LordId lord) {
        Battle b = battle(hero, host(hero, lord));
        return b == null ? null : Theatre.at(b.id());
    }

    /** Takes a place in the ranks of a host. */
    static void muster(Hero hero, LordId lord) {
        FieldBattle f = staged(hero, lord);
        if (f != null) {
            join(hero, f, side(hero, host(hero, lord)));
        }
    }

    private static void join(Hero hero, FieldBattle f, int side) {
        f.enter(hero.player(), side, Set.of());
        hero.notice("battle", Line.of("dynasty.war.joined", f.muster(side).title()), Line.of("dynasty.war.joined.text"));
    }

    /** @return which side a host is on in its battle: 0 if it attacks */
    private static int side(Hero hero, Host h) {
        return battle(hero, h).attacks(h.id()) ? 0 : 1;
    }

    /** Speaks to a host before the fight. */
    static void speech(Hero hero, LordId lord, boolean well) {
        FieldBattle f = staged(hero, lord);
        if (f != null) {
            f.speech(side(hero, host(hero, lord)), well);
        }
    }

    static void horn(Hero hero, LordId lord) {
        FieldBattle f = staged(hero, lord);
        if (f != null) {
            f.soundIn(HORN);
        }
    }

    /** Puts some of a host under the player's orders. */
    static void command(Hero hero, String whom) {
        FieldBattle f = Battles.of(hero.player());
        if (f != null) {
            f.grant(hero.player(), whom.equals("all") ? Set.of(Captain.FOOT, Captain.BOWS, Captain.HORSE) : Set.of(whom));
            hero.notice("battle", Line.of("dynasty.war.command"), Line.of("dynasty.war.command.text"));
        }
    }

    // ---- what it earns

    /**
     * A battle is over.
     *
     * @param p somebody who fought in it
     * @param f the battle
     * @param side their side
     * @param won whether it won
     * @param felled how many they struck down themselves
     * @return what they get for it
     */
    public static Reward fought(ServerPlayer p, FieldBattle f, int side, boolean won, int felled) {
        Hero hero = Heroes.of(p);
        Battle b = hero == null || !hero.isMade() ? null : world(hero).battles().get(f.id());
        if (b == null) {
            return Reward.NONE;
        }
        hero.warpath().fought.add(f.id());
        hero.saga().chronicle().did(Chronicle.Feat.BATTLES);
        if (won) {
            hero.saga().chronicle().did(Chronicle.Feat.VICTORIES);
        }
        Host ours = world(hero).hosts().get(side == 0 ? b.attacker() : b.defender());
        int foes = f.muster(1 - side).people().size();
        int weight = Math.clamp(foes / 12, 2, 14);
        int renown = (won ? weight : weight / 3) + Math.min(10, felled);
        Rank before = hero.saga().rank();
        hero.sheet().renown(renown);
        if (hero.saga().rank() != before) {
            hero.notice("triumph", Line.of("dynasty.rank." + hero.saga().rank().key()), Line.of("dynasty.notice.rank.text", hero.saga().rank().soldiers()));
        }
        Standing st = hero.saga().standing();
        boolean serves = serves(hero, ours.crown());
        int influence = serves ? (won ? weight : weight / 3) + Math.min(6, felled / 2) : 0;
        if (serves) {
            st.serve(influence);
        }
        // Whoever serves takes a share of what lies about; whoever was hired is paid either way.
        long coin = serves ? won ? 150 + 40L * felled : 0 : pay(foes) + (won ? 40L * felled : 0);
        if (!serves) {
            hero.campaign().sim().apply(new StrategicCommand.PaySword(ours.crown(), pay(foes)));
        }
        hero.sheet().pay(coin);
        st.meet(ours.marshal().value());
        st.regard(ours.marshal().value(), won ? 7 : 3);
        for (HumanoidNpc npc : hero.company().near(STRAY)) {
            hero.company().follower(npc).ifPresent(x -> x.learn(SCARS));
        }
        hero.sync();
        return new Reward(renown, influence, coin);
    }

    /** News of a battle that ended in the world is on its way at once. @param c campaign */
    public static void spread(Campaign c) {
        for (Hero h : Heroes.all()) {
            if (h.campaign() == c && h.isMade()) {
                h.warpath().look();
                h.presence().refresh();
            }
        }
    }

    // ---- as time goes by

    /** Hears the news, and takes a place in the ranks when it is time to. */
    void look() {
        Campaign c = hero.campaign();
        StateView s = world(hero);
        KingdomId mine = crown(hero);
        Set<String> now = new HashSet<>();
        for (War w : s.wars().values()) {
            if (w.involves(mine)) {
                String key = w.attacker().value() + "-" + w.defender().value() + "/" + w.begun();
                if (w.open()) {
                    tell(now, "war/" + key, "battle", Line.of("dynasty.war.declared", name(hero, w.attacker()), name(hero, w.defender())), Line.of("dynasty.war.declared.text"));
                } else {
                    tell(now, "truce/" + key, "crown", Line.of("dynasty.war.truce", name(hero, w.attacker()), name(hero, w.defender())), Line.of("dynasty.war.truce.text"));
                }
            }
        }
        for (Host h : s.hosts().values()) {
            if (h.crown().equals(mine) && !h.garrison() && h.stage() == Host.Stage.GATHERING) {
                tell(now, "host/" + h.id(), "battle", Line.of("dynasty.war.banners", name(hero, h.crown())),
                        Line.of("dynasty.war.banners.text", s.lords().get(h.marshal()).name(), hero.name(h.at())));
            }
        }
        sieges(now, s, mine);
        for (Treaty t : s.treaties()) {
            if (t.binds(mine)) {
                tell(now, "treaty/" + t.kind() + t.pair() + t.since(), "crown", Line.of("dynasty.war.sealed." + t.kind().key(), name(hero, mine), name(hero, t.other(mine))),
                        Line.of("dynasty.war.sealed.text", Math.max(1, t.until() - t.since())));
            }
        }
        FieldBattle in = Battles.of(hero.player());
        for (Battle b : s.battles().values()) {
            Host a = s.hosts().get(b.attacker());
            Host d = s.hosts().get(b.defender());
            boolean ours = a.crown().equals(mine) || d.crown().equals(mine);
            double far = Math.hypot(b.x() - hero.player().getX(), b.z() - hero.player().getZ());
            if ((ours || far < NEWS) && b.assault()) {
                tell(now, "battle/" + b.id(), "battle", Line.of("dynasty.war.storm", name(hero, a.crown()), hero.name(b.near())), Line.of("dynasty.war.storm.text", hours(Theatre.hours(c, b)).nested()));
            } else if (ours || far < NEWS) {
                tell(now, "battle/" + b.id(), "battle", Line.of("dynasty.war.facing", name(hero, a.crown()), name(hero, d.crown())),
                        Line.of("dynasty.war.facing.text", hero.name(b.near()), hours(Theatre.hours(c, b)).nested()));
            }
            FieldBattle f = Theatre.at(b.id());
            if (f != null && in == null && far < RANKS && hero.player().isAlive() && !hero.player().isSpectator() && f.stage() != FieldBattle.Stage.OVER
                    && (serves(hero, a.crown()) || serves(hero, d.crown()))) {
                join(hero, f, serves(hero, a.crown()) ? 0 : 1);
            }
        }
        if (in != null && in.id() >= 0 && in.stage() != FieldBattle.Stage.OVER && Math.hypot(in.field().middleX() - hero.player().getX(), in.field().middleZ() - hero.player().getZ()) > STRAY) {
            in.dismiss(hero.player());
            hero.notice("lost", Line.of("dynasty.war.left"), Line.of("dynasty.war.left.text"));
        }
        for (Aftermath a : s.aftermaths()) {
            boolean won = a.winner().equals(mine);
            if ((won || a.loser().equals(mine)) && !fought.contains(a.battle())) {
                tell(now, "after/" + a.battle(), won ? "triumph" : "battle_foe", Line.of("dynasty.war.fought", hero.name(a.near())),
                        Line.of("dynasty.war.fought.text", name(hero, a.winner()), name(hero, a.loser()), a.winnersDead() + a.losersDead()));
            }
        }
        heard.clear();
        heard.addAll(now);
        listening = true;
    }

    /** Walls that are shut in, broken or taken, wherever the player's crown has a part in it or they are near enough to hear of it. */
    private void sieges(Set<String> now, StateView s, KingdomId mine) {
        for (Siege g : s.sieges().values()) {
            KingdomId by = s.hosts().get(g.host()).crown();
            KingdomId of = s.kingdomOf(s.settlements().get(g.at()));
            if (by.equals(mine) || of.equals(mine) || near(g.at())) {
                String icon = of.equals(mine) ? "battle_foe" : "battle";
                tell(now, "siege/" + g.at() + "/" + g.begun(), icon, Line.of("dynasty.war.siege", hero.name(g.at())), Line.of("dynasty.war.siege.text", name(hero, by), name(hero, of)));
                if (g.breached()) {
                    tell(now, "breach/" + g.at() + "/" + g.begun(), icon, Line.of("dynasty.war.breach", hero.name(g.at())), Line.of("dynasty.war.breach.text"));
                }
            }
        }
        for (Settlement x : s.settlements().values()) {
            KingdomId k = x.ruined() ? null : s.kingdomOf(x);
            KingdomId before = k == null ? owners.remove(x.id()) : owners.put(x.id(), k);
            if (before != null && k != null && !before.equals(k) && (before.equals(mine) || k.equals(mine) || near(x.id()))) {
                hero.notice(k.equals(mine) ? "triumph" : before.equals(mine) ? "battle_foe" : "crown", Line.of("dynasty.war.taken", x.name()), Line.of("dynasty.war.taken.text", name(hero, k), name(hero, before)));
            }
        }
    }

    private boolean near(SettlementId at) {
        SettlementSite s = hero.campaign().sim().map().site(at);
        return Math.hypot(s.x() - hero.player().getX(), s.z() - hero.player().getZ()) < NEWS;
    }

    private void tell(Set<String> now, String what, String icon, Line title, Line text) {
        now.add(what);
        if (listening && !heard.contains(what)) {
            hero.notice(icon, title, text);
        }
    }

    /** Peace never lasts where the player lives. */
    void daily() {
        StateView s = world(hero);
        KingdomId mine = crown(hero);
        long today = s.day();
        boolean lately = s.wars().values().stream().filter(w -> w.involves(mine)).anyMatch(w -> w.open() || w.truce() - Warfare.TRUCE > today - BOREDOM);
        if (today >= SETTLED && !lately && !s.kingdoms().get(mine).fallen()) {
            hero.campaign().sim().apply(new StrategicCommand.Provoke(mine));
        }
    }

    // ---- what the compass and the map show

    void marks(BlockPos at, List<Topics.Mark> out) {
        StateView s = world(hero);
        KingdomId mine = crown(hero);
        for (Battle b : s.battles().values()) {
            KingdomId a = s.hosts().get(b.attacker()).crown();
            KingdomId d = s.hosts().get(b.defender()).crown();
            if (a.equals(mine) || d.equals(mine) || Math.hypot(b.x() - at.getX(), b.z() - at.getZ()) < NEWS) {
                out.add(new Topics.Mark("battle", Line.of("dynasty.war.mark.battle", name(hero, a), name(hero, d)), b.x(), at.getY(), b.z()));
            }
        }
        for (Siege g : s.sieges().values()) {
            SettlementSite x = hero.campaign().sim().map().site(g.at());
            if (near(g.at())) {
                out.add(new Topics.Mark("battle", Line.of("dynasty.war.mark.siege", hero.name(g.at())), x.x(), at.getY(), x.z()));
            }
        }
        for (Host h : s.hosts().values()) {
            double[] w = h.garrison() || h.stage() == Host.Stage.BESIEGING || h.stage() == Host.Stage.FACING || h.troops().size() == 0 ? null : Hosts.where(hero.campaign(), h);
            if (w != null && Math.hypot(w[0] - at.getX(), w[1] - at.getZ()) < SIGHT) {
                out.add(new Topics.Mark("host", Line.of("dynasty.war.mark.host", name(hero, h.crown())), (int) w[0], at.getY(), (int) w[1]));
            }
        }
    }

    List<Topics.Army> armies() {
        StateView s = world(hero);
        KingdomId mine = crown(hero);
        List<Topics.Army> out = new ArrayList<>();
        for (Host h : s.hosts().values()) {
            if (h.garrison()) {
                // Whoever holds the walls is at home.
                continue;
            }
            Battle b = battle(hero, h);
            int x;
            int z;
            if (b != null) {
                x = (int) (b.x() + (b.attacks(h.id()) ? -b.faceX() : b.faceX()) * 40);
                z = (int) (b.z() + (b.attacks(h.id()) ? -b.faceZ() : b.faceZ()) * 40);
            } else if (h.stage() == Host.Stage.GATHERING || h.stage() == Host.Stage.WAITING) {
                SettlementSite at = hero.campaign().sim().map().site(h.at());
                x = at.x();
                z = at.z();
            } else {
                double[] w = Hosts.where(hero.campaign(), h);
                x = (int) w[0];
                z = (int) w[1];
            }
            out.add(new Topics.Army(name(hero, h.crown()), Heraldry.arms(s, h.crown(), s.kingdoms().get(h.crown()).culture()), name(hero, h.against()), s.lords().get(h.marshal()).name(), h.called().size(), h.stage().name().toLowerCase(Locale.ROOT),
                    h.crown().equals(mine) ? 1 : h.against().equals(mine) ? -1 : 0, x, z, b == null ? -1 : (int) Theatre.hours(hero.campaign(), b)));
        }
        return out;
    }

    List<String> wars() {
        List<String> out = new ArrayList<>();
        for (War w : world(hero).wars().values()) {
            if (w.open()) {
                out.add(name(hero, w.attacker()));
                out.add(name(hero, w.defender()));
            }
        }
        return out;
    }
}
