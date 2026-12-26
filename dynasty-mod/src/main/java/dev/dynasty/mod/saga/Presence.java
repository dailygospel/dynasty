package dev.dynasty.mod.saga;

import dev.dynasty.mod.band.Rifts;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.stage.Marks;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.story.Lead;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.QuestLog;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Where a player is, what is around them, and what their compass should show. */
final class Presence {
    private static final int LOOK = 20;
    private static final int REALM = 100;
    private static final int CAMP = 34;
    private static final double SIGHT = 900;
    /** From how far a door in a hillside is seen. */
    private static final double GLIMPSE = 220;
    /** How near a place has to be to draw it. */
    private static final double SIGHTED = 46;
    /** Ticks between two autosaves, however much happens. */
    private static final int CALM = 2400;

    private final Hero hero;
    private String zone = "";
    private String place = "";
    private long day = -1;
    private Topics.World told;
    private Topics.Realm realm;
    private Topics.Court court;
    private Topics.Crowns crowns;
    private Topics.Throne throne = Topics.Throne.NONE;
    private int sinceSave;
    private boolean soon;

    Presence(Hero hero) {
        this.hero = hero;
    }

    void refresh() {
        soon = true;
    }

    /** The answer to an order goes out at once: with a book open the game may stand still, and nothing would tell of it. */
    void answer() {
        realm();
    }

    /** Everything is told again, to a player who has just come. */
    void reset() {
        told = null;
        realm = null;
        court = null;
        crowns = null;
        soon = true;
    }

    void tick() {
        sinceSave++;
        int t = hero.player().tickCount;
        if (t % LOOK == 0 || soon) {
            soon = false;
            look();
        }
        if (t % REALM == 1 || realm == null) {
            realm();
        }
    }

    private void look() {
        Campaign c = hero.campaign();
        BlockPos at = hero.player().blockPosition();
        String z = "wild";
        String people = "";
        String kind = "";
        String known = "";
        Line name = Line.NONE;
        if (c.land().vault().holds(at.getX(), at.getY(), at.getZ())) {
            z = "vault";
            known = z;
            name = Line.of("dynasty.place.vault");
        } else if (c.land().delveAt(at.getX(), at.getY(), at.getZ()) instanceof Delve d) {
            z = "delve";
            kind = d.kind();
            known = Chronicle.wild(d.place());
            name = Line.plain(c.sim().map().pointsOfInterest().get(d.place()).name());
        } else {
            SitePlan plan = c.planAt(at, 6);
            if (plan != null) {
                z = Townsfolk.zone(plan);
                people = plan.info().culture().path();
                known = Chronicle.settlement(plan.info().site().id().value());
                name = Line.plain(plan.info().name());
            } else {
                List<PointOfInterest> wilds = c.sim().map().pointsOfInterest();
                for (int i = 0; i < wilds.size(); i++) {
                    PointOfInterest p = wilds.get(i);
                    if (p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT && Math.hypot(p.x() - at.getX(), p.z() - at.getZ()) < CAMP) {
                        z = "camp";
                        known = Chronicle.wild(i);
                        name = Line.plain(p.name());
                    }
                }
            }
        }
        boolean first = !known.isEmpty() && hero.isMade() && hero.saga().chronicle().visit(known);
        String title = name.text().isEmpty() ? name.key() : name.text();
        if (!title.equals(place)) {
            boolean left = !place.isEmpty() && title.isEmpty();
            place = title;
            String sort = "dynasty.zone." + (kind.isEmpty() ? z : kind);
            if (!title.isEmpty() && hero.isMade()) {
                hero.notice("place", name, first ? Line.of("dynasty.zone.first", "@" + sort) : Line.of(sort));
            }
            if ((!title.isEmpty() || left) && !zone.isEmpty()) {
                autosave(false);
            }
        }
        zone = z;
        if (hero.isMade()) {
            if (day != c.day()) {
                if (day >= 0) {
                    autosave(false);
                }
                day = c.day();
            }
            Counters.daily(hero);
            sights(at);
        }
        List<Lead> leads = hero.isMade() ? Lead.open(Campaign.rules().leads().values(), hero) : List.of();
        Map<String, String> names = hero.names();
        Topics.World now = new Topics.World(c.day(), c.minute(), name, z, people, marks(at, leads), names, hero.company().health(),
                hero.saga().contracts().stream().map(w -> new Topics.Work(w.id(), Counters.title(hero, w), Counters.text(hero, w), Counters.step(hero, w), w.isReady())).toList(),
                leads.stream().map(l -> new Topics.Lead(Line.fill("dynasty.lead." + l.id(), l.text(), names), Line.fill("dynasty.lead." + l.id() + ".how", l.how(), names))).toList());
        if (!now.equals(told)) {
            told = now;
            Topics.tell(hero.player(), now);
        }
    }

