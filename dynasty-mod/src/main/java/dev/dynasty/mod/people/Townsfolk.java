package dev.dynasty.mod.people;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.crime.ArrestGoal;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Resident;
import dev.dynasty.terrain.people.Stop;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Puts the people of a settlement into their houses, fields and workshops while a player is near. They are wherever their
 * day has brought them, whether anybody watched them go there or not.
 */
public final class Townsfolk {
    private static final int CHECK = 20;
    private static final List<String> PAYING = List.of("reeve", "innkeeper", "captain");
    /** Who gets letters. */
    private static final List<String> READING = List.of("smith", "priest", "merchant", "commoner");
    private static final List<String> NEEDED = List.of("reeve", "innkeeper", "magister", "smith");
    private static final int COME = 118;
    private static final int GO = 150;
    /** Days until somebody else has taken over a dead person's work. */
    private static final int MOURNING = 4;
    /** How many appear at once, so that arriving in a town does not stop the game. */
    private static final int AT_ONCE = 4;

    private record Seat(SettlementId home, int slot) {
    }

    private static final Map<Seat, HumanoidNpc> HERE = new HashMap<>();
    private static final Map<Seat, Long> DEAD = new HashMap<>();

    /** Somebody with a home, a trade and an opinion. */
    public static final class Neighbour implements Purpose {
        private final SitePlan plan;
        private final Resident who;
        private final String dialogue;
        private final Line name;

        private Neighbour(SitePlan plan, Resident who, String dialogue, Line name) {
            this.plan = plan;
            this.who = who;
            this.dialogue = dialogue;
            this.name = name;
        }

        /** @return where they live */
        public SitePlan home() {
            return plan;
        }

        /** @return who they are */
        public Resident who() {
            return who;
        }

        /** @return their name */
        public Line name() {
            return name;
        }

        /** @return whether keeping the peace is their trade */
        public boolean isGuard() {
            return who.role().equals("guard");
        }

        @Override
        public boolean hostile(HumanoidNpc npc, LivingEntity other) {
            return isGuard() && Law.isFighting(other, plan);
        }

        @Override
        public String talk(HumanoidNpc npc, ServerPlayer player) {
            return dialogue;
        }

        @Override
        public LordId lord() {
            return who.role().equals("lord") ? holder(CampaignManager.campaign(), plan).id() : null;
        }

        /** Whoever the stories cannot do without goes down on one knee, and gets up again. */
        @Override
        public boolean spared(HumanoidNpc npc, LivingEntity by) {
            if (!NEEDED.contains(who.role())) {
                return false;
            }
            npc.setHealth(npc.getMaxHealth() / 2);
            return true;
        }

        @Override
        public void fallen(HumanoidNpc npc, LivingEntity by) {
            Campaign c = CampaignManager.campaign();
            if (c != null) {
                DEAD.put(new Seat(plan.info().site().id(), who.slot()), c.day());
                Law.slain(plan, by, npc);
            }
        }
    }

