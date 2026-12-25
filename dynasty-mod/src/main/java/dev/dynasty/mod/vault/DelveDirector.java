package dev.dynasty.mod.vault;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.block.Strongbox;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Retinue.Comrade;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.work.Depth;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the places under the land: lights that wake, whoever rises, lamps that ask for the right order, halls that have to be
 * held and the great ones at the end. What is done stays done and is kept with the campaign.
 */
public final class DelveDirector {
    private static final String DONE = "delve/";
    private static final double NEAR = 120;
    private static final double RISE = 13;
    private static final double LIT = 14;
    /** How close the crown must come before its door knows it; whoever stands on the step before it is close enough. */
    private static final double CALLED = 8;
    /** Ticks between two strikes of a row of runes, and how long it glows first. */
    private static final int BEAT = 90;
    private static final int GLOW = 22;
    /** Ticks between two times the lamps show their order, and between two lamps. */
    private static final int SHOWN = 170;
    private static final int PULSE = 16;
    /** How much more a great one can take for everybody who comes along to fight it, and how many of them it minds. */
    private static final double TOUGHER = 0.14;
    private static final int MINDED = 6;
    /** Ticks somebody must have spent on a piece of land before it counts as theirs. */
    private static final long LIVED_IN = 20 * 60 * 20;
    /** Things that may lie in a strongbox, light ones and heavy ones. */
    private static final List<String> GEAR = List.of("falchion", "arming_sword", "spear", "bearded_axe", "greatsword", "hunting_bow", "imperial_sword", "round_shield", "heater_shield",
            "leather_armour", "leather_helmet", "mail_armour", "mail_helmet");

    private static DelveDirector current;

    private final Campaign c;
    private final ServerLevel level;
    private final Map<Integer, Site> sites = new HashMap<>();
    private int clock;

    private DelveDirector(Campaign c) {
        this.c = c;
        this.level = c.level();
    }