    /** Places somebody in the company wanted to see. */
    private void sights(BlockPos at) {
        if (hero.value("companion:esmeray") == 0 || hero.value("quest:blank") != 1) {
            return;
        }
        Campaign c = hero.campaign();
        SitePlan plan = hero.here();
        if (plan != null && plan.info().site().id().equals(c.homeland().castle())) {
            hero.hear("visit:castle");
        }
        for (String place : List.of("vault", "vane")) {
            if (Marks.where(c, place).distanceTo(Vec3.atCenterOf(at)) < SIGHTED) {
                hero.hear(place.equals("vane") ? "visit:den" : "visit:vault");
            }
        }
    }

    private List<Topics.Mark> marks(BlockPos at, List<Lead> leads) {
        Campaign c = hero.campaign();
        List<Topics.Mark> out = new ArrayList<>();
        QuestLog log = hero.saga().quests();
        for (Map.Entry<String, QuestLog.Entry> e : log.entries().entrySet()) {
            Quest q = Campaign.rules().quests().get(e.getKey());
            if (q == null || e.getValue().state() != QuestLog.State.ACTIVE) {
                continue;
            }
            Quest.Stage stage = QuestLog.stage(q, e.getValue());
            for (int i = 0; i < stage.goals().size(); i++) {
                Quest.Goal g = stage.goals().get(i);
                Vec3 to = e.getValue().progress(i) >= g.count() ? null : Marks.where(c, g.mark());
                if (to != null) {
                    out.add(new Topics.Mark(log.followed().equals(q.id()) ? "quest" : "side",
                            Line.fill("dynasty.quest." + q.id() + "." + stage.id() + ".goal." + i, g.text(), hero.names()),
                            (int) Math.floor(to.x), (int) Math.floor(to.y), (int) Math.floor(to.z)));
                }
            }
        }
        for (Contract w : hero.saga().contracts()) {
            SitePlan market = Counters.lacking(hero, w) > 0 ? Counters.source(hero, w).orElse(null) : null;
            if (market != null) {
                // Nobody can deliver what they have not bought.
                SettlementSite s = market.info().site();
                Spot stall = Math.hypot(s.x() - at.getX(), s.z() - at.getZ()) < market.reach() + 30 ? Townsfolk.merchant(c, market).orElse(null) : null;
                out.add(new Topics.Mark("work", Line.of("dynasty.work.buy", Counters.goods(hero, w).nested()), stall != null ? stall.x() : s.x(), at.getY(), stall != null ? stall.z() : s.z()));
                continue;
            }
            Vec3 to = Counters.where(hero, w).orElse(null);
            if (to != null) {
                out.add(new Topics.Mark("work", Counters.title(hero, w), (int) Math.floor(to.x), (int) Math.floor(to.y), (int) Math.floor(to.z)));
                continue;
            }
            int x;
            int z;
            if (w.kind() == Contract.Kind.CLEAR && !w.isReady()) {
                x = Counters.hideout(hero, w).x();
                z = Counters.hideout(hero, w).z();
            } else if (w.patron() >= 0) {
                Lord l = Counters.patron(hero, w);
                Party p = c.sim().state().parties().get(l.id());
                SettlementSite seat = c.sim().map().site(new SettlementId(w.from()));
                double[] on = p == null ? new double[] {seat.x(), seat.z()} : p.position(c.sim().map(), 0);
                x = (int) on[0];
                z = (int) on[1];
            } else {
                SettlementSite s = c.sim().map().site(new SettlementId(w.payer()));
                // From afar the place will do; once there, one looks for a person.
                boolean there = Math.hypot(s.x() - at.getX(), s.z() - at.getZ()) < c.plan(s.id()).reach() + 30;
                x = there ? Counters.paymaster(hero, w).at().x() : s.x();
                z = there ? Counters.paymaster(hero, w).at().z() : s.z();
            }
            out.add(new Topics.Mark("work", Counters.title(hero, w), x, at.getY(), z));
        }
        // With no story and no work under way, the compass points to whatever could be done next.
        boolean idle = hero.saga().contracts().isEmpty() && log.entries().values().stream().noneMatch(e -> e.state() == QuestLog.State.ACTIVE);
        if (idle && !leads.isEmpty()) {
            Lead next = leads.getFirst();
            Vec3 to = Marks.where(c, next.mark());
            if (to != null) {
                out.add(new Topics.Mark("quest", Line.fill("dynasty.lead." + next.id(), next.text(), hero.names()),
                        (int) Math.floor(to.x), (int) Math.floor(to.y), (int) Math.floor(to.z)));
            }
        }
        if (hero.isMade()) {
            hero.warpath().marks(at, out);
            Warhorse horse = hero.stable().apart(at);
            if (horse != null) {
                out.add(new Topics.Mark("horse", Line.of("dynasty.belongings.horse"), horse.getBlockX(), horse.getBlockY(), horse.getBlockZ()));
            }
            hero.saga().chronicle().sought().ifPresent(s -> out.add(new Topics.Mark("stash", Line.of("dynasty.belongings.stash"), s.x(), s.y(), s.z())));
        }
        Rifts.near(c, at).forEach(r -> out.add(new Topics.Mark("rift", Line.of("dynasty.rift", hero.name(r.at())), r.spot().getX(), r.spot().getY(), r.spot().getZ())));
        for (Delve d : c.land().delves()) {
            // A door in a hillside is seen once one is close; whoever has been there finds it again from further away.
            double far = Math.hypot(d.x() - at.getX(), d.z() - at.getZ());
            if (far < (hero.saga().chronicle().knows(Chronicle.wild(d.place())) ? SIGHT : GLIMPSE)) {
                out.add(new Topics.Mark("delve", Line.plain(c.sim().map().pointsOfInterest().get(d.place()).name()), d.x(), d.y(), d.z()));
            }
        }
        for (SitePlan p : c.land().plans()) {
            SettlementSite s = p.info().site();
            if (!p.info().ruined() && Math.hypot(s.x() - at.getX(), s.z() - at.getZ()) < SIGHT) {
                out.add(new Topics.Mark(Townsfolk.zone(p), Line.plain(p.info().name()), s.x(), s.groundY(), s.z()));
            }
        }
        return out;
    }

