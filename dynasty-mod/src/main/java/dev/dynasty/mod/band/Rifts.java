package dev.dynasty.mod.band;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Grounds;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The Sundering: once the crown is whole, the ground tears open near one settlement after another. Whoever goes there and stands
 * against what climbs out closes it. If nobody does, the settlement pays for it. It ends when the last emperor has been faced.
 */
public final class Rifts {
    private static final int CHECK = 20;
    private static final String OPEN = "rift/";
    private static final String NEXT = "rift_next/";
    private static final String CLOSED = "rifts_closed/";
    /** How many are open at once, and how many days there are between two of them and until one has done its worst. */
    private static final int MOST = 2;
    private static final int APART = 3;
    private static final int LASTS = 5;
    /** The land gives way without anybody's help if the story is left alone for this long, only more slowly. */
    private static final int LATE = 60;
    private static final int LATE_APART = 7;
    /** Out of so many settlements closest to somebody one is chosen. */
    private static final int CHOICE = 6;
    private static final double SEEN = 110;
    private static final double WAKES = 26;
    private static final double SHOWN = 1600;

    /**
     * The ground stands open.
     *
     * @param at settlement it threatens
     * @param since day on which it opened
     * @param spot where
     */
    public record Rift(SettlementId at, long since, BlockPos spot) {
        private String mark() {
            return OPEN + at.value() + "/" + since;
        }
    }

