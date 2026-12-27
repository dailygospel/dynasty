package dev.dynasty.mod.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.mod.worldgen.Daylight;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.Trails;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Ground that shows who passes over it. Whoever is there wears it down step by step; where nobody is there to see it, the ways of
 * {@link Trails} are used by those who live around them, or are not, and grow over. What is worn is kept with the chunk, so it
 * costs nothing where nobody is.
 */
public final class WornGround {
    /** Wear of a column that is trodden as much as can be, what one step adds, and what a day takes away. */
    private static final int MOST = 255;
    private static final int FOOT = 3;
    private static final int HOOF = 6;
    /** Players are few and see where they go, so their way shows after a handful of times, not after a market day. */
    private static final int OWN = 3;
    private static final int HEALS = 9;
    /** Share of all wear below which nothing is to be seen. */
    private static final double SHOWS = 0.3;
    /** How much of the way to full use a trail comes in a day, and how much it loses while nobody uses it. */
    private static final double TAKES = 0.09;
    private static final double FADES = 0.05;
    private static final int OFTEN = 4;
    private static final int COLUMNS = 24;
    private static final int CHUNKS = 2;
    /** Blocks around a settlement that belong to it. */
    private static final int GROUNDS = 6;
    /** Instead of what was there: somebody has worked here, and it is theirs. */
    private static final byte KEPT = -1;
    private static final float[] NONE = {};

    /** Ground that wears, what it becomes where it is trodden down, and what where it is only bruised. */
    private static final Block[][] WEARS = {
        {Blocks.GRASS_BLOCK, Blocks.DIRT_PATH, Blocks.COARSE_DIRT},
        {Blocks.MOSS_BLOCK, Blocks.DIRT_PATH, Blocks.COARSE_DIRT},
        {Blocks.PODZOL, Blocks.DIRT_PATH, Blocks.COARSE_DIRT},
        {Blocks.SAND, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE},
        {Blocks.RED_SAND, Blocks.SMOOTH_RED_SANDSTONE, Blocks.RED_SANDSTONE},
        {Blocks.MUD, Blocks.PACKED_MUD, Blocks.COARSE_DIRT},
        {Blocks.DIRT, Blocks.DIRT_PATH, Blocks.COARSE_DIRT},
        {Blocks.SNOW_BLOCK, Blocks.DIRT_PATH, Blocks.COARSE_DIRT},
    };