    private void realm() {
        Campaign c = hero.campaign();
        StateView s = c.sim().state();
        // Between two strategic hours the parties go on walking.
        double further = c.level().getOverworldClockTime() % 1000 / 1000.0 * dev.dynasty.strategy.travel.Wayfaring.PACE;
        List<Topics.Rider> riders = new ArrayList<>();
        for (Party p : s.parties().values()) {
            double[] at = p.position(c.sim().map(), p.marching() ? further : 0);
            riders.add(new Topics.Rider(Townsfolk.styled(hero.campaign(), s.lords().get(p.leader())), p.soldiers(), (int) at[0], (int) at[1]));
        }
        Map<Integer, String> owners = new HashMap<>();
        s.settlements().values().forEach(x -> owners.put(x.id().value(), x.ruined() ? "" : s.kingdoms().get(s.kingdomOf(x)).name()));
        Topics.Realm now = new Topics.Realm(riders, owners, hero.warpath().armies(), hero.warpath().wars());
        if (!now.equals(realm)) {
            realm = now;
            Topics.tell(hero.player(), now);
        }
        Topics.Court place = hero.isMade() ? Court.page(hero) : null;
        if (place != null && !place.equals(court)) {
            court = place;
            Topics.tell(hero.player(), place);
        }
        Topics.Crowns all = hero.isMade() ? Council.page(hero) : null;
        if (all != null && !all.equals(crowns)) {
            crowns = all;
            Topics.tell(hero.player(), all);
        }
        Topics.Throne own = hero.isMade() ? Throne.page(hero) : Topics.Throne.NONE;
        if (!own.equals(throne)) {
            throne = own;
            Topics.tell(hero.player(), own);
        }
    }

    /** @param certainly whether to save even if it was done just now */
    void autosave(boolean certainly) {
        if (certainly || sinceSave > CALM) {
            sinceSave = 0;
            hero.campaign().server().saveEverything(true, false, false);
            Topics.tell(hero.player(), new Topics.Scene("saved"));
        }
    }
}