    private Rifts() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Rifts::tick);
    }

    /**
     * @param c campaign
     * @return those that are open
     */
    public static List<Rift> open(Campaign c) {
        List<Rift> out = new ArrayList<>();
        for (String m : c.marks()) {
            if (m.startsWith(OPEN)) {
                String[] w = m.split("/");
                SettlementId at = new SettlementId(Integer.parseInt(w[1]));
                out.add(new Rift(at, Long.parseLong(w[2]), Grounds.work(c, m, at)));
            }
        }
        return out;
    }

    /**
     * @param c campaign
     * @param at where somebody is
     * @return those they can feel from there
     */
    public static List<Rift> near(Campaign c, BlockPos at) {
        return open(c).stream().filter(r -> Math.hypot(r.spot.getX() - at.getX(), r.spot.getZ() - at.getZ()) < SHOWN).toList();
    }

    /** @return how many days there are between two of them; 0 if the ground holds */
    private static int pace(Campaign c) {
        boolean over = false;
        boolean torn = false;
        boolean late = false;
        for (Hero h : Heroes.all()) {
            if (h.isMade()) {
                double stage = h.value("quest:thirteenth");
                over |= h.value("done:thirteenth") > 0 || stage > 4;
                torn |= stage == 3 || stage == 4;
                late |= h.value("done:bell") > 0 && stage == 0;
            }
        }
        return over ? -1 : torn ? APART : late && c.day() >= LATE ? LATE_APART : 0;
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0 || !server.tickRateManager().runsNormally()) {
            return;
        }
        List<Rift> open = open(c);
        int pace = pace(c);
        if (pace < 0) {
            if (!open.isEmpty()) {
                c.marks().removeIf(m -> m.startsWith(OPEN) || m.startsWith(NEXT));
                tell("won", Line.of("dynasty.notice.rifts.over"), Line.of("dynasty.notice.rifts.over.text"));
            }
            return;
        }
        for (Rift r : open) {
            if (c.day() >= r.since + LASTS && !Raid.is("rift")) {
                worst(c, r);
            } else {
                live(c, r);
            }
        }
        if (pace > 0 && open.size() < MOST && c.day() >= next(c)) {
            tear(c, open);
            c.marks().removeIf(m -> m.startsWith(NEXT));
            c.marks().add(NEXT + (c.day() + pace));
        }
    }

    private static long next(Campaign c) {
        return c.marks().stream().filter(m -> m.startsWith(NEXT)).mapToLong(m -> Long.parseLong(m.substring(NEXT.length()))).max().orElse(0);
    }

    private static void tell(String icon, Line title, Line text) {
        for (Hero h : Heroes.all()) {
            if (h.isMade()) {
                h.notice(icon, title, text);
            }
        }
    }

    /**
     * The ground tears near some settlement not too far from somebody who could do something about it.
     *
     * @param c campaign
     * @param open those that are there already
     */
    static void tear(Campaign c, List<Rift> open) {
        Hero h = null;
        for (Hero one : Heroes.all()) {
            h = h == null && one.isMade() ? one : h;
        }
        if (h == null) {
            return;
        }
        Vec3 from = h.player().position();
        ToDoubleFunction<Settlement> far = s -> {
            SettlementSite at = c.sim().map().site(s.id());
            return Math.hypot(at.x() - from.x, at.z() - from.z);
        };
        List<Settlement> all = c.sim().state().settlements().values().stream().filter(s -> !s.ruined() && open.stream().noneMatch(r -> r.at.equals(s.id())))
                .sorted(Comparator.comparingDouble(far)).limit(CHOICE).toList();
        if (all.isEmpty()) {
            return;
        }
        Settlement s = all.get(c.level().getRandom().nextInt(all.size()));
        c.marks().add(OPEN + s.id().value() + "/" + c.day());
        tell("lost", Line.of("dynasty.notice.rift", s.name()), Line.of("dynasty.notice.rift.text", LASTS));
        for (ServerPlayer p : c.level().players()) {
            Magic.sound(c.level(), p.position(), DynastySounds.TOLL_FAR, 1.4F);
        }
    }

    /** Nobody came. */
    private static void worst(Campaign c, Rift r) {
        c.marks().remove(r.mark());
        c.sim().apply(new StrategicCommand.Scourge(r.at));
        tell("lost", Line.of("dynasty.notice.rift.worst", c.settlement(r.at).name()), Line.of("dynasty.notice.rift.worst.text"));
    }

    private static void live(Campaign c, Rift r) {
        Vec3 at = Vec3.atBottomCenterOf(r.spot);
        if (!Footing.near(c.level(), at, SEEN) || !c.level().isPositionEntityTicking(r.spot)) {
            return;
        }
        BlockPos ground = Footing.ground(c.level(), r.spot.getX(), r.spot.getZ());
        Vec3 mid = Vec3.atBottomCenterOf(ground);
        Magic.show(c.level(), new SpellFx(SpellFx.Kind.RIFT, "star", -1, mid, 1.2F), SEEN);
        if (c.level().getGameTime() / CHECK % 5 == 0) {
            Magic.sound(c.level(), mid, DynastySounds.BEACON, 0.7F);
        }
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.player().isAlive() && !h.player().isSpectator() && h.player().position().distanceTo(mid) < WAKES) {
                Raid.start(c, new Raid.Plan("rift", ground, 24, null, waves(c), List.of("ley_shade", "ash_sentinel"), 0, "star", x -> close(c, r, x), () -> { }), h);
                return;
            }
        }
    }

    /** The more of them there have been, the worse is what comes out. */
    private static List<List<Raid.Comer>> waves(Campaign c) {
        int n = closed(c);
        Raid.Comer thrall = new Raid.Comer("barrow_thrall");
        Raid.Comer shade = new Raid.Comer("ley_shade");
        Raid.Comer ash = new Raid.Comer("ash_sentinel");
        Raid.Comer miner = new Raid.Comer("blighted_miner");
        String[][] great = {{"blighted_foreman", "What Was the Foreman"}, {"barrow_king", "A King of Nowhere"}, {"exarch", "An Exarch Without Orders"}};
        String[] g = great[n % great.length];
        Raid.Comer last = new Raid.Comer(g[0], g[1], 0.4 + 0.04 * Math.min(5, n));
        List<Raid.Comer> second = new ArrayList<>(List.of(shade, ash, miner));
        if (n > 2) {
            second.add(shade);
        }
        return List.of(List.of(thrall, shade, miner), second, List.of(last, shade, ash));
    }

    private static int closed(Campaign c) {
        return c.marks().stream().filter(m -> m.startsWith(CLOSED)).mapToInt(m -> Integer.parseInt(m.substring(CLOSED.length()))).max().orElse(0);
    }

    private static void close(Campaign c, Rift r, Hero h) {
        Vec3 mid = Vec3.atBottomCenterOf(Footing.ground(c.level(), r.spot.getX(), r.spot.getZ()));
        if (c.marks().remove(r.mark())) {
            int n = closed(c) + 1;
            c.marks().removeIf(m -> m.startsWith(CLOSED));
            c.marks().add(CLOSED + n);
            Magic.show(c.level(), new SpellFx(SpellFx.Kind.TOLL, "star", -1, mid.add(0, 4, 0), 3));
            Magic.show(c.level(), new SpellFx(SpellFx.Kind.ERUPT, "star", -1, mid, 4));
            Magic.sound(c.level(), mid, DynastySounds.SEAL, 1.6F);
        }
        h.hear("close:rift");
        h.perform(Deed.parse("renown 6"));
        h.perform(Deed.parse("give dynasty:imperial_steel 1"));
        h.coin(1500);
        h.thank(r.at, 6);
        h.notice("triumph", Line.of("dynasty.notice.rift.closed", c.settlement(r.at).name()), Line.of("dynasty.notice.rift.closed.text"));
    }
}
