package dev.dynasty.mod.crime;

import com.google.common.collect.Iterables;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.rpg.crime.Loot;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/**
 * The barrels and chests that came with the world: whose they are, what is in them, and what somebody takes out of them.
 * Containers that players put down are nobody's business.
 */
public final class Stores {
    /** Days until somebody has filled an empty barrel again. */
    public static final int RESTOCK = 7;
    /** Where a camp keeps its barrels, measured from its fire; see {@link dev.dynasty.mod.band.Camp}. */
    private static final int CAMP = 5;
    private static final String GONE = "gone/";

    /** Who will mind. */
    public enum Owner {
        /** People who live there. */
        TOWN,
        /** Outlaws. */
        BAND,
        /** Nobody, or the player. */
        NOBODY
    }

    /**
     * A container that belongs to a place.
     *
     * @param owner who will mind
     * @param plan the settlement it stands in; null in a camp
     * @param hideout the camp; -1 in a settlement
     * @param stash what is kept in it, see {@link Loot}
     */
    public record Store(Owner owner, SitePlan plan, int hideout, String stash) {
    }

    /** What the owners put in, and when. What a player adds is not part of it, and may be taken out again. */
    private record Stock(long day, Map<String, Integer> goods) {
        private static final Codec<Stock> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Stock::day),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("goods").forGetter(Stock::goods)).apply(i, Stock::new));
    }

    private static final AttachmentType<Stock> STOCK = AttachmentRegistry.createPersistent(DynastyMod.id("stock"), Stock.CODEC);

    /** Somebody with a lid open. */
    private static final class Rummage {
        private final Store store;
        private final BlockPos at;
        private final Map<String, Integer> before;
        private Map<String, Integer> told = Map.of();
        private boolean opened;

        Rummage(Store store, BlockPos at, Map<String, Integer> before) {
            this.store = store;
            this.at = at;
            this.before = before;
        }
    }

    private static final Map<UUID, Rummage> OPEN = new HashMap<>();
    /** Where the containers of a building stand; the same for as long as the world does. */
    private static final Map<SitePlan.Piece, Set<BlockPos>> PLACES = new IdentityHashMap<>();

    private Stores() {
    }

    /** Hooks into the server. */
    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p && !p.isSpectator() && open(p, hit.getBlockPos()) && p.isSecondaryUseActive()
                    && !(p.getMainHandItem().getItem() instanceof BlockItem)) {
                // Minecraft opens nothing for whoever crouches with something in hand, and thieves do little else.
                p.openMenu(world.getBlockState(hit.getBlockPos()).getMenuProvider(world, hit.getBlockPos()));
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        // Whoever would rather break it open finds the same in it, and is no less of a thief.
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> {
            if (player instanceof ServerPlayer p && of(world, pos) instanceof Store s) {
                fill(p.level(), pos, s);
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
            if (player instanceof ServerPlayer p && entity instanceof RandomizableContainerBlockEntity box && box.getAttached(STOCK) instanceof Stock stock
                    && of(world, pos, false) instanceof Store s) {
                CampaignManager.campaign().marks().add(mark(pos));
                if (!stock.goods.isEmpty()) {
                    Law.taken(p, s, stock.goods, stock.goods);
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Map.Entry<UUID, Rummage> e : List.copyOf(OPEN.entrySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null || !watch(p, e.getValue())) {
                    OPEN.remove(e.getKey());
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            OPEN.clear();
            PLACES.clear();
        });
    }

    private static String mark(BlockPos p) {
        return GONE + p.getX() + "/" + p.getY() + "/" + p.getZ();
    }

    // ---- whose it is

    /**
     * @param world a level
     * @param pos a block
     * @return whose container that is; null if it is none, or one that did not come with the world
     */
    public static Store of(Level world, BlockPos pos) {
        return of(world, pos, true);
    }

    private static Store of(Level world, BlockPos pos, boolean there) {
        Campaign c = CampaignManager.campaign();
        if (c == null || world != c.level() || there && !(world.getBlockState(pos).is(Blocks.BARREL) || world.getBlockState(pos).is(Blocks.CHEST))
                || c.marks().contains(mark(pos))) {
            return null;
        }
        Loot loot = Campaign.rules().loot();
        for (SitePlan plan : c.land().plans()) {
            if (Math.abs(pos.getX() - plan.info().site().x()) > plan.reach() || Math.abs(pos.getZ() - plan.info().site().z()) > plan.reach()) {
                continue;
            }
            for (SitePlan.Piece p : Iterables.concat(plan.below(), plan.pieces())) {
                if (pos.getX() >= p.x() && pos.getX() <= p.maxX() && pos.getZ() >= p.z() && pos.getZ() <= p.maxZ() && pos.getY() >= p.y() - p.blueprint().sink() && pos.getY() < p.y() - p.blueprint().sink() + p.blueprint().height()
                        && PLACES.computeIfAbsent(p, q -> SettlementBuilder.find(c.level(), q, Blocks.BARREL, Blocks.CHEST)).contains(pos)) {
                    return plan.info().ruined() ? new Store(Owner.NOBODY, plan, -1, Loot.RUIN)
                            : new Store(Owner.TOWN, plan, -1, stash(loot, p, world.getBlockState(pos).is(Blocks.CHEST)));
                }
            }
        }
        List<PointOfInterest> places = c.sim().map().pointsOfInterest();
        for (int i = 0; i < places.size(); i++) {
            int dx = Math.abs(pos.getX() - places.get(i).x());
            int dz = Math.abs(pos.getZ() - places.get(i).z());
            if (Math.max(dx, dz) == CAMP && Math.min(dx, dz) <= 1 && c.marks().contains("camp/" + i)) {
                return new Store(Owner.BAND, null, i, Loot.CAMP);
            }
        }
        return null;
    }

    /** Barrels under a castle hold what its kitchen needs. The chests down there are another matter. */
    static String stash(Loot loot, SitePlan.Piece p, boolean chest) {
        String use = p.blueprint().function();
        return loot.kind(chest && use.equals("undercroft") ? "treasury" : use);
    }

    // ---- what is in it

    /** Puts something in, if nobody has yet, or if it was emptied long enough ago. */
    static void fill(ServerLevel level, BlockPos pos, Store s) {
        if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity box)) {
            return;
        }
        long today = CampaignManager.campaign().day();
        Stock old = box.getAttached(STOCK);
        // Ruins stay empty. Elsewhere life goes on, but never on top of what a player keeps there.
        if (old != null && (s.stash.equals(Loot.RUIN) || today - old.day < RESTOCK || !box.isEmpty())) {
            return;
        }
        SplittableRandom dice = new SplittableRandom(level.getSeed() ^ pos.asLong() * 0x9E3779B97F4A7C15L ^ (old == null ? 0 : today * 7919));
        Map<String, Integer> goods = Campaign.rules().loot().stashes().get(s.stash).roll(dice);
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < box.getContainerSize(); i++) {
            if (box.getItem(i).isEmpty()) {
                free.add(i);
            }
        }
        Map<String, Integer> put = new TreeMap<>();
        goods.forEach((item, n) -> {
            for (int left = n; left > 0 && !free.isEmpty();) {
                ItemStack stack = Hero.stack(item);
                stack.setCount(Math.min(left, stack.getMaxStackSize()));
                left -= stack.getCount();
                put.merge(item, stack.getCount(), Integer::sum);
                box.setItem(free.remove(dice.nextInt(free.size())), stack);
            }
        });
        box.setAttached(STOCK, new Stock(today, put));
        box.setChanged();
    }

    private static Map<String, Integer> count(RandomizableContainerBlockEntity box) {
        Map<String, Integer> out = new HashMap<>();
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack s = box.getItem(i);
            if (!s.isEmpty()) {
                out.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
            }
        }
        return out;
    }

    // ---- hands in it

    private static boolean open(ServerPlayer p, BlockPos pos) {
        Store s = of(p.level(), pos);
        if (s != null && Heroes.of(p) instanceof Hero h && h.isMade()) {
            fill(p.level(), pos, s);
            if (p.level().getBlockEntity(pos) instanceof RandomizableContainerBlockEntity box && box.getAttached(STOCK) instanceof Stock stock) {
                OPEN.put(p.getUUID(), new Rummage(s, pos.immutable(), stock.goods));
                return true;
            }
        }
        return false;
    }

    /** What was there when the lid was lifted and is not there now has been taken. Putting it back in time undoes it. */
    private static boolean watch(ServerPlayer p, Rummage r) {
        boolean open = p.containerMenu != p.inventoryMenu;
        if (!open && !r.opened) {
            return false;
        }
        r.opened = true;
        if (p.level().getBlockEntity(r.at) instanceof RandomizableContainerBlockEntity box && box.getAttached(STOCK) instanceof Stock stock) {
            Map<String, Integer> now = count(box);
            Map<String, Integer> left = new TreeMap<>();
            Map<String, Integer> taken = new TreeMap<>();
            r.before.forEach((item, n) -> {
                int still = Math.min(n, now.getOrDefault(item, 0));
                if (still > 0) {
                    left.put(item, still);
                }
                if (still < n) {
                    taken.put(item, n - still);
                }
            });
            if (!left.equals(stock.goods)) {
                box.setAttached(STOCK, new Stock(stock.day, left));
                box.setChanged();
            }
            Map<String, Integer> more = new TreeMap<>();
            taken.forEach((item, n) -> {
                if (n > r.told.getOrDefault(item, 0)) {
                    more.put(item, n - r.told.getOrDefault(item, 0));
                }
            });
            if (!more.isEmpty() && Law.taken(p, r.store, taken, more)) {
                // Caught: hands off, and what was charged is not charged again.
                p.closeContainer();
                return false;
            }
            r.told = taken;
        }
        return open;
    }
}
