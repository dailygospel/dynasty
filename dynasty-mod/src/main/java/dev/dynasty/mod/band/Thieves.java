package dev.dynasty.mod.band;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.stage.Grounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The three who carried off the seed grain, and the fire they sit around until somebody comes for it. */
public final class Thieves {
    private static final int CHECK = 20;
    private static final double WAKE = 96;
    private static final double SLEEP = 140;
    private static final double HEARD = 60;
    private static final int STAGE = 4;
    private static final int BAND = 3;

    private static final List<HumanoidNpc> HERE = new ArrayList<>();

    private Thieves() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Thieves::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> HERE.clear());
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0 || !server.tickRateManager().runsNormally()) {
            return;
        }
        HERE.removeIf(n -> n.isRemoved() || !n.isAlive());
        int left = 0;
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.value("quest:arrival") == STAGE) {
                left = Math.max(left, BAND - h.saga().quests().entries().get("arrival").progress(0));
            }
        }
        if (left == 0 && HERE.isEmpty()) {
            return;
        }
        ServerLevel level = c.level();
        BlockPos camp = Grounds.thieves(c);
        Vec3 at = Vec3.atBottomCenterOf(camp);
        if (!Footing.near(level, at, SLEEP)) {
            HERE.forEach(HumanoidNpc::discard);
            HERE.clear();
        } else if (left > 0 && HERE.isEmpty() && Footing.near(level, at, WAKE) && level.hasChunksAt(camp.offset(-16, 0, -16), camp.offset(16, 0, 16))
                && level.isPositionEntityTicking(camp)) {
            BlockPos ground = Footing.ground(level, camp.getX(), camp.getZ());
            BlockPos fire = c.marks().add("camp/thieves") ? Camp.build(level, ground, RandomSource.create(level.getSeed() ^ 0x6772_6169_6eL)) : ground;
            sit(c, level, fire, left);
        }
    }

    private static void sit(Campaign c, ServerLevel level, BlockPos fire, int count) {
        for (int i = 0; i < count; i++) {
            for (int tries = 0; tries < 12; tries++) {
                double a = (i + level.getRandom().nextDouble() * 0.5) / count * Math.PI * 2;
                double d = 2.6 + tries * 0.3;
                BlockPos p = Footing.ground(level, (int) Math.round(fire.getX() + Math.cos(a) * d), (int) Math.round(fire.getZ() + Math.sin(a) * d));
                HumanoidNpc npc = Cast.stand(c, "thief", "", Vec3.atBottomCenterOf(p), (float) Math.toDegrees(a) + 90);
                if (Math.abs(p.getY() - fire.getY()) > 4 || !level.noCollision(npc)) {
                    npc.discard();
                    continue;
                }
                npc.give(new Thief(), null);
                npc.setHomeTo(fire, 9);
                level.addFreshEntity(npc);
                HERE.add(npc);
                break;
            }
        }
    }

    private static final class Thief implements Purpose {
        /** However one of them met their end, they will not carry off any more grain. */
        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            for (Hero h : Heroes.all()) {
                if (h.isMade() && h.player().distanceTo(who) < HEARD) {
                    h.hear("slay:thief");
                }
            }
        }
    }
}