    private Townsfolk() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Townsfolk::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            HERE.clear();
            DEAD.clear();
        });
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0 || !server.tickRateManager().runsNormally()) {
            return;
        }
        ServerLevel level = c.level();
        HERE.entrySet().removeIf(e -> {
            HumanoidNpc npc = e.getValue();
            if (npc.isRemoved()) {
                return true;
            }
            SitePlan plan = c.plan(e.getKey().home);
            boolean deposed = npc.purpose() instanceof Neighbour n && n.who.role().equals("lord") && npc.partner() == null && absent(c, plan, n.who) && Footing.unseen(level, npc.position());
            if (deposed || !Footing.near(level, middle(plan), plan.reach() + GO)) {
                npc.discard();
                return true;
            }
            return false;
        });
        int room = AT_ONCE;
        for (SitePlan plan : c.land().plans()) {
            if (room <= 0 || plan.info().ruined() || !Footing.near(level, middle(plan), plan.reach() + COME)) {
                continue;
            }
            for (Resident r : c.folk(plan)) {
                Seat seat = new Seat(plan.info().site().id(), r.slot());
                if (room > 0 && !HERE.containsKey(seat) && DEAD.getOrDefault(seat, -99L) + MOURNING < c.day() && arrive(c, plan, r, seat)) {
                    room--;
                }
            }
        }
    }

    private static Vec3 middle(SitePlan plan) {
        return new Vec3(plan.info().site().x(), plan.info().site().groundY(), plan.info().site().z());
    }

    private static boolean arrive(Campaign c, SitePlan plan, Resident r, Seat seat) {
        ServerLevel level = c.level();
        Stop at = r.at(c.day(), c.minute());
        BlockPos p = new BlockPos(at.spot().x(), at.spot().y(), at.spot().z());
        if (!level.isPositionEntityTicking(p) || absent(c, plan, r)) {
            return false;
        }
        HumanoidNpc npc = DynastyEntities.person(r.role()).create(level, EntitySpawnReason.EVENT);
        npc.setLook(r.woman(), r.look());
        boolean home = plan.info().site().id().equals(c.homeland().home());
        boolean town = plan.info().site().id().equals(c.homeland().town());
        String dialogue = switch (r.role()) {
            case "commoner" -> "villager";
            case "reeve" -> home ? "maud" : "reeve";
            case "magister" -> town ? "corvane" : "villager";
            default -> r.role();
        };
        Line name = name(c, plan, r);
        Vec3 on = Footing.on(level, at.spot());
        npc.snapTo(on.x, on.y, on.z, at.spot().yaw(), 0);
        npc.setYBodyRot(at.spot().yaw());
        npc.setYHeadRot(at.spot().yaw());
        npc.setName(name.text());
        npc.setOpen(true);
        npc.pose(at.clip(), at.rest());
        npc.give(new Neighbour(plan, r, dialogue, name), new RoutineGoal(npc, () -> r.at(c.day(), c.minute())));
        if (r.role().equals("guard")) {
            npc.duty(new ArrestGoal(npc));
        }
        if (level.addFreshEntity(npc)) {
            HERE.put(seat, npc);
            return true;
        }
        return false;
    }

    private static Line name(Campaign c, SitePlan plan, Resident r) {
        SettlementId at = plan.info().site().id();
        return Line.plain(at.equals(c.homeland().home()) && r.role().equals("reeve") ? "Maud" : at.equals(c.homeland().town()) && r.role().equals("magister") ? "Corvane"
                : r.role().equals("lord") ? styled(c, holder(c, plan)) : r.name());
    }

    /**
     * Somebody who pays for work.
     *
     * @param name what they are called
     * @param role what they are
     * @param at where they are to be found just now
     */
    public record Paymaster(String name, String role, Spot at) {
    }

    /**
     * @param c campaign
     * @param where a settlement
     * @return who hands out the pay for its notices
     */
    public static Paymaster paymaster(Campaign c, SettlementId where) {
        SitePlan plan = c.plan(where);
        return c.folk(plan).stream().filter(r -> PAYING.contains(r.role())).findFirst()
                .map(r -> new Paymaster(name(c, plan, r).text(), r.role(), r.at(c.day(), c.minute()).spot())).orElseThrow();
    }

    /**
     * @param c campaign
     * @param plan a settlement
     * @return where somebody who trades in goods is just now; empty if nobody there does
     */
    public static Optional<Spot> merchant(Campaign c, SitePlan plan) {
        return c.folk(plan).stream().filter(r -> r.role().equals("merchant")).findFirst().map(r -> r.at(c.day(), c.minute()).spot());
    }

    /**
     * Somebody a letter can be for.
     *
     * @param name what they are called
     * @param role what they are
     * @param slot which of the people who live there
     * @param at where they are to be found just now
     */
    public record Addressee(String name, String role, int slot, Spot at) {
    }

    /**
     * @param c campaign
     * @param where a settlement
     * @param dice any number; the same one always means the same person
     * @return somebody there who is easy to find and does not hand out pay
     */
    public static Addressee addressee(Campaign c, SettlementId where, int dice) {
        SitePlan plan = c.plan(where);
        List<Resident> all = c.folk(plan).stream().filter(r -> READING.contains(r.role())).toList();
        if (all.isEmpty()) {
            all = c.folk(plan).stream().filter(r -> PAYING.contains(r.role())).toList();
        }
        Resident r = all.get(Math.floorMod(dice, all.size()));
        return new Addressee(name(c, plan, r).text(), r.role(), r.slot(), r.at(c.day(), c.minute()).spot());
    }

    /** A lord who is on the road is not at home. */
    private static boolean absent(Campaign c, SitePlan plan, Resident r) {
        if (!r.role().equals("lord")) {
            return false;
        }
        if (c.sim().state().clans().get(c.settlement(plan.info().site().id()).owner()).player()) {
            // The seat is the player's own, and stays empty until they sit down on it.
            return true;
        }
        var party = c.sim().state().parties().get(holder(c, plan).id());
        return party != null && (party.marching() || !party.at().equals(plan.info().site().id()));
    }

    /**
     * @param c campaign
     * @param plan a settlement
     * @return the head of the clan that holds it
     */
    public static Lord holder(Campaign c, SitePlan plan) {
        Settlement s = c.settlement(plan.info().site().id());
        return c.sim().state().lords().get(c.sim().state().clans().get(s.owner()).head());
    }

    /**
     * @param c campaign
     * @param l a lord
     * @return their name and their house's; there is an Aldric in every other castle
     */
    public static String styled(Campaign c, Lord l) {
        return l.name() + " " + c.sim().state().clans().get(l.clan()).name();
    }

    /**
     * @param plan a settlement
     * @return kind of place, as the player's compass and music know it
     */
    public static String zone(SitePlan plan) {
        SettlementType t = plan.info().site().type();
        return t.name().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * @param slot whom to find
     * @param home where they live
     * @return the person, if they are in the world just now; null otherwise
     */
    public static HumanoidNpc find(SettlementId home, int slot) {
        return HERE.get(new Seat(home, slot));
    }
}
