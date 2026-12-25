package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.chronicle.Stash;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Notes what a player leaves in chests and barrels, so that their book can tell where everything is. */
public final class Belongings {
    /** Blocks from the player within which a chest they have opened must be. */
    private static final int REACH = 7;
    /** Blocks around the middle of an outlaw camp in which chests belong to the outlaws. */
    private static final int CAMP = 40;
    private static final int LOOK = 20;
    /** So near a stash nobody needs a compass to find it. */
    private static final double THERE = 3;

    private final Hero hero;
    private AbstractContainerMenu open;
    /** The chest that is open; null if it is something else. */
    private Container chest;
    private BlockPos at;
    private List<Stash.Thing> before = List.of();

    Belongings(Hero hero) {
        this.hero = hero;
    }

    void tick() {
        ServerPlayer p = hero.player();
        if (p.containerMenu != open) {
            close();
            open = p.containerMenu;
            begin(p);
        }
        if (p.tickCount % LOOK == 3) {
            look(p);
        }
    }

    private void begin(ServerPlayer p) {
        if (open == p.inventoryMenu || p.level() != hero.campaign().level()) {
            return;
        }
        for (Slot s : open.slots) {
            if (s.container != p.getInventory() && (s.container instanceof RandomizableContainerBlockEntity || s.container instanceof CompoundContainer)) {
                at = place(p, s.container);
                if (at != null) {
                    chest = s.container;
                    before = things(chest);
                }
                return;
            }
        }
    }

    /** Where a chest stands. Of the two halves of a large one it is the half that was noted before. */
    private BlockPos place(ServerPlayer p, Container c) {
        BlockPos first = null;
        for (BlockPos b : BlockPos.betweenClosed(p.blockPosition().offset(-REACH, -REACH, -REACH), p.blockPosition().offset(REACH, REACH, REACH))) {
            BlockEntity e = p.level().getBlockEntity(b);
            if (e == c || e instanceof Container half && c instanceof CompoundContainer both && both.contains(half)) {
                if (hero.saga().chronicle().stash(key(b)).isPresent()) {
                    return b.immutable();
                }
                first = first == null ? b.immutable() : first;
            }
        }
        return first;
    }

    private static String key(BlockPos b) {
        return b.getX() + "," + b.getY() + "," + b.getZ();
    }

    /** The lid falls: whatever the player left in there is noted. */
    void close() {
        if (chest != null) {
            Chronicle c = hero.saga().chronicle();
            List<Stash.Thing> after = things(chest);
            List<Stash.Thing> mine = isWild(at) ? after : Stash.settle(c.stash(key(at)).map(Stash::things).orElse(List.of()), before, after);
            SitePlan in = hero.campaign().planAt(at, 6);
            String near = in != null ? in.info().name() : hero.campaign().land().plans().stream().filter(s -> !s.info().ruined())
                    .min(Comparator.comparingDouble(s -> away(s, at))).map(s -> s.info().name()).orElse("");
            c.keep(new Stash(at.getX(), at.getY(), at.getZ(), near, in != null, mine));
        }
        chest = null;
        at = null;
        open = null;
    }

    private static double away(SitePlan s, BlockPos at) {
        return Math.hypot(s.info().site().x() - at.getX(), s.info().site().z() - at.getZ());
    }

    /** Far from everybody, a chest can only be the player's own. */
    private boolean isWild(BlockPos b) {
        Campaign c = hero.campaign();
        return c.land().plans().stream().noneMatch(s -> away(s, b) < s.reach() + 6) && !c.land().vault().holds(b.getX(), b.getY(), b.getZ()) && c.land().delveAt(b.getX(), b.getY(), b.getZ()) == null
                && c.sim().map().pointsOfInterest().stream().noneMatch(p -> p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT && Math.hypot(p.x() - b.getX(), p.z() - b.getZ()) < CAMP);
    }

    /** Chests that were broken are forgotten, and the compass lets go of one that was found. */
    private void look(ServerPlayer p) {
        Chronicle c = hero.saga().chronicle();
        ServerLevel level = hero.campaign().level();
        for (Stash s : List.copyOf(c.stashes())) {
            BlockPos b = new BlockPos(s.x(), s.y(), s.z());
            if (level.isLoaded(b) && !(level.getBlockEntity(b) instanceof RandomizableContainerBlockEntity)) {
                c.forget(s.key());
            }
        }
        c.sought().filter(s -> p.level() == level && new BlockPos(s.x(), s.y(), s.z()).closerToCenterThan(p.position(), THERE)).ifPresent(s -> c.seek(s.key()));
    }

    private static List<Stash.Thing> things(Container c) {
        List<Stash.Thing> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty()) {
                String name = !Make.isStoried(s) ? "" : s.getItemName().getContents() instanceof TranslatableContents t ? t.getKey() : s.getItemName().getString();
                out.add(new Stash.Thing(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), Make.of(s).ordinal(), name, s.getCount()));
            }
        }
        return Stash.sorted(out);
    }
}
