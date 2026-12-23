package dev.dynasty.mod.vault;

import dev.dynasty.mod.band.Camp;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.block.Lightable;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.stage.Grounds;
import dev.dynasty.rpg.story.Deed;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The three watch-stones that hold the vault shut a second time. Each stands in a ruin of its own in the hills around the
 * door, and those who fled the vault and got no further still keep watch there.
 */
public final class Stones {
    private static final int CHECK = 10;
    private static final double BUILD = 104;
    private static final double RISE = 13;
    private static final double GONE = 70;
    private static final double HEARD = 60;
    /** Stage of the story in which the stones matter. */
    private static final double STAGE = 6;
    private static final int RADIUS = 5;
    private static final List<List<String>> WATCH = List.of(List.of("drowned_sentinel", "drowned_sentinel"), List.of("drowned_sentinel", "drowned_acolyte"),
            List.of("drowned_sentinel", "drowned_acolyte", "drowned_sentinel"));

    private static Stones current;

    private final Campaign c;
    private final ServerLevel level;
    private final Stone[] stones = new Stone[WATCH.size()];

    private Stones(Campaign c) {
        this.c = c;
        this.level = c.level();
        for (int i = 0; i < stones.length; i++) {
            stones[i] = new Stone(i + 1);
        }
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Stones::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> current = null);
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> player.isCreative() || at(world, pos, RADIUS + 1.5) == null);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.getBlockState(hit.getBlockPos()).is(DynastyBlocks.LEY_SCONCE) || hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            if (player instanceof ServerPlayer p && at(world, hit.getBlockPos(), 1.5) instanceof Stone s) {
                s.touch(p);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    private static Stones of() {
        Campaign c = CampaignManager.campaign();
        if (c != null && (current == null || current.c != c)) {
            current = new Stones(c);
        }
        return c == null ? null : current;
    }

    private static Stone at(Level world, BlockPos pos, double reach) {
        Stones all = world.isClientSide() ? null : of();
        if (all != null && world == all.level) {
            for (Stone s : all.stones) {
                if (s.built() && Math.hypot(pos.getX() - s.place.getX(), pos.getZ() - s.place.getZ()) < reach && Math.abs(pos.getY() - s.bowl().getY()) < 9) {
                    return s;
                }
            }
        }
        return null;
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK != 0 || !server.tickRateManager().runsNormally()) {
            return;
        }
        Stones all = of();
        if (all != null) {
            for (Stone s : all.stones) {
                s.tick(server.getTickCount());
            }
        }
    }

    private final class Stone {
        private final int number;
        private final BlockPos place;
        private final List<HumanoidNpc> watch = new ArrayList<>();
        private BlockPos bowl;
        /** Whether its watch has risen since somebody last came. */
        private boolean risen;

        Stone(int number) {
            this.number = number;
            this.place = Grounds.stone(c, number);
        }

        private boolean is(String what) {
            return c.marks().contains("stone/" + number + "/" + what);
        }

        private void now(String what) {
            c.marks().add("stone/" + number + "/" + what);
        }

        boolean built() {
            return is("built");
        }

        private Vec3 middle() {
            return Vec3.atBottomCenterOf(place);
        }

        private boolean wanted() {
            for (Hero h : Heroes.all()) {
                if (h.isMade() && h.value("quest:bell") == STAGE && h.player().position().distanceTo(Vec3.atCenterOf(bowl())) < RISE) {
                    return true;
                }
            }
            return false;
        }

        void tick(int clock) {
            if (!Footing.near(level, middle(), BUILD) || !level.hasChunksAt(place.offset(-16, 0, -16), place.offset(16, 0, 16)) || !level.isPositionEntityTicking(place)) {
                leave();
                return;
            }
            if (!built()) {
                build(level, Footing.ground(level, place.getX(), place.getZ()), RandomSource.create(level.getSeed() * 31 + number));
                now("built");
            }
            watch.removeIf(n -> !n.isAlive() || n.isRemoved());
            if (is("awake")) {
                if (clock % (CHECK * 5) == 0) {
                    Magic.show(level, new SpellFx(SpellFx.Kind.WAKE, "", -1, Vec3.atCenterOf(bowl()).add(0, 0.5, 0), 1.6F));
                }
                // Whoever comes later finds it burning, and that will do.
                near(12).stream().filter(h -> h.value("quest:bell") == STAGE).forEach(h -> h.hear("wake:stone_" + number));
            } else if (!watch.isEmpty()) {
                if (!Footing.near(level, middle(), GONE)) {
                    leave();
                }
            } else if (risen) {
                now("quiet");
                risen = false;
                near(HEARD).forEach(h -> h.notice("hint", Line.of("dynasty.notice.stone.quiet"), Line.of("dynasty.notice.stone.quiet.text")));
            } else if (!is("quiet") && wanted()) {
                rise();
            }
        }

        /** They are gone if nobody is there to see them, and rise again for whoever comes back. */
        private void leave() {
            watch.forEach(HumanoidNpc::discard);
            watch.clear();
            risen = false;
        }

        private List<Hero> near(double reach) {
            List<Hero> out = new ArrayList<>();
            for (Hero h : Heroes.all()) {
                if (h.isMade() && h.player().isAlive() && h.player().position().distanceTo(Vec3.atCenterOf(bowl())) < reach) {
                    out.add(h);
                }
            }
            return out;
        }

        private BlockPos bowl() {
            if (bowl == null) {
                BlockPos p = Footing.ground(level, place.getX(), place.getZ());
                for (int up = 4; up >= -4; up--) {
                    if (level.getBlockState(p.above(up)).is(DynastyBlocks.LEY_SCONCE)) {
                        bowl = p.above(up);
                        return bowl;
                    }
                }
                return p;
            }
            return bowl;
        }

        private void rise() {
            risen = true;
            List<String> who = WATCH.get(number - 1);
            for (int i = 0; i < who.size(); i++) {
                for (int tries = 0; tries < 10; tries++) {
                    double a = i * Math.PI * 2 / who.size() + tries * 0.5;
                    BlockPos p = bowl().offset((int) Math.round(Math.cos(a) * 2.8), -1, (int) Math.round(Math.sin(a) * 2.8));
                    HumanoidNpc npc = Cast.stand(c, who.get(i), "", Vec3.atBottomCenterOf(p), (float) Math.toDegrees(a) - 90);
                    if (!level.noCollision(npc)) {
                        npc.discard();
                        continue;
                    }
                    npc.give(new Watcher(), null);
                    npc.setHomeTo(bowl(), 12);
                    level.addFreshEntity(npc);
                    Magic.show(level, new SpellFx(SpellFx.Kind.RISE, "", npc.getId(), npc.position(), (float) npc.role().size()));
                    watch.add(npc);
                    break;
                }
            }
            Magic.sound(level, middle(), DynastySounds.RISE, 1.4F);
            Magic.sound(level, middle(), DynastySounds.TOLL_FAR, 1.5F);
        }

        void touch(ServerPlayer p) {
            Hero h = Heroes.of(p);
            if (h == null || !h.isMade() || is("awake")) {
                return;
            }
            if (h.value("quest:bell") != STAGE || !is("quiet")) {
                boolean held = h.value("quest:bell") == STAGE;
                h.notice("hint", Line.of("dynasty.notice.stone.cold"), Line.of(held ? "dynasty.notice.stone.held" : "dynasty.notice.stone.cold.text"));
                Magic.sound(level, Vec3.atCenterOf(bowl()), DynastySounds.WALL, 0.6F);
                return;
            }
            now("awake");
            light();
            Vec3 at = Vec3.atCenterOf(bowl());
            Magic.show(level, new SpellFx(SpellFx.Kind.WAKE, "", -1, at.add(0, 0.6, 0), 3));
            Magic.show(level, new SpellFx(SpellFx.Kind.TOLL, "", -1, at.add(0, 3, 0), 2));
            Magic.sound(level, at, DynastySounds.WAKE, 1.6F);
            Magic.sound(level, at, DynastySounds.TOLL, 2);
            for (Hero n : near(HEARD)) {
                if (n.value("quest:bell") == STAGE) {
                    n.hear("wake:stone_" + number);
                    n.perform(Deed.parse("renown 2"));
                }
            }
        }

        private void light() {
            for (BlockPos p : BlockPos.betweenClosed(bowl().offset(-RADIUS, -4, -RADIUS), bowl().offset(RADIUS, 4, RADIUS))) {
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof Lightable) {
                    level.setBlock(p.immutable(), s.setValue(Lightable.LIT, true), Block.UPDATE_ALL);
                }
            }
        }

        private final class Watcher implements Purpose {
            @Override
            public void fallen(HumanoidNpc who, LivingEntity by) {
                Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1);
                Hero h = Heroes.victor(who, by);
                if (h != null) {
                    h.hear("slay:drowned");
                }
            }

            @Override
            public void tick(HumanoidNpc who) {
                if (who.tickCount % 90 == 60 && who.getRandom().nextInt(3) == 0) {
                    Magic.sound(level, who.position(), DynastySounds.DROWNED, 0.6F);
                }
            }
        }
    }

    // ---- the ruin

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    /**
     * Raises the ruin of a watch-stone, its fires cold.
     *
     * @param level level
     * @param on where its middle goes
     * @param dice what time has done to it
     */
    public static void build(ServerLevel level, BlockPos on, RandomSource dice) {
        Camp.clear(level, on);
        BlockPos ground = Footing.ground(level, on.getX(), on.getZ());
        BlockPos floor = ground.below();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                double d = Math.hypot(dx, dz);
                // The rim has crumbled.
                if (d > RADIUS + 0.2 || d > RADIUS - 0.8 && dice.nextInt(4) == 0) {
                    continue;
                }
                BlockPos p = floor.offset(dx, 0, dz);
                set(level, p, d < 1.6 && d > 0.5 ? DynastyBlocks.RUNE_TILE.defaultBlockState() : paving(dice, d));
                for (int up = 1; up < 7; up++) {
                    if (!level.getBlockState(p.above(up)).isAir()) {
                        set(level, p.above(up), Blocks.AIR.defaultBlockState());
                    }
                }
                for (BlockPos q = p.below(); !level.getBlockState(q).isSolid() && p.getY() - q.getY() < 7; q = q.below()) {
                    set(level, q, DynastyBlocks.MOSSY_IMPERIAL_BRICKS.defaultBlockState());
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + 0.3;
            BlockPos foot = ground.offset((int) Math.round(Math.cos(a) * 4), 0, (int) Math.round(Math.sin(a) * 4));
            int high = 1 + dice.nextInt(5);
            set(level, foot.below(), DynastyBlocks.IMPERIAL_BRICKS.defaultBlockState());
            for (int up = 0; up < high; up++) {
                set(level, foot.above(up), up == 0 ? DynastyBlocks.IMPERIAL_RELIEF.defaultBlockState() : DynastyBlocks.IMPERIAL_COLUMN.defaultBlockState());
            }
            if (high == 5) {
                set(level, foot.above(high), DynastyBlocks.IMPERIAL_RELIEF.defaultBlockState());
            } else if (high < 3) {
                // What broke off lies beside it.
                Direction out = Direction.getApproximateNearest(Math.cos(a), 0, Math.sin(a));
                BlockPos beside = foot.relative(out, 2);
                BlockPos lies = Footing.ground(level, beside.getX(), beside.getZ());
                set(level, lies, DynastyBlocks.IMPERIAL_COLUMN.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, out.getAxis()));
            }
        }
        set(level, ground, DynastyBlocks.IMPERIAL_RELIEF.defaultBlockState());
        set(level, ground.above(), DynastyBlocks.LEY_SCONCE.defaultBlockState());
    }

    private static BlockState paving(RandomSource dice, double d) {
        int n = dice.nextInt(6);
        return (d < 0.6 ? DynastyBlocks.IMPERIAL_RELIEF : n == 0 ? DynastyBlocks.MOSSY_IMPERIAL_BRICKS : n == 1 ? DynastyBlocks.CRACKED_IMPERIAL_BRICKS
                : DynastyBlocks.IMPERIAL_TILES).defaultBlockState();
    }
}
