package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.RoutineGoal;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.terrain.Look;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Stop;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

/**
 * Lays the blocks of buildings that crews are at work on, in step with the hours of the campaign, whether that takes an
 * afternoon of watching or one night's sleep; and takes down what is no longer wanted.
 */
final class Builders {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Blocks laid at most in one tick, when there is much to catch up on. */
    private static final int HASTE = 48;
    /** Up to this many at a time are seen and heard. */
    private static final int HEARD = 3;
    private static final int SAVE = 40;
    /** Distance at which a crew is worth having. */
    private static final double SEEN = 72;
    private static final double GONE = 100;
    private static final int HANDS = 3;
    /** Ticks somebody hammers in one place. */
    private static final int TURN = 260;
    /** Footings below a floor where the ground falls away. */
    private static final int DEEPEST = 12;

    /** A building in a holding. */
    record Key(SettlementId at, int id) {
    }

    /** What is happening at a site. */
    private static final class Site {
        private int laid;
        private boolean unsaved;
        private final List<HumanoidNpc> crew = new ArrayList<>();
        /** Around where the last block went. */
        private BlockPos busy = BlockPos.ZERO;
    }

    /** Blocks that are being taken down again, the last laid first. */
    private record Wreck(int floor, Deque<Map.Entry<BlockPos, BlockState>> left) {
    }

    private static final Map<Key, Site> SITES = new HashMap<>();
    private static final List<Wreck> WRECKS = new ArrayList<>();

    private Builders() {
    }

    static void clear() {
        SITES.clear();
        WRECKS.clear();
    }

    /**
     * @param c campaign
     * @param at holding
     * @return what its houses are made of
     */
    static Look look(Campaign c, SettlementId at) {
        return c.plan(at).look();
    }

    /**
     * @param c campaign
     * @param at holding
     * @param b a building put up by builders
     * @return its blocks
     */
    static Draft draft(Campaign c, SettlementId at, Building b) {
        return Draft.of(c.server(), b.plan(), b.turns(), look(c, at));
    }

    /**
     * @param c campaign
     * @param at holding
     * @param b a building
     * @return whether every block of it has been laid
     */
    static boolean isDone(Campaign c, SettlementId at, Building b) {
        return b.byHand() || b.laid() >= draft(c, at, b).blocks().size();
    }

    /**
     * @param c campaign
     * @return the hour, with what has passed of it
     */
    static double hour(Campaign c) {
        return c.sim().clock().tick() + c.level().getOverworldClockTime() % 1000 / 1000.0;
    }

    /**
     * Looks after every site near a player.
     *
     * @param c campaign
     * @param level the land
     * @param now server tick
     */
    static void tick(Campaign c, ServerLevel level, int now) {
        Set<Key> open = new java.util.HashSet<>();
        for (var e : c.sim().state().estates().values()) {
            for (Building b : e.buildings()) {
                if (!isDone(c, e.settlement(), b)) {
                    Key k = new Key(e.settlement(), b.id());
                    open.add(k);
                    work(c, level, k, b, now);
                }
            }
        }
        for (Iterator<Map.Entry<Key, Site>> i = SITES.entrySet().iterator(); i.hasNext();) {
            Map.Entry<Key, Site> s = i.next();
            if (!open.contains(s.getKey())) {
                s.getValue().crew.forEach(Builders::home);
                i.remove();
            }
        }
        for (Iterator<Wreck> i = WRECKS.iterator(); i.hasNext();) {
            if (!fell(level, i.next())) {
                i.remove();
            }
        }
    }