    /** What has happened to a chunk, z times 16 plus x. */
    static final class Worn {
        private static final Codec<Worn> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.BYTE_BUFFER.fieldOf("wear").forGetter(w -> ByteBuffer.wrap(w.wear)),
                Codec.BYTE_BUFFER.fieldOf("was").forGetter(w -> ByteBuffer.wrap(w.was)), Codec.LONG.fieldOf("day").forGetter(w -> w.day)).apply(i, Worn::new));

        private final byte[] wear = new byte[256];
        /** One more than the position in {@link #WEARS} of what a worn block was; 0 if it is still that. */
        private final byte[] was = new byte[256];
        private long day;

        Worn(long day) {
            this.day = day;
        }

        private Worn(ByteBuffer wear, ByteBuffer was, long day) {
            this(day);
            wear.duplicate().get(this.wear, 0, Math.min(256, wear.remaining()));
            was.duplicate().get(this.was, 0, Math.min(256, was.remaining()));
        }
    }

    static final AttachmentType<Worn> WORN = AttachmentRegistry.createPersistent(DynastyMod.id("worn"), Worn.CODEC);
    private static final AttachmentType<Map<String, Double>> USE = AttachmentRegistry.createPersistent(DynastyMod.id("trails"), Codec.unboundedMap(Codec.STRING, Codec.DOUBLE));

    /** Chunks of the world that are there right now. */
    private static final Set<Long> LOADED = new HashSet<>();

    private static WornGround current;

    private final Campaign c;
    private final ServerLevel level;
    private final CompletableFuture<Trails> finding;
    private Trails trails;
    private double[] use;
    private long day;
    /** Columns whose look may have changed, and chunks that nobody has looked over yet. */
    private final Set<Long> columns = new LinkedHashSet<>();
    private final ArrayDeque<Long> chunks = new ArrayDeque<>();
    private final Map<Long, BitSet> wild = new HashMap<>();
    /** How worn chunks are by those nobody sees; empty where no way crosses them. */
    private final Map<Long, float[]> ways = new HashMap<>();
    private final Map<UUID, Long> last = new HashMap<>();

    WornGround(Campaign c, ServerLevel level) {
        this.c = c;
        this.level = level;
        this.day = c.day();
        LandModel land = c.land();
        this.finding = CompletableFuture.supplyAsync(() -> Trails.find(land));
        // Without them the land is as it was, only nobody has a way of their own through it.
        finding.exceptionally(e -> {
            DynastyMod.LOG.error("Found no trails", e);
            return null;
        });
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(WornGround::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            current = null;
            LOADED.clear();
        });
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, fresh) -> {
            if (world.dimension() == Level.OVERWORLD) {
                long k = chunk.getPos().pack();
                LOADED.add(k);
                if (current != null && current.level == world) {
                    current.look(k, chunk);
                }
            }
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            if (world.dimension() == Level.OVERWORLD) {
                long k = chunk.getPos().pack();
                LOADED.remove(k);
                if (current != null) {
                    current.wild.remove(k);
                    current.ways.remove(k);
                }
            }
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> touch(world, pos));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            var with = player.getItemInHand(hand);
            if (with.getItem() instanceof BlockItem || with.is(ItemTags.SHOVELS) || with.is(ItemTags.HOES)) {
                touch(world, hit.getBlockPos());
                touch(world, hit.getBlockPos().relative(hit.getDirection()));
            }
            return InteractionResult.PASS;
        });
    }

    private static WornGround of(Level world) {
        Campaign now = CampaignManager.campaign();
        if (now == null || !LiveLand.isBound() || world != now.level()) {
            return null;
        }
        if (current == null || current.c != now) {
            current = new WornGround(now, now.level());
        }
        return current;
    }

    // ---- steps

    /**
     * Somebody walks on; call it every few ticks.
     *
     * @param who a person, or a horse with somebody on it
     * @param last what this said the last time
     * @return the column they are on now
     */
    public static long step(Entity who, long last) {
        long at = ((long) who.getBlockX()) << 32 | who.getBlockZ() & 0xffffffffL;
        if (at == last || !who.onGround() || who.isPassenger()) {
            return at == last ? last : at;
        }
        WornGround w = of(who.level());
        if (w != null) {
            boolean own = who instanceof Player || who.getControllingPassenger() instanceof Player;
            w.tread(who.getBlockX(), who.getBlockZ(), who.getBlockY(), (who instanceof Warhorse ? HOOF : FOOT) * (own ? OWN : 1));
        }
        return at;
    }

    void tread(int x, int z, int y, int much) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        int o = LiveLand.column(x, z);
        // Whoever walks on a bridge or under the ground does nothing to the grass.
        if (chunk == null || !wild(x >> 4, z >> 4).get(o) || Math.abs(chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1 - y) > 1) {
            return;
        }
        Worn worn = chunk.getAttached(WORN);
        if (worn == null) {
            worn = new Worn(day);
            chunk.setAttached(WORN, worn);
        }
        if (worn.was[o] == KEPT) {
            return;
        }
        int before = worn.wear[o] & 0xff;
        int now = Math.min(MOST, before + much);
        if (now != before) {
            worn.wear[o] = (byte) now;
            chunk.markUnsaved();
            if (now > SHOWS * MOST) {
                columns.add(BlockPos.asLong(x, 0, z));
            }
        }
    }

    /** What somebody has dug up or put down stays the way they left it. */
    private static void touch(Level world, BlockPos at) {
        WornGround w = world.isClientSide() ? null : of(world);
        if (w != null) {
            w.keep(at);
        }
    }

    void keep(BlockPos at) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
        int o = LiveLand.column(at.getX(), at.getZ());
        if (chunk == null || !wild(at.getX() >> 4, at.getZ() >> 4).get(o)) {
            return;
        }
        Worn worn = chunk.getAttached(WORN);
        if (worn == null) {
            worn = new Worn(day);
            chunk.setAttached(WORN, worn);
        }
        worn.was[o] = KEPT;
        chunk.markUnsaved();
    }

    /** Which columns of a chunk belong to nobody: no road, no field, no ground of a settlement. */
    BitSet wild(int cx, int cz) {
        return wild.computeIfAbsent(ChunkPos.pack(cx, cz), k -> {
            BitSet out = new BitSet(256);
            LandChunk land = LiveLand.chunk(cx, cz);
            boolean near = c.planAt(new BlockPos(cx * 16 + 8, 0, cz * 16 + 8), GROUNDS + 12) != null;
            for (int o = 0; o < 256; o++) {
                Ground g = land.cover(o);
                if ((g == Ground.WILD || g == Ground.VERGE) && land.water(o) == LandChunk.DRY && !(near && c.planAt(new BlockPos(cx * 16 + (o & 15), 0, cz * 16 + (o >> 4)), GROUNDS) != null)) {
                    out.set(o);
                }
            }
            return out;
        });
    }

    // ---- time

    private static void tick(MinecraftServer server) {
        Campaign now = CampaignManager.campaign();
        WornGround w = now == null || !server.tickRateManager().runsNormally() ? null : of(now.level());
        if (w != null) {
            w.tick();
        }
    }

    private void tick() {
        if (trails == null && finding.isDone() && !finding.isCompletedExceptionally()) {
            begin();
            lookAround();
        }
        if (level.getServer().getTickCount() % OFTEN == 0) {
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator() && !p.getAbilities().flying) {
                    last.merge(p.getUUID(), step(p, last.getOrDefault(p.getUUID(), Long.MIN_VALUE)), (a, b) -> b);
                }
            }
        }
        if (trails != null && c.day() > day) {
            pass(c.day() - day);
            lookAround();
        }
        for (int i = 0; i < CHUNKS && !chunks.isEmpty(); i++) {
            long k = chunks.poll();
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k));
            if (chunk != null) {
                paint(chunk);
            }
        }
        settle();
    }

    /** Lets a few columns look the way they have been trodden. */
    void settle() {
        Iterator<Long> it = columns.iterator();
        for (int i = 0; i < COLUMNS && it.hasNext(); i++) {
            BlockPos at = BlockPos.of(it.next());
            it.remove();
            LevelChunk chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
            Worn worn = chunk == null ? null : chunk.getAttached(WORN);
            if (worn != null) {
                int o = LiveLand.column(at.getX(), at.getZ());
                show(chunk, worn, o, wear(chunk, worn, o));
            }
        }
    }

    /** Remembers how much each way was used. Where a campaign begins there have always been trails; a world from before there were any gets them by and by. */
    void begin() {
        trails = finding.join();
        Map<String, Double> before = level.getAttached(USE);
        List<Trails.Trail> all = trails.all();
        use = new double[all.size()];
        for (int i = 0; i < use.length; i++) {
            use[i] = before != null ? before.getOrDefault(all.get(i).id(), 0.0) : c.day() <= 1 ? busy(all.get(i)) : 0;
        }
        day = before != null ? before.getOrDefault("day", (double) c.day()).longValue() : c.day();
        write();
    }

    private void write() {
        Map<String, Double> out = new HashMap<>();
        for (int i = 0; i < use.length; i++) {
            if (use[i] > 0) {
                out.put(trails.all().get(i).id(), use[i]);
            }
        }
        out.put("day", (double) day);
        level.setAttached(USE, Map.copyOf(out));
    }

    /** Days go by. */
    void pass(long days) {
        for (int i = 0; i < use.length; i++) {
            use[i] = after(use[i], busy(trails.all().get(i)), days);
        }
        day += days;
        ways.clear();
        write();
    }

    private void lookAround() {
        LOADED.forEach(k -> look(k, level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k))));
    }

    /**
     * @param use how much a way is used up to now, from 0 to 1
     * @param busy how much it would be if everything stayed as it is
     * @param days how many days go by
     * @return how much it is used then
     */
    public static double after(double use, double busy, long days) {
        return use < busy ? Math.min(busy, use + TAKES * days) : Math.max(busy, use - FADES * days);
    }

    /** How much a way is used in the end if nothing changes. */
    private double busy(Trails.Trail t) {
        StateView state = c.sim().state();
        return switch (t.kind()) {
            case SHORTCUT -> {
                Settlement a = state.settlements().get(new SettlementId(t.from()));
                Settlement b = state.settlements().get(new SettlementId(t.to()));
                if (a.ruined() || b.ruined()) {
                    yield 0;
                }
                Kingdom ours = state.kingdoms().get(state.kingdomOf(a));
                Kingdom theirs = state.kingdoms().get(state.kingdomOf(b));
                // Nobody drives a cow across a field where two crowns are at war.
                boolean war = ours != null && theirs != null && state.warsOf(ours.id()).stream().anyMatch(w -> !ours.id().equals(theirs.id()) && w.involves(theirs.id()));
                yield war ? 0 : Math.min(1, 0.62 + 0.13 * (a.type().weight() + b.type().weight()));
            }
            case HIDEOUT -> state.outlaws().containsKey(t.from()) && state.outlaws().get(t.from()).strength() > 0 ? 0.66 : 0;
            // As soon as it is safe down there everybody wants to have been first.
            case DOOR -> DelveDirector.isCleared(c, t.from()) ? 0.8 : 0;
        };
    }

    // ---- what is to be seen of it

    private void look(long k, LevelChunk chunk) {
        if (chunk != null && (trails != null && trails.cross(ChunkPos.getX(k), ChunkPos.getZ(k)) || chunk.hasAttached(WORN))) {
            chunks.add(k);
        }
    }

    void paint(LevelChunk chunk) {
        int cx = chunk.getPos().x();
        int cz = chunk.getPos().z();
        Worn worn = chunk.getAttached(WORN);
        if (worn == null) {
            if (way(cx, cz).length == 0) {
                return;
            }
            worn = new Worn(day);
            chunk.setAttached(WORN, worn);
        }
        int healed = (int) Math.clamp((day - worn.day) * HEALS, 0, MOST);
        worn.day = Math.max(day, worn.day);
        BitSet open = wild(cx, cz);
        boolean changed = false;
        for (int o = 0; o < 256; o++) {
            worn.wear[o] = (byte) Math.max(0, (worn.wear[o] & 0xff) - healed);
            if (open.get(o)) {
                changed |= show(chunk, worn, o, wear(chunk, worn, o));
            }
        }
        if (changed) {
            Daylight.follow(level, chunk.getPos());
        }
        if (way(cx, cz).length == 0 && blank(worn.wear) && blank(worn.was)) {
            chunk.removeAttached(WORN);
        }
        chunk.markUnsaved();
    }

    private static boolean blank(byte[] all) {
        for (byte b : all) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    private float[] way(int cx, int cz) {
        return trails == null ? NONE : ways.computeIfAbsent(ChunkPos.pack(cx, cz), k -> {
            float[] out = trails.wear(cx, cz, use);
            return out == null ? NONE : out;
        });
    }

    /** By those who were seen there or those who were not, whoever does more. */
    private double wear(LevelChunk chunk, Worn worn, int o) {
        float[] way = way(chunk.getPos().x(), chunk.getPos().z());
        return Math.max((worn.wear[o] & 0xff) / (double) MOST, way.length == 0 ? 0 : way[o]);
    }

    /**
     * What a column looks like when it is worn.
     *
     * @param wear how much, from 0 to 1
     * @param chance from 0 to 1, the same for the same column at all times
     * @return 0 for untouched, 1 for trodden down, 2 for bruised
     */
    public static int face(double wear, double chance) {
        if (wear < SHOWS) {
            return 0;
        }
        // Even an old trail has stones and clods in it.
        return chance < Math.min(0.88, (wear - 0.42) * 2.2) ? 1 : chance < (wear - SHOWS) * 2.2 ? 2 : 0;
    }

    /** @return whether anything has changed */
    private boolean show(LevelChunk chunk, Worn worn, int o, double wear) {
        byte was = worn.was[o];
        if (was == KEPT || was == 0 && wear < SHOWS) {
            return false;
        }
        int x = chunk.getPos().getMinBlockX() + (o & 15);
        int z = chunk.getPos().getMinBlockZ() + (o >> 4);
        BlockPos at = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15), z);
        BlockState now = chunk.getBlockState(at);
        BlockState above = chunk.getBlockState(at.above());
        int kind = was > 0 ? was - 1 : kind(now);
        if (kind < 0 || !isPlant(above)) {
            return false;
        }
        if (was > 0 && !now.is(WEARS[kind][1]) && !now.is(WEARS[kind][2])) {
            // Somebody else has been at it.
            worn.was[o] = KEPT;
            return false;
        }
        int face = face(wear, chance(x, z));
        Block to = WEARS[kind][face];
        if (!above.isAir() && wear >= SHOWS) {
            BlockPos over = at.above();
            if (isPlant(chunk.getBlockState(over.above()))) {
                level.setBlock(over.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            level.setBlock(over, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (now.is(to)) {
            return false;
        }
        level.setBlock(at, to.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        worn.was[o] = face == 0 ? 0 : (byte) (kind + 1);
        if (face == 0 && to == Blocks.GRASS_BLOCK && chance(z, x) < 0.3) {
            level.setBlock(at.above(), Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        chunk.markUnsaved();
        return true;
    }

    private static int kind(BlockState s) {
        for (int i = 0; i < WEARS.length; i++) {
            if (s.is(WEARS[i][0])) {
                return i;
            }
        }
        return -1;
    }

    /** Whether something can be trodden down, or is not there at all. */
    private static boolean isPlant(BlockState s) {
        return s.isAir() || s.getFluidState().isEmpty() && (s.canBeReplaced() || s.is(BlockTags.FLOWERS) || s.is(Blocks.SHORT_DRY_GRASS) || s.is(Blocks.TALL_DRY_GRASS));
    }

    private static double chance(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 29) & 0xffff) / 65536.0;
    }

    /** @return the ground of the campaign being played; null if there is none */
    static WornGround now() {
        return current;
    }

    /** @return the ways of this land; null as long as they are still being looked for */
    Trails trails() {
        return trails;
    }

    /** @return how much each of them is used, from 0 to 1; what is changed here counts */
    double[] use() {
        return use;
    }
}
