package dev.dynasty.mod.crime;

import dev.dynasty.content.TroopKind;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.LeaveGoal;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** The bowmen of a place. Its guards send for them when somebody they fight is where no sword gets to, and they go home when it is over. */
public final class Archers {
    /** Blocks from which they come: near enough to shoot soon. */
    private static final double NEAR = 14;
    private static final double FAR = 30;
    private static final int TRIES = 60;
    /** Blocks one of them sees somebody at. */
    private static final double EYES = 44;

    private record Called(SitePlan home, ServerPlayer whom) implements Purpose {
        @Override
        public boolean hostile(HumanoidNpc who, LivingEntity other) {
            return Law.isFighting(other, home);
        }

        @Override
        public double haste() {
            return ArrestGoal.RUN;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            Law.slain(home, by, who);
        }

        @Override
        public void tick(HumanoidNpc who) {
            if (who.tickCount % 10 != 0) {
                return;
            }
            if (!whom.isRemoved() && whom.isAlive() && whom.level() == who.level() && Law.isFighting(whom, home)) {
                if (who.getTarget() == null) {
                    who.setTarget(whom);
                }
            } else if (who.getTarget() == null) {
                who.give(new Leaving(home), new LeaveGoal(who, whom));
            }
        }
    }

    /** On the way home, where nobody minds them unless it all begins again. */
    private record Leaving(SitePlan home) implements Purpose {
        @Override
        public boolean hostile(HumanoidNpc who, LivingEntity other) {
            return Law.isFighting(other, home);
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            Law.slain(home, by, who);
        }
    }

    private Archers() {
    }

    /**
     * Sends for them. They come from around a corner, never out of thin air.
     *
     * @param p whom they are to shoot at
     * @param home whose they are
     * @return whether anybody came
     */
    public static boolean call(ServerPlayer p, SitePlan home) {
        Campaign c = CampaignManager.campaign();
        ServerLevel level = p.level();
        int count = home.info().site().type() == SettlementType.VILLAGE ? 2 : home.info().site().type() == SettlementType.CASTLE ? 4 : 3;
        String role = Campaign.rules().troops(home.info().culture().toString()).stream()
                .filter(t -> t.kind() == (count > 2 ? TroopKind.MARKSMAN : TroopKind.BOWMAN)).findFirst().map(Troop::role).orElseThrow();
        List<Vec3> spots = new ArrayList<>();
        for (int i = 0; i < TRIES && spots.size() < count; i++) {
            double a = level.getRandom().nextDouble() * 2 * Math.PI;
            double r = NEAR + level.getRandom().nextDouble() * (FAR - NEAR);
            int x = (int) Math.floor(p.getX() + Math.cos(a) * r);
            int z = (int) Math.floor(p.getZ() + Math.sin(a) * r);
            if (!level.isPositionEntityTicking(new BlockPos(x, p.getBlockY(), z))) {
                continue;
            }
            BlockPos g = Footing.ground(level, x, z);
            Vec3 at = Vec3.atBottomCenterOf(g);
            // Somebody on a roof is shot at from the street, not from the next roof.
            boolean floor = level.getFluidState(g).isEmpty() && level.getFluidState(g.below()).isEmpty() && Math.abs(g.getY() - Footing.guess(x, z).getY()) <= 2
                    && level.getBlockState(g).getCollisionShape(level, g).isEmpty() && level.getBlockState(g.above()).getCollisionShape(level, g.above()).isEmpty();
            if (floor && spots.stream().noneMatch(s -> s.distanceTo(at) < 1.5) && Footing.unseen(level, at)) {
                spots.add(at);
            }
        }
        for (Vec3 at : spots) {
            HumanoidNpc npc = Cast.stand(c, role, "", at, (float) Math.toDegrees(Math.atan2(at.x - p.getX(), p.getZ() - at.z)));
            var range = npc.getAttribute(Attributes.FOLLOW_RANGE);
            if (range != null) {
                range.setBaseValue(EYES);
            }
            npc.give(new Called(home, p), null);
            if (level.addFreshEntity(npc)) {
                npc.setTarget(p);
            }
        }
        if (!spots.isEmpty()) {
            Vec3 from = spots.getFirst();
            level.playSound(null, from.x, from.y, from.z, DynastySounds.HORN_SHORT, SoundSource.NEUTRAL, 2, 1);
        }
        return !spots.isEmpty();
    }

    /**
     * @param p somebody
     * @return whether one of them has an eye on that player just now
     */
    public static boolean see(ServerPlayer p) {
        return !p.level().getEntitiesOfClass(HumanoidNpc.class, p.getBoundingBox().inflate(EYES),
                n -> n.isAlive() && n.purpose() instanceof Called c && c.whom == p && n.hasLineOfSight(p)).isEmpty();
    }
}