    private static void work(Campaign c, ServerLevel level, Key k, Building b, int now) {
        Box box = b.box();
        if (!level.hasChunksAt(box.x0() - 1, box.z0() - 1, box.x1() + 1, box.z1() + 1)) {
            return;
        }
        Site s = SITES.computeIfAbsent(k, x -> {
            Site fresh = new Site();
            fresh.laid = b.laid();
            return fresh;
        });
        Draft d = draft(c, k.at, b);
        if (s.laid == 0) {
            ground(level, box, d.plan().sink());
        }
        int due = b.state() == Building.State.RAISING ? (int) (d.blocks().size() * b.progress(hour(c))) : d.blocks().size();
        // The first course goes down at once, so that one sees where it will stand.
        due = Math.max(1, due);
        int n = Math.min(due - s.laid, HASTE);
        for (int i = 0; i < n; i++) {
            Draft.Laid l = d.blocks().get(s.laid++);
            BlockPos at = l.at().offset(box.x0(), box.y0(), box.z0());
            lay(level, at, l);
            s.busy = at;
            s.unsaved = true;
            if (n <= HEARD) {
                show(level, at, l.state());
            }
        }
        if (s.unsaved && (now % SAVE == 0 || s.laid == d.blocks().size())) {
            s.unsaved = false;
            c.sim().apply(new HoldingCommand.Lay(k.at, k.id, s.laid));
        }
        if (now % 20 == 0) {
            crew(c, level, b, s);
        }
    }