    // ---- hooks

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(DelveDirector::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> current = null);
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> player.isCreative() || !protects(world, pos));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            BlockPos at = hit.getBlockPos();
            BlockState s = world.getBlockState(at);
            boolean lamp = s.is(DynastyBlocks.LEY_SCONCE);
            if ((lamp || s.getBlock() instanceof Strongbox) && hand == InteractionHand.MAIN_HAND && site(world, at) instanceof Site v && player instanceof ServerPlayer p) {
                boolean used = lamp ? v.touch(p, at) : v.open(p, at, s);
                return used ? InteractionResult.SUCCESS : InteractionResult.PASS;
            }
            return !player.isCreative() && player.getItemInHand(hand).getItem() instanceof BlockItem && protects(world, at.relative(hit.getDirection())) ? InteractionResult.FAIL
                    : InteractionResult.PASS;
        });
    }

    private static DelveDirector of() {
        Campaign c = CampaignManager.campaign();
        if (c != null && (current == null || current.c != c)) {
            current = new DelveDirector(c);
        }
        return c == null ? null : current;
    }

    private static Delve delve(Level world, BlockPos pos) {
        DelveDirector d = world.isClientSide() ? null : of();
        return d == null || world != d.level ? null : d.c.land().delveAt(pos.getX(), pos.getY(), pos.getZ());
    }

    private static Site site(Level world, BlockPos pos) {
        Delve d = delve(world, pos);
        return d == null ? null : current.sites.computeIfAbsent(d.place(), k -> current.new Site(d));
    }

    /**
     * @param world a level
     * @param pos a block
     * @return whether it lies in one of the places under the land
     */
    static boolean holds(Level world, BlockPos pos) {
        return delve(world, pos) != null;
    }

    private static boolean protects(Level world, BlockPos pos) {
        DelveDirector all = world.isClientSide() ? null : of();
        if (all == null || world != all.level) {
            return false;
        }
        for (Delve d : all.c.land().delves()) {
            if (Math.abs(d.x() - pos.getX()) < 400 && Math.abs(d.z() - pos.getZ()) < 400 && !all.is(d, "never")
                    && (Math.hypot(d.x() - pos.getX(), d.z() - pos.getZ()) < 13 && pos.getY() > d.y() - 4 || d.at(pos.getX(), pos.getY(), pos.getZ()) != null)) {
                return true;
            }
        }
        return false;
    }

    private static void tick(MinecraftServer server) {
        DelveDirector d = server.tickRateManager().runsNormally() ? of() : null;
        if (d != null) {
            d.tick();
        }
    }

    private boolean is(Delve d, String what) {
        return c.marks().contains(DONE + d.place() + "/" + what);
    }

    /**
     * @param c campaign
     * @param place position among the map's places of interest
     * @return whether whoever it belonged to has been beaten
     */
    public static boolean isCleared(Campaign c, int place) {
        return c.marks().contains(DONE + place + "/lord");
    }

    /**
     * @param c campaign
     * @param place its number among the places of interest
     * @return whether somebody made a home there before anybody knew what lies below, so that it stays theirs
     */
    public static boolean isForsaken(Campaign c, int place) {
        return c.marks().contains(DONE + place + "/never");
    }

    /** Lets a place be as if nobody had ever been there. */
    static void forget(Campaign c, int place) {
        c.marks().removeIf(m -> m.startsWith(DONE + place + "/"));
    }

    private static Depth depth(Campaign c, Delve d) {
        return Campaign.rules().depths().get(Crown.isHeart(c, d) ? "heart" : d.kind());
    }

    /**
     * @param c campaign
     * @param d a place under the land
     * @return what whoever it belongs to is called
     */
    public static String lord(Campaign c, Delve d) {
        List<String> names = depth(c, d).lord().names();
        int n = (int) c.land().delves().stream().filter(o -> o.kind().equals(d.kind()) && o.place() < d.place()).count();
        return names.get(n % names.size());
    }

    /**
     * @param c campaign
     * @return the next one worth looking into: the mildest that is not cleared yet, and of those the one closest to home
     */
    public static Optional<Delve> next(Campaign c) {
        SettlementSite home = c.sim().map().site(c.homeland().home());
        return c.land().delves().stream().filter(d -> !isCleared(c, d.place()) && !isForsaken(c, d.place()) && !Crown.isHeart(c, d))
                .min(Comparator.comparingInt(Delve::tier).thenComparingDouble(d -> Math.hypot(d.x() - home.x(), d.z() - home.z())));
    }

    private void tick() {
        clock++;
        if (clock % 20 == 0) {
            for (Delve d : c.land().delves()) {
                if (!sites.containsKey(d.place()) && !is(d, "never") && near(d)) {
                    sites.put(d.place(), new Site(d));
                }
            }
            sites.values().removeIf(s -> {
                if (near(s.d)) {
                    return false;
                }
                s.leave();
                return true;
            });
        }
        sites.values().forEach(Site::tick);
    }

    private boolean near(Delve d) {
        for (ServerPlayer p : level.players()) {
            if (Math.hypot(p.getX() - d.x(), p.getZ() - d.z()) < NEAR || d.at(p.getBlockX(), p.getBlockY(), p.getBlockZ()) != null) {
                return true;
            }
        }
        return false;
    }

    private static Vec3 middle(BlockPos p) {
        return Vec3.atCenterOf(p);
    }

    private static BlockPos pos(Spot s) {
        return new BlockPos(s.x(), s.y(), s.z());
    }

    private record Lamp(BlockPos at, int room) {
    }

    private record Foe(String id, int room, String role, String name, Spot at) {
    }

    /** One place while somebody is about. */
    private final class Site {
        private final Delve d;
        private final Depth depth;
        private final Perils perils;
        private final List<Lamp> lamps = new ArrayList<>();
        private final List<Foe> foes = new ArrayList<>();
        private final Map<String, HumanoidNpc> here = new HashMap<>();
        private final Map<Integer, List<BlockPos>> riddle = new TreeMap<>();
        private final List<Integer> order = new ArrayList<>();
        private final Deque<Delve.Room> unseen = new ArrayDeque<>();
        /** Rooms that have been looked over and stand. */
        private final Set<Integer> whole = new HashSet<>();
        private final List<List<BlockPos>> runes = new ArrayList<>();
        private boolean raised;
        private int touched;
        private int showing = -40;
        private int lit;
        private Great great;
        /** Whether this is where all wells meet. */
        private final boolean heart;
        private boolean refused;

        Site(Delve d) {
            this.d = d;
            this.heart = Crown.isHeart(c, d);
            this.depth = depth(c, d);
            this.perils = new Perils(level, depth.hue(), switch (d.kind()) {
                case "vault", "crypt" -> DamageType.FIRE;
                case "mine", "lair" -> DamageType.BLUNT;
                default -> DamageType.ARCANE;
            });
            for (Delve.Room r : d.rooms()) {
                r.spots("sconce").forEach(s -> lamps.add(new Lamp(pos(s), r.number())));
                List<Spot> stand = r.spots("foe");
                for (int i = 0; i < stand.size(); i++) {
                    boolean back = i % 3 == 2 || stand.size() == 2 && i == 1 && r.number() % 2 == 0;
                    foes.add(new Foe("foe/" + r.number() + "/" + i, r.number(), back ? depth.back() : depth.front(), "", stand.get(i)));
                }
                r.spots("chief").forEach(s -> foes.add(new Foe("chief", r.number(), depth.chief().role(), depth.chief().name(), s)));
                for (int i = 0; i < 4; i++) {
                    List<BlockPos> bowl = r.spots("lamp/" + i).stream().map(DelveDirector::pos).toList();
                    if (!bowl.isEmpty()) {
                        riddle.put(i, bowl);
                        order.add(i);
                    }
                    List<BlockPos> row = r.spots("trap/" + i).stream().map(DelveDirector::pos).toList();
                    if (!row.isEmpty()) {
                        runes.add(row);
                    }
                }
            }
            java.util.Collections.shuffle(order, new java.util.Random(level.getSeed() * 31 + d.place()));
            unseen.addAll(d.rooms());
        }

        // ---- state

        private boolean done(String what) {
            return is(d, what);
        }

        private void did(String what) {
            c.marks().add(DONE + d.place() + "/" + what);
        }

        private Delve.Room room(String sort) {
            return d.rooms().stream().filter(r -> r.sort().equals(sort)).findFirst().orElseThrow();
        }

        private List<BlockPos> cells(String sort, String kind) {
            return room(sort).spots(kind).stream().map(DelveDirector::pos).toList();
        }

        private void show(SpellFx.Kind kind, Vec3 at, double size) {
            Magic.show(level, new SpellFx(kind, depth.hue(), -1, at, (float) size));
        }

        private boolean isLit(BlockPos p) {
            BlockState s = level.getBlockState(p);
            return !s.hasProperty(BlockStateProperties.LIT) || s.getValue(BlockStateProperties.LIT);
        }

        private void light(BlockPos p, boolean on) {
            BlockState s = level.getBlockState(p);
            if (s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT) != on) {
                level.setBlock(p, s.setValue(BlockStateProperties.LIT, on), Block.UPDATE_ALL);
            }
        }

        private void bars(List<BlockPos> cells, boolean shut, boolean loud) {
            for (BlockPos p : cells) {
                level.setBlock(p, (shut ? Blocks.IRON_BARS : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (BlockPos p : cells) {
                level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), Block.UPDATE_CLIENTS);
            }
            if (loud && !cells.isEmpty()) {
                Magic.sound(level, middle(cells.get(cells.size() / 2)), shut ? DynastySounds.GATE_SHUT : DynastySounds.GATE_OPEN, 1.4F);
            }
        }

        private List<ServerPlayer> guests() {
            return level.players().stream().filter(p -> !p.isSpectator() && d.at(p.getBlockX(), p.getBlockY(), p.getBlockZ()) != null).toList();
        }

        void leave() {
            here.values().forEach(HumanoidNpc::discard);
            here.clear();
            perils.clear();
            great = null;
        }

        // ---- every tick

        void tick() {
            if (!unseen.isEmpty()) {
                prepare();
            }
            if (heart && clock % 10 == 0) {
                door();
            }
            List<ServerPlayer> guests = guests();
            if (guests.isEmpty() && here.isEmpty()) {
                return;
            }
            if (clock % 3 == 0) {
                wake(guests);
            }
            if (!guests.isEmpty()) {
                strike(guests);
                ask(guests);
            }
            if (clock % 10 == 0) {
                here.values().removeIf(HumanoidNpc::isRemoved);
                people(guests);
                home(guests);
            }
            if (great != null) {
                great.tick(guests);
            }
            perils.tick();
        }

        /** Looks whether everything stands, one room after the other, and builds what does not: this land may be older than the places under it. */
        private void prepare() {
            Delve.Room r = unseen.poll();
            SitePlan.Piece p = r.piece();
            if (!level.hasChunksAt(new BlockPos(p.x(), p.y(), p.z()), new BlockPos(p.maxX(), p.y(), p.maxZ()))) {
                // Nobody is close enough yet to see it. The others may be there already.
                unseen.addLast(r);
                return;
            }
            if (!SettlementBuilder.stands(level, p)) {
                BlockPos door = new BlockPos(d.x(), d.y(), d.z());
                if (!raised && level.isLoaded(door) && level.getChunkAt(door).getInhabitedTime() > LIVED_IN) {
                    // Somebody has made a home here in the meantime.
                    did("never");
                    unseen.clear();
                    return;
                }
                raised = true;
                SettlementBuilder.raise(level, p);
                for (SitePlan.Piece arch : d.arches()) {
                    if (arch.x() <= p.maxX() && p.x() <= arch.maxX() && arch.z() <= p.maxZ() && p.z() <= arch.maxZ()) {
                        SettlementBuilder.raise(level, arch);
                    }
                }
            }
            whole.add(r.number());
            switch (r.sort()) {
                case "mouth" -> {
                    if (heart) {
                        wall(!Crown.isOpen(c));
                    }
                }
                case "hall", "riddle" -> bars(cells(r.sort(), "gate"), !done(r.sort()), false);
                case "lord" -> {
                    bars(cells("lord", "gate"), false, false);
                    bars(cells("lord", "hoard"), !done("lord"), false);
                }
                default -> {
                }
            }
        }

        // ---- the door that waits for a crown

        /** Fills the doorway, or empties it. */
        private void wall(boolean shut) {
            for (Spot s : room("mouth").spots("seal")) {
                BlockState now = level.getBlockState(pos(s));
                if (shut ? now.isAir() : now.is(DynastyBlocks.IMPERIAL_RELIEF)) {
                    level.setBlock(pos(s), (shut ? DynastyBlocks.IMPERIAL_RELIEF : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }

        /** It has no keyhole. It opens for whoever carries what was made here. */
        private void door() {
            if (Crown.isOpen(c) || !whole.contains(0)) {
                return;
            }
            Vec3 at = middle(pos(room("mouth").spots("door").getFirst()));
            boolean near = false;
            for (ServerPlayer p : level.players()) {
                Hero h = Heroes.of(p);
                if (p.isSpectator() || !h.isMade() || p.position().distanceTo(at) > CALLED) {
                    continue;
                }
                near = true;
                if (h.value("quest:thirteenth") == 3) {
                    Crown.open(c);
                    wall(false);
                    show(SpellFx.Kind.SEAL, at.add(0, 1, 0), 1);
                    show(SpellFx.Kind.TOLL, at.add(0, 3, 0), 2);
                    Magic.sound(level, at, DynastySounds.SEAL, 1.6F);
                    Magic.sound(level, at, DynastySounds.TOLL, 2);
                    for (ServerPlayer o : level.players()) {
                        if (o.position().distanceTo(at) < 40 && Heroes.of(o).isMade()) {
                            Heroes.of(o).hear("open:heart");
                        }
                    }
                    return;
                }
                if (!refused) {
                    h.notice("hint", Line.of("dynasty.notice.heart_shut"), Line.of("dynasty.notice.heart_shut.text"));
                    Magic.sound(level, at, DynastySounds.WARD, 0.8F);
                }
            }
            refused = near;
        }

        /** Lights wake one after the other, the nearest first, as if they had been waiting. */
        private void wake(List<ServerPlayer> guests) {
            for (ServerPlayer p : guests) {
                Delve.Room in = d.at(p.getBlockX(), p.getBlockY(), p.getBlockZ());
                lamps.stream().filter(l -> (in != null && in.number() == l.room || Math.abs(l.at.getY() - p.getY()) < 7 && middle(l.at).distanceTo(p.position()) < LIT) && !isLit(l.at))
                        .min(Comparator.comparingDouble(l -> middle(l.at).distanceTo(p.position()))).ifPresent(l -> {
                            light(l.at, true);
                            show(SpellFx.Kind.WAKE, middle(l.at).add(0, 0.4, 0), 0.8);
                            if (lit++ % 2 == 0) {
                                Magic.sound(level, middle(l.at), DynastySounds.WAKE, 0.6F);
                            }
                        });
            }
        }

        private void strike(List<ServerPlayer> guests) {
            if (done("riddle")) {
                return;
            }
            for (int i = 0; i < runes.size(); i++) {
                List<BlockPos> row = runes.get(i);
                BlockPos mid = row.get(row.size() / 2);
                if (guests.stream().noneMatch(p -> p.position().distanceTo(middle(mid)) < 24)) {
                    continue;
                }
                int beat = Math.floorMod(clock - i * (BEAT / 2), BEAT);
                if (beat == 0) {
                    row.forEach(t -> light(t, true));
                    Magic.sound(level, middle(mid), DynastySounds.RUNE, 0.6F);
                } else if (beat == GLOW) {
                    row.forEach(t -> show(SpellFx.Kind.WARD, middle(t).add(0, 0.6, 0), 0.8));
                    Magic.sound(level, middle(mid), DynastySounds.RUNE_BURST, 0.9F);
                    for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(middle(row.getFirst()), middle(row.getLast())).inflate(1, 1.6, 1))) {
                        boolean on = row.stream().anyMatch(t -> Math.abs(e.getX() - t.getX() - 0.5) < 0.8 && Math.abs(e.getZ() - t.getZ() - 0.5) < 0.8 && e.getY() - t.getY() < 1.4);
                        if (on && (e instanceof ServerPlayer || e instanceof HumanoidNpc n && n.purpose() instanceof Comrade)) {
                            Combat.strike(e, new Blow(new Damage(Map.of(DamageType.ARCANE, e instanceof ServerPlayer ? 20.0 + 3 * d.tier() : 6.0)), 12, 0, false, false, 180), null, e, e.position());
                        }
                    }
                } else if (beat == GLOW + 6) {
                    row.forEach(t -> light(t, false));
                }
            }
        }

        // ---- the riddle

        /** As long as nobody has begun, the lamps show again and again in which order they want to be touched. */
        private void ask(List<ServerPlayer> guests) {
            if (order.isEmpty() || done("riddle") || touched > 0) {
                return;
            }
            BlockPos first = riddle.get(order.getFirst()).getFirst();
            if (guests.stream().noneMatch(p -> p.position().distanceTo(middle(first)) < 15 && Math.abs(p.getY() - first.getY()) < 5)) {
                showing = -40;
                return;
            }
            showing++;
            if (showing == 0 && !done("asked")) {
                did("asked");
                guests.forEach(p -> Heroes.of(p).notice("hint", Line.of("dynasty.notice.lamps"), Line.of("dynasty.notice.lamps.text")));
            }
            if (showing >= 0 && showing % PULSE == 0 && showing / PULSE < order.size()) {
                BlockPos bowl = riddle.get(order.get(showing / PULSE)).getFirst();
                show(SpellFx.Kind.WAKE, middle(bowl).add(0, 0.6, 0), 1.8);
                chime(bowl, showing / PULSE);
            }
            if (showing >= SHOWN) {
                showing = 0;
            }
        }

        private void chime(BlockPos at, int step) {
            level.playSound(null, at, DynastySounds.WAKE, net.minecraft.sounds.SoundSource.BLOCKS, 1.4F, 0.8F + 0.16F * step);
        }

        boolean touch(ServerPlayer p, BlockPos at) {
            int which = riddle.entrySet().stream().filter(e -> e.getValue().contains(at)).map(Map.Entry::getKey).findFirst().orElse(-1);
            if (which < 0) {
                return false;
            }
            if (done("riddle") || isLit(at)) {
                return true;
            }
            if (order.get(touched) == which) {
                light(at, true);
                show(SpellFx.Kind.WAKE, middle(at).add(0, 0.6, 0), 2.2);
                chime(at, touched++);
                if (touched == order.size()) {
                    solved();
                }
                return true;
            }
            touched = 0;
            showing = -50;
            riddle.values().forEach(b -> b.forEach(x -> light(x, false)));
            show(SpellFx.Kind.WARD, middle(at).add(0, 0.5, 0), 2);
            Magic.sound(level, middle(at), DynastySounds.WARD_BREAK, 1);
            Combat.strike(p, new Blow(new Damage(Map.of(DamageType.ARCANE, 12.0 + 3 * d.tier())), 20, 0, false, false, 180), null, p, p.position());
            Heroes.of(p).notice("hint", Line.of("dynasty.notice.lamps.wrong"), Line.NONE);
            return true;
        }

        private void solved() {
            did("riddle");
            bars(cells("riddle", "gate"), false, true);
            runes.forEach(r -> r.forEach(t -> light(t, false)));
            for (ServerPlayer p : guests()) {
                Heroes.of(p).notice("hint", Line.of("dynasty.notice.way_open"), Line.NONE);
            }
        }

        // ---- whoever lives here

        private void people(List<ServerPlayer> guests) {
            if (guests.isEmpty()) {
                return;
            }
            for (Foe f : foes) {
                if (done(f.id) || here.containsKey(f.id) || !whole.contains(f.room)) {
                    continue;
                }
                BlockPos at = pos(f.at);
                if (level.isPositionEntityTicking(at) && guests.stream().anyMatch(p -> p.position().distanceTo(middle(at)) < RISE && Math.abs(p.getY() - at.getY()) < 5)) {
                    HumanoidNpc npc = rise(f.role, f.name, f.at, f.id.equals("chief") ? 2.1 : 1);
                    npc.give(new Resident(f), null);
                    npc.setHomeTo(at, 16);
                    here.put(f.id, npc);
                }
            }
            if (!done("lord") && great == null && whole.contains(room("lord").number())) {
                Spot s = room("lord").spots("lord").getFirst();
                BlockPos at = pos(s);
                if (level.isPositionEntityTicking(at) && guests.stream().anyMatch(p -> p.position().distanceTo(middle(at)) < 34 && Math.abs(p.getY() - at.getY()) < 9)) {
                    great = new Great(s, guests);
                }
            }
        }

        private HumanoidNpc rise(String role, String name, Spot s, double tougher) {
            Vec3 at = Footing.on(level, s);
            HumanoidNpc npc = Cast.stand(c, role, name, at, s.yaw());
            npc.toughen(Depth.toughness(d.tier()) * tougher);
            level.addFreshEntity(npc);
            Magic.show(level, new SpellFx(SpellFx.Kind.RISE, depth.hue(), npc.getId(), at, (float) npc.role().size()));
            Magic.sound(level, at, DynastySounds.RISE, 1);
            return npc;
        }

        /** What came of a fall: gates that open, and who hears of it. */
        private void fell(String id, int room, HumanoidNpc who, LivingEntity by) {
            did(id);
            Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1);
            Hero h = Heroes.victor(who, by);
            if (h != null) {
                h.hear("slay:" + d.kind());
            }
            Delve.Room r = d.rooms().get(room);
            boolean quiet = foes.stream().filter(f -> f.room == room).allMatch(f -> done(f.id));
            if (quiet && r.sort().equals("hall")) {
                did("hall");
                bars(cells("hall", "gate"), false, true);
                guests().forEach(p -> Heroes.of(p).notice("hint", Line.of("dynasty.notice.way_open"), Line.NONE));
            } else if (quiet && r.sort().equals("riddle") && order.isEmpty()) {
                solved();
            }
        }

        private final class Resident implements Purpose {
            private final Foe foe;

            Resident(Foe foe) {
                this.foe = foe;
            }

            @Override
            public void fallen(HumanoidNpc who, LivingEntity by) {
                fell(foe.id, foe.room, who, by);
            }

            @Override
            public void tick(HumanoidNpc who) {
                if (who.tickCount % 90 == 60 && who.getRandom().nextInt(3) == 0) {
                    Magic.sound(level, who.position(), DynastySounds.DROWNED, 0.6F);
                }
            }
        }

        // ---- whoever it belongs to

        private final class Great implements Purpose {
            private final HumanoidNpc body;
            private final BlockPos post;
            private final int[] wait;
            private final Deque<Double> calls = new ArrayDeque<>(depth.lord().calls());
            private final SplittableRandom dice = new SplittableRandom(level.getGameTime());
            private boolean awake;
            private int alone;
            private int rings;
            private int waving = -1;

            Great(Spot s, List<ServerPlayer> guests) {
                Depth.Lord l = depth.lord();
                post = pos(s);
                body = Cast.stand(c, l.role(), DelveDirector.lord(c, d), Footing.on(level, s), s.yaw());
                int others = guests.size() - 1 + guests.stream().map(Heroes::of).filter(Hero::isMade).mapToInt(h -> h.saga().company().people().size()).sum();
                body.toughen(Depth.toughness(d.tier()) * (1 + TOUGHER * Math.min(MINDED, others)));
                body.setPermanentlyInvulnerable(true);
                body.pose("pray", Rest.STAND);
                body.setOpen(heart);
                body.give(this, null);
                body.setHomeTo(post, 12);
                level.addFreshEntity(body);
                here.put("lord", body);
                wait = l.perils().stream().mapToInt(p -> p.every() * 2 / 3).toArray();
            }

            @Override
            public boolean truce(HumanoidNpc who, LivingEntity other) {
                return !awake;
            }

            /** The last emperor is the only one of them who still has something to say. */
            @Override
            public String talk(HumanoidNpc who, ServerPlayer player) {
                return heart && !awake ? "caldren" : "";
            }

            @Override
            public void provoked(HumanoidNpc who, LivingEntity by) {
                begin();
            }

            private void begin() {
                if (awake) {
                    return;
                }
                awake = true;
                body.setOpen(false);
                body.setPermanentlyInvulnerable(false);
                body.pose("", Rest.STAND);
                bars(cells("lord", "gate"), true, true);
                cells("lord", "ring").forEach(p -> light(p, true));
                show(SpellFx.Kind.TOLL, body.position().add(0, 5, 0), 2);
                Magic.sound(level, body.position(), DynastySounds.TOLL, 2);
                Magic.sound(level, body.position(), DynastySounds.DROWNED, 1.8F);
            }

            private void end(boolean beaten) {
                great = null;
                perils.clear();
                here.entrySet().removeIf(e -> {
                    if (e.getKey().startsWith("help/")) {
                        if (beaten) {
                            e.getValue().kill(level);
                        } else {
                            e.getValue().discard();
                        }
                        return true;
                    }
                    return false;
                });
                bars(cells("lord", "gate"), false, true);
                cells("lord", "ring").forEach(p -> light(p, false));
            }

            private void tick(List<ServerPlayer> guests) {
                if (!body.isAlive() || body.isRemoved()) {
                    if (great == this) {
                        end(false);
                    }
                    return;
                }
                if (!awake) {
                    if (heart) {
                        return;
                    }
                    guests.stream().filter(g -> g.isAlive() && g.distanceTo(body) < 10).findFirst().ifPresent(p -> {
                        begin();
                        body.setTarget(p);
                    });
                    return;
                }
                // Whoever waited this long does not tire of it: if everybody is gone, it all begins again.
                List<ServerPlayer> near = guests.stream().filter(g -> g.isAlive() && g.distanceTo(body) < 36).toList();
                alone = near.isEmpty() ? alone + 1 : 0;
                if (alone > 100) {
                    body.discard();
                    here.remove("lord");
                    end(false);
                    return;
                }
                float share = body.getHealth() / body.getMaxHealth();
                if (!calls.isEmpty() && share < calls.peek()) {
                    calls.poll();
                    help(near);
                }
                List<Depth.Peril> all = depth.lord().perils();
                for (int i = 0; i < all.size(); i++) {
                    if (share <= all.get(i).below() && --wait[i] <= 0 && !near.isEmpty()) {
                        wait[i] = all.get(i).every();
                        threaten(all.get(i), near);
                    }
                }
                wave();
            }

            private void help(List<ServerPlayer> near) {
                show(SpellFx.Kind.TOLL, body.position().add(0, 5, 0), 2.4);
                Magic.sound(level, body.position(), DynastySounds.TOLL, 2);
                int n = 0;
                for (Spot s : room("lord").spots("help")) {
                    String id = "help/" + n++;
                    HumanoidNpc old = here.get(id);
                    if (old != null && old.isAlive()) {
                        continue;
                    }
                    HumanoidNpc help = rise(depth.lord().help(), "", s, 0.7);
                    help.give(new Purpose() {
                        @Override
                        public void fallen(HumanoidNpc who, LivingEntity by) {
                            Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1);
                        }
                    }, null);
                    near.stream().findFirst().ifPresent(help::setTarget);
                    here.put(id, help);
                }
            }

            private double harm() {
                return 21 + 3 * d.tier();
            }

            private void burst(Vec3 at, double wide, int wait, Set<LivingEntity> met) {
                BlockPos p = BlockPos.containing(at.x, post.getY(), at.z);
                Delve.Room r = d.at(p.getX(), p.getY(), p.getZ());
                // Nothing comes up through a wall.
                if (r != null && r.sort().equals("lord") && !level.getBlockState(p.above()).isSolid()) {
                    perils.burst(new Vec3(at.x, post.getY(), at.z), body, wide, wait, harm(), met);
                }
            }

            private void threaten(Depth.Peril p, List<ServerPlayer> near) {
                Set<LivingEntity> met = new HashSet<>();
                Vec3 me = body.position();
                ServerPlayer one = near.get(dice.nextInt(near.size()));
                if (p.shape() != Depth.Shape.RINGS) {
                    Magic.sound(level, me, DynastySounds.RUNE, 1);
                }
                switch (p.shape()) {
                    case RINGS -> {
                        rings = p.count();
                        waving = 0;
                        Combat.of(body).fighter().cast(Magic.casting(Magic.WAVE));
                        Magic.sound(level, me, DynastySounds.gather(Magic.WAVE), 1.4F);
                    }
                    case CHASE -> near.forEach(g -> burst(g.position(), 1.9, 0, met));
                    case CROSS -> {
                        double turn = dice.nextInt(2) * Math.PI / 4;
                        for (int arm = 0; arm < 4; arm++) {
                            double a = turn + arm * Math.PI / 2;
                            for (int i = 0; i < 6; i++) {
                                burst(me.add(Math.cos(a) * (2.6 + i * 2.3), 0, Math.sin(a) * (2.6 + i * 2.3)), 1.4, i * 3, met);
                            }
                        }
                    }
                    case LANCE -> {
                        Vec3 way = one.position().subtract(me).multiply(1, 0, 1);
                        way = way.lengthSqr() < 0.01 ? body.getLookAngle() : way.normalize();
                        for (int i = 0; i < 7; i++) {
                            burst(me.add(way.scale(2.2 + i * 2.3)), 1.45, i * 2, met);
                        }
                    }
                    case HALO -> {
                        for (double far : new double[] {6.2, 10.4}) {
                            int n = (int) Math.round(far * Math.TAU / 4);
                            for (int i = 0; i < n; i++) {
                                double a = i * Math.TAU / n;
                                burst(me.add(Math.cos(a) * far, 0, Math.sin(a) * far), 2.3, far > 8 ? 8 : 0, met);
                            }
                        }
                    }
                    case RAIN -> {
                        burst(one.position(), 1.7, 0, met);
                        for (int i = 1; i < p.count(); i++) {
                            double a = dice.nextDouble() * Math.TAU;
                            double far = 2.5 + dice.nextDouble() * 7;
                            burst(one.position().add(Math.cos(a) * far, 0, Math.sin(a) * far), 1.7, 3 + dice.nextInt(18), met);
                        }
                    }
                    case BLINK -> blink(one, met);
                }
            }

            /** Gone from here, and there all of a sudden. */
            private void blink(ServerPlayer from, Set<LivingEntity> met) {
                Vec3 old = body.position();
                for (int i = 0; i < 24; i++) {
                    double a = dice.nextDouble() * Math.TAU;
                    double far = 5 + dice.nextDouble() * 4;
                    BlockPos p = BlockPos.containing(from.getX() + Math.cos(a) * far, post.getY(), from.getZ() + Math.sin(a) * far);
                    Vec3 to = Vec3.atBottomCenterOf(p);
                    Delve.Room r = d.at(p.getX(), p.getY(), p.getZ());
                    if (r == null || !r.sort().equals("lord") || !level.getBlockState(p.below()).isSolid() || to.distanceTo(middle(post)) > 11
                            || !level.noCollision(body, body.getDimensions(body.getPose()).makeBoundingBox(to))) {
                        continue;
                    }
                    burst(old, 2.6, 0, met);
                    show(SpellFx.Kind.WARD, old.add(0, 1.2, 0), 2);
                    body.teleportTo(to.x, to.y, to.z);
                    body.getNavigation().stop();
                    show(SpellFx.Kind.WAKE, to.add(0, 1.2, 0), 2.4);
                    Magic.sound(level, to, DynastySounds.WARD_BREAK, 1.2F);
                    return;
                }
            }

            private void wave() {
                if (waving < 0) {
                    return;
                }
                int release = Magic.casting(Magic.WAVE).release();
                waving++;
                if (waving >= release && (waving - release) % 16 == 0) {
                    perils.ring(body, 0.8 + 0.1 * d.tier());
                    Magic.sound(level, body.position(), DynastySounds.SLAM, 1.6F);
                    if (--rings <= 0) {
                        waving = -1;
                    }
                }
            }

            @Override
            public void fallen(HumanoidNpc who, LivingEntity by) {
                did("lord");
                end(true);
                Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1.6F);
                Magic.show(level, new SpellFx(SpellFx.Kind.FADE, depth.hue(), who.getId(), who.position(), (float) who.role().size() * 2));
                bars(cells("lord", "hoard"), false, true);
                cells("lord", "home").forEach(p -> light(p.below(), true));
                for (ServerPlayer p : guests()) {
                    Hero h = Heroes.of(p);
                    if (h.isMade()) {
                        h.saga().chronicle().visit(DONE + d.place());
                        h.perform(Deed.parse("renown " + (3 + 3 * d.tier())));
                        h.hear("clear:" + d.kind());
                        h.hear("clear:any");
                        if (heart) {
                            h.hear("slay:caldren");
                        }
                        h.hear("clear:" + d.place());
                        h.notice("triumph", Line.of("dynasty.notice.cleared", c.sim().map().pointsOfInterest().get(d.place()).name()), Line.of("dynasty.notice.cleared.text"));
                    }
                }
            }
        }

        // ---- what there is to be had

        boolean open(ServerPlayer p, BlockPos at, BlockState s) {
            Hero one = Heroes.of(p);
            if (one == null || !one.isMade() || s.getValue(Strongbox.OPEN)) {
                return true;
            }
            boolean last = cells("lord", "cache/hoard").contains(at);
            if (last && !done("lord")) {
                return true;
            }
            level.setBlock(at, s.setValue(Strongbox.OPEN, true), Block.UPDATE_ALL);
            Magic.sound(level, middle(at), DynastySounds.STRONGBOX, 1);
            show(SpellFx.Kind.WAKE, middle(at).add(0, 0.6, 0), last ? 2.4 : 1.4);
            SplittableRandom dice = new SplittableRandom(level.getSeed() ^ at.asLong());
            // Nobody who came along goes home with empty hands.
            for (ServerPlayer g : guests()) {
                Hero h = Heroes.of(g);
                if (!h.isMade() || g.distanceTo(p) > 24) {
                    continue;
                }
                h.coin(Depth.coin(d.tier(), last));
                int steel = Depth.steel(d.tier(), last);
                if (steel > 0) {
                    h.perform(Deed.parse("give dynasty:imperial_steel " + steel));
                }
                h.perform(Deed.parse("give dynasty:tonic " + (last ? 2 : 1 + d.tier() / 2)));
                if (last && h.saga().flags().add("won_" + (heart ? "heart" : d.kind()))) {
                    h.perform(Deed.parse("award " + depth.award()));
                } else {
                    Grade g1 = last ? d.tier() > 2 ? Grade.MASTERWORK : Grade.SUPERB : d.tier() > 2 ? Grade.SUPERB : Grade.FINE;
                    ItemStack found = Make.set(new ItemStack(DynastyItems.get(GEAR.get(dice.nextInt(GEAR.size())))), g1);
                    h.notice("done", Line.of("dynasty.notice.found", "@" + found.getItem().getDescriptionId()), Line.of("dynasty.grade." + g1.key()));
                    h.give(found);
                }
            }
            return true;
        }

        private void home(List<ServerPlayer> guests) {
            if (!done("lord")) {
                return;
            }
            BlockPos at = cells("lord", "home").getFirst();
            light(at.below(), true);
            if (clock % 30 == 0 && !guests.isEmpty()) {
                show(SpellFx.Kind.WAKE, middle(at).add(0, 0.4, 0), 1.6);
            }
            for (ServerPlayer p : guests) {
                if (p.position().distanceTo(Vec3.atBottomCenterOf(at)) < 1.1) {
                    Spot step = d.step();
                    Topics.tell(p, new Topics.Scene("dark"));
                    Magic.sound(level, p.position(), DynastySounds.WAKE, 1);
                    p.teleportTo(level, step.x() + 0.5, step.y(), step.z() + 0.5, Set.of(), step.yaw(), 0, true);
                }
            }
        }
    }

    // ---- for tests and for whoever wants to look around

    /**
     * @param c campaign
     * @param place position among the map's places of interest
     * @return whether it has been looked over and found whole
     */
    public static boolean isReady(Campaign c, int place) {
        DelveDirector all = of();
        return all != null && all.c == c && all.sites.containsKey(place) && all.sites.get(place).unseen.isEmpty();
    }

    /**
     * @param c campaign
     * @param place position among the map's places of interest
     * @return the order in which its lamps want to be touched, as places; empty if it asks no riddle
     */
    public static List<BlockPos> answer(Campaign c, int place) {
        DelveDirector all = of();
        Site s = all == null || all.c != c ? null : all.sites.get(place);
        return s == null ? List.of() : s.order.stream().map(i -> s.riddle.get(i).getFirst()).toList();
    }
}