    private static void lay(ServerLevel level, BlockPos at, Draft.Laid l) {
        // Whoever stands in the way is lifted onto the wall rather than walled in.
        if (!l.state().getCollisionShape(level, at).isEmpty()) {
            for (ServerPlayer p : level.players()) {
                if (p.getBoundingBox().intersects(Vec3.atLowerCornerOf(at), Vec3.atLowerCornerOf(at).add(1, 1, 1)) && !p.isSpectator()) {
                    p.teleportTo(p.getX(), at.getY() + 1.0, p.getZ());
                }
            }
        }
        level.setBlock(at, l.state(), QUIET);
        BlockEntity box = l.data() == null ? null : level.getBlockEntity(at);
        if (box != null) {
            box.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), l.data()));
            box.setChanged();
        }
    }

    private static void show(ServerLevel level, BlockPos at, BlockState state) {
        BlockSoundSet sounds = state.getSounds(level);
        sounds.placeSound().ifPresent(s -> level.playSound(null, at, s.value(), SoundSource.BLOCKS, 0.7F, sounds.pitch() * 0.9F));
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 10, 0.35, 0.35, 0.35, 0.02);
    }

    /** Brings the plot to the height of the floor: footings where the ground falls away, a cutting where it rises. */
    private static void ground(ServerLevel level, Box box, int sink) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int floor = box.y0() + sink;
        for (int x = box.x0(); x <= box.x1(); x++) {
            for (int z = box.z0(); z <= box.z1(); z++) {
                for (int y = box.y1(); y >= floor; y--) {
                    if (!level.getBlockState(at.set(x, y, z)).isAir()) {
                        level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
                for (int y = floor - 1; y > floor - DEEPEST && !level.getBlockState(at.set(x, y, z)).isCollisionShapeFullBlock(level, at); y--) {
                    level.setBlock(at, Blocks.COBBLESTONE.defaultBlockState(), QUIET);
                }
            }
        }
    }

    // ---- the crew

    private static void crew(Campaign c, ServerLevel level, Building b, Site s) {
        s.crew.removeIf(HumanoidNpc::isRemoved);
        Vec3 middle = new Vec3((b.box().x0() + b.box().x1()) / 2.0, b.box().y0(), (b.box().z0() + b.box().z1()) / 2.0);
        if (!Footing.near(level, middle, GONE)) {
            s.crew.forEach(HumanoidNpc::discard);
            s.crew.clear();
            return;
        }
        int hands = Math.min(HANDS, 1 + b.crew() / 2);
        if (s.crew.size() < hands && Footing.near(level, middle, SEEN)) {
            int i = s.crew.size();
            Stop at = bench(level, b.box(), s, i);
            BlockPos p = new BlockPos(at.spot().x(), at.spot().y(), at.spot().z());
            if (level.isPositionEntityTicking(p)) {
                HumanoidNpc npc = Cast.stand(c, "commoner", "", Footing.on(level, at.spot()), at.spot().yaw());
                npc.setLook(b.id() * 7 + i * 13 + 3);
                npc.setOpen(true);
                npc.give(new Hand(), new RoutineGoal(npc, () -> bench(level, b.box(), s, i)));
                level.addFreshEntity(npc);
                s.crew.add(npc);
            }
        }
    }

    /** Somebody with a hammer. The work goes on without them if they are hurt. */
    private static final class Hand implements Purpose {
        @Override
        public String title() {
            return "dynasty.role.builder";
        }

        @Override
        public void tick(HumanoidNpc who) {
            // In time with the swing of the clip.
            if (who.pastime().equals("work_hammer") && who.tickCount % 24 == 0) {
                who.level().playSound(null, who.blockPosition(), DynastySounds.HAMMER, SoundSource.NEUTRAL, 0.35F, 0.8F + who.getRandom().nextFloat() * 0.15F);
            }
        }
    }

    /** Where one of the crew works just now: outside the walls, near the block that was laid last, facing the house. */
    private static Stop bench(ServerLevel level, Box box, Site s, int who) {
        long turn = level.getGameTime() / TURN + who * 5L;
        int around = 2 * (box.width() + box.depth());
        int from = Math.floorMod((int) (turn * 7 + who * around / HANDS), around);
        for (int i = 0; i < around; i += 2) {
            int at = (from + i) % around;
            int x;
            int z;
            int side;
            if (at < box.width()) {
                x = box.x0() + at;
                z = box.z0() - 1;
                side = 0;
            } else if (at < box.width() + box.depth()) {
                x = box.x1() + 1;
                z = box.z0() + at - box.width();
                side = 1;
            } else if (at < 2 * box.width() + box.depth()) {
                x = box.x1() - (at - box.width() - box.depth());
                z = box.z1() + 1;
                side = 2;
            } else {
                x = box.x0() - 1;
                z = box.z1() - (at - 2 * box.width() - box.depth());
                side = 3;
            }
            BlockPos p = Footing.ground(level, x, z);
            if (Math.abs(p.getY() - box.y0() - 1) <= 3 && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty()) {
                return new Stop(new Spot(p.getX(), p.getY(), p.getZ(), side), Optional.empty(), "work_hammer", Stop.Rest.STAND);
            }
        }
        BlockPos p = Footing.ground(level, box.x0() - 1, box.z0() - 1);
        return new Stop(new Spot(p.getX(), p.getY(), p.getZ(), 0), Optional.empty(), "work_hammer", Stop.Rest.STAND);
    }

    private static void home(HumanoidNpc npc) {
        ServerPlayer near = npc.level().getNearestPlayer(npc, GONE) instanceof ServerPlayer p ? p : null;
        if (near == null) {
            npc.discard();
        } else {
            npc.give(Purpose.NONE, new dev.dynasty.mod.people.LeaveGoal(npc, near));
        }
    }

    // ---- taking down

    /**
     * Has a building that builders put up taken away, down to the grass. What a player keeps in its barrels falls out.
     *
     * @param c campaign
     * @param at holding
     * @param b building
     */
    static void wreck(Campaign c, SettlementId at, Building b) {
        Draft d = draft(c, at, b);
        Deque<Map.Entry<BlockPos, BlockState>> left = new ArrayDeque<>();
        d.blocks().forEach(l -> left.push(Map.entry(l.at().offset(b.box().x0(), b.box().y0(), b.box().z0()), l.state())));
        WRECKS.add(new Wreck(b.box().y0() + d.plan().sink(), left));
    }

    /** The world closes, and nobody will remember what was still to come down: it comes down now, wherever it is. */
    static void finish(ServerLevel level) {
        for (Wreck w : WRECKS) {
            w.left.forEach(e -> level.getChunk(e.getKey()));
            while (fell(level, w)) {
                // Until nothing is left.
            }
        }
        WRECKS.clear();
    }

    /** @return whether there is more to do, now or when somebody comes back to the place */
    private static boolean fell(ServerLevel level, Wreck w) {
        for (int i = 0; i < HASTE / 4 && !w.left.isEmpty(); i++) {
            if (!level.isLoaded(w.left.peek().getKey())) {
                return true;
            }
            Map.Entry<BlockPos, BlockState> e = w.left.pop();
            BlockPos at = e.getKey();
            // Whatever a player put there instead is theirs.
            if (level.getBlockState(at).is(e.getValue().getBlock())) {
                if (i == 0) {
                    e.getValue().getSounds(level).breakSound().ifPresent(s -> level.playSound(null, at, s.value(), SoundSource.BLOCKS, 0.8F, 0.8F));
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, e.getValue()), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 24, 0.6, 0.4, 0.6, 0.05);
                }
                level.setBlock(at, at.getY() < w.floor ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        return !w.left.isEmpty();
    }
}
