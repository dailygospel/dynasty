package dev.dynasty.mod.vault;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.block.Lightable;
import dev.dynasty.mod.block.Strongbox;
import dev.dynasty.mod.block.VaultSeal;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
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
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Vault;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the Vault of the Drowned Bell: lights that wake as somebody comes near, the drowned who rise, runes that strike,
 * gates that fall, and the two who guard what hangs in the bell. What is done stays done and is kept with the campaign.
 */
public final class VaultDirector {
    private static final double NEAR = 170;
    private static final String DONE = "vault/";
    private static final List<String> HALLS = List.of("ante", "hall", "script", "cistern");
    private static final double RISE = 13;
    /** Ticks between two strikes of a row of runes, and how long it glows first. */
    private static final int BEAT = 84;
    private static final int GLOW = 22;
    private static final double RUNE_HARM = 24;
    /** Thirteen strokes, every night. */
    private static final int STROKES = 13;
    private static final int STROKE = 46;
    private static final double HEARD = 330;
    /** Stage of the story in which the seal turns. */
    private static final int TURNS = 7;
    /** How much more a great guard can take for everybody who comes along to fight it, and how many of them it minds. */
    private static final double TOUGHER = 0.14;
    private static final int MINDED = 6;

    private static VaultDirector current;

    private record Lamp(BlockPos at, double reach) {
    }

    private record Foe(String id, String room, String role, Spot at) {
    }

    private final Campaign c;
    private final ServerLevel level;
    private final Vault vault;
    private final Map<String, List<BlockPos>> places = new HashMap<>();
    private final List<Lamp> lamps = new ArrayList<>();
    private final List<Foe> foes = new ArrayList<>();
    private final Map<String, HumanoidNpc> here = new HashMap<>();
    private final Map<String, Keepsake> things = new HashMap<>();
    private final List<Ring> rings = new ArrayList<>();
    private final List<Burst> bursts = new ArrayList<>();
    private final Map<java.util.UUID, Integer> blessed = new HashMap<>();
    private Boss boss;
    private int sealTurning = -1;
    private int stroke = -1;
    private long tolled = -1;
    private int lit;
    private int clock;

    private VaultDirector(Campaign c) {
        this.c = c;
        this.level = c.level();
        this.vault = c.land().vault();
        Map<String, Integer> count = new HashMap<>();
        for (SitePlan.Piece p : vault.pieces()) {
            for (Anchor a : p.blueprint().anchors()) {
                Spot s = p.spot(a);
                BlockPos at = new BlockPos(s.x(), s.y(), s.z());
                places.computeIfAbsent(a.kind(), k -> new ArrayList<>()).add(at);
                String[] part = a.kind().split("/");
                if (part[0].equals("sconce")) {
                    lamps.add(new Lamp(at, 11));
                } else if (part[0].equals("rune") && (part[1].equals("stair") || part[1].equals("hall"))) {
                    lamps.add(new Lamp(at, 7));
                } else if (part[0].equals("foe")) {
                    int n = count.merge(part[1], 1, Integer::sum);
                    foes.add(new Foe(part[1] + "/" + n, part[1], part[2], s));
                }
            }
        }
    }

    // ---- hooks

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(VaultDirector::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> current = null);
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> player.isCreative() || !protects(world, pos));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            BlockState s = world.getBlockState(hit.getBlockPos());
            if (s.getBlock() instanceof VaultSeal || s.getBlock() instanceof Strongbox) {
                if (player instanceof ServerPlayer p && of() instanceof VaultDirector v && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    v.use(p, hit.getBlockPos(), s);
                }
                return InteractionResult.SUCCESS;
            }
            return !player.isCreative() && player.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.BlockItem
                    && protects(world, hit.getBlockPos().relative(hit.getDirection())) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
    }

    private static boolean protects(net.minecraft.world.level.Level world, BlockPos pos) {
        VaultDirector v = world.isClientSide() ? null : of();
        return v != null && world == v.level && (v.vault.holds(pos.getX(), pos.getY(), pos.getZ())
                || Math.hypot(pos.getX() - v.vault.x(), pos.getZ() - v.vault.z()) < 14 && pos.getY() > v.vault.y() - 6);
    }

    private static VaultDirector of() {
        Campaign c = CampaignManager.campaign();
        if (c == null) {
            return null;
        }
        if (current == null || current.c != c) {
            current = new VaultDirector(c);
        }
        return current;
    }

    private static void tick(MinecraftServer server) {
        VaultDirector v = server.tickRateManager().runsNormally() ? of() : null;
        if (v != null) {
            v.tick();
        }
    }

    // ---- state

    private boolean done(String what) {
        return c.marks().contains(DONE + what);
    }

    private void did(String what) {
        c.marks().add(DONE + what);
    }

    private List<BlockPos> at(String kind) {
        return places.getOrDefault(kind, List.of());
    }

    private static Vec3 middle(BlockPos p) {
        return Vec3.atCenterOf(p);
    }

    private boolean loaded(BlockPos p) {
        return level.isPositionEntityTicking(p);
    }

    private void sound(BlockPos p, SoundEvent s, float volume) {
        Magic.sound(level, middle(p), s, volume);
    }

    private void show(SpellFx.Kind kind, Vec3 at, double size) {
        Magic.show(level, new SpellFx(kind, "", -1, at, (float) size));
    }

    private List<ServerPlayer> guests() {
        return level.players().stream().filter(p -> !p.isSpectator() && vault.holds(p.getBlockX(), p.getBlockY(), p.getBlockZ())).toList();
    }

    private void light(BlockPos p, boolean on) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof Lightable && s.getValue(Lightable.LIT) != on) {
            level.setBlock(p, s.setValue(Lightable.LIT, on), Block.UPDATE_ALL);
        }
    }

    private boolean isLit(BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof Lightable && s.getValue(Lightable.LIT);
    }

    // ---- every tick

    private void tick() {
        clock++;
        toll();
        turnSeal();
        if (!Footing.near(level, new Vec3(vault.x(), 0, vault.z()), NEAR)) {
            if (!here.isEmpty()) {
                here.values().forEach(HumanoidNpc::discard);
                here.clear();
                boss = null;
            }
            return;
        }
        List<ServerPlayer> guests = guests();
        if (clock % 3 == 0) {
            wake(guests);
        }
        if (!guests.isEmpty()) {
            runes(guests);
        }
        if (clock % 10 == 0) {
            people(guests);
            rest(guests);
        }
        if (clock % 14 == 0 && !guests.isEmpty() && done("return")) {
            at("return").forEach(p -> show(SpellFx.Kind.WAKE, middle(p).add(0, (clock % 42) / 22.0, 0), 2.2));
        }
        if (boss != null) {
            boss.tick(guests);
        }
        rings.removeIf(r -> !r.tick());
        bursts.removeIf(b -> !b.tick());
    }

    /** Lamps light up one after the other, the nearest first, as if they had been waiting. */
    private void wake(List<ServerPlayer> guests) {
        for (ServerPlayer p : guests) {
            Lamp next = null;
            double least = Double.MAX_VALUE;
            for (Lamp l : lamps) {
                double d = middle(l.at).distanceTo(p.position());
                if (d < l.reach && d < least && !isLit(l.at)) {
                    least = d;
                    next = l;
                }
            }
            if (next != null) {
                light(next.at, true);
                show(SpellFx.Kind.WAKE, middle(next.at).add(0, 0.5, 0), 1);
                if (lit++ % 2 == 0 || level.getBlockState(next.at).is(DynastyBlocks.LEY_SCONCE)) {
                    sound(next.at, DynastySounds.WAKE, 0.7F);
                }
            }
        }
    }

    private void runes(List<ServerPlayer> guests) {
        for (int row = 0; row < 4; row++) {
            List<BlockPos> tiles = at("trap/" + row);
            if (tiles.isEmpty() || guests.stream().noneMatch(p -> p.position().distanceTo(middle(tiles.get(0))) < 24)) {
                continue;
            }
            int beat = Math.floorMod(clock - row * (BEAT / 4), BEAT);
            if (beat == 0) {
                tiles.forEach(t -> light(t, true));
                sound(tiles.get(tiles.size() / 2), DynastySounds.RUNE, 0.6F);
            } else if (beat == GLOW) {
                for (BlockPos t : tiles) {
                    Vec3 m = middle(t).add(0, 0.6, 0);
                    show(SpellFx.Kind.WARD, m, 0.8);
                }
                sound(tiles.get(tiles.size() / 2), DynastySounds.RUNE_BURST, 0.9F);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(middle(tiles.get(0)), middle(tiles.get(tiles.size() - 1)))
                        .inflate(1, 1.6, 1))) {
                    boolean hit = tiles.stream().anyMatch(t -> Math.abs(e.getX() - t.getX() - 0.5) < 0.8 && Math.abs(e.getZ() - t.getZ() - 0.5) < 0.8
                            && e.getY() - t.getY() < 1.4);
                    if (hit && (e instanceof ServerPlayer || e instanceof HumanoidNpc n && n.purpose() instanceof Comrade)) {
                        Combat.strike(e, new Blow(new Damage(Map.of(DamageType.ARCANE, e instanceof ServerPlayer ? RUNE_HARM : 6.0)), 12, 0, false, false, 180),
                                null, e, e.position());
                    }
                }
            } else if (beat == GLOW + 6) {
                tiles.forEach(t -> light(t, false));
            }
        }
    }

    // ---- the drowned

    private final class Drowned implements Purpose {
        private final Foe foe;

        Drowned(Foe foe) {
            this.foe = foe;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            did("foe/" + foe.id);
            Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1);
            Hero h = Heroes.victor(who, by);
            if (h != null) {
                h.hear("slay:drowned");
            }
            if (foes.stream().filter(f -> f.room.equals("script")).allMatch(f -> done("foe/" + f.id))) {
                unlock();
            }
        }

        @Override
        public void tick(HumanoidNpc who) {
            if (who.tickCount % 90 == 60 && who.getRandom().nextInt(3) == 0) {
                Magic.sound(level, who.position(), DynastySounds.DROWNED, 0.6F);
            }
        }
    }

    private void unlock() {
        for (BlockPos p : at("cell")) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock door && !s.getValue(DoorBlock.OPEN)) {
                door.setOpen(null, level, s, p, true);
                sound(p, DynastySounds.GATE_OPEN, 0.8F);
            }
        }
    }

    private void people(List<ServerPlayer> guests) {
        here.values().removeIf(HumanoidNpc::isRemoved);
        things.values().removeIf(Keepsake::isRemoved);
        if (guests.isEmpty()) {
            return;
        }
        for (Foe f : foes) {
            if (!HALLS.contains(f.room) || done("foe/" + f.id) || here.containsKey(f.id)) {
                continue;
            }
            BlockPos at = new BlockPos(f.at.x(), f.at.y(), f.at.z());
            if (loaded(at) && guests.stream().anyMatch(p -> p.position().distanceTo(middle(at)) < RISE && Math.abs(p.getY() - at.getY()) < 5)) {
                HumanoidNpc npc = rise(f.role, f.at, "");
                npc.give(new Drowned(f), null);
                npc.setHomeTo(at, 16);
                here.put(f.id, npc);
            }
        }
        if (!done("odo") && here("odo") == null && !Heroes.of(guests.get(0)).saga().flags().contains("found_odo")) {
            Spot s = vault.spot("odo");
            HumanoidNpc odo = Cast.stand(c, "odo", "Odo", Footing.on(level, s), s.yaw());
            odo.pose("hurt_sit", Rest.STAND);
            odo.setOpen(true);
            odo.setPermanentlyInvulnerable(true);
            odo.give(new Purpose() {
                @Override
                public String talk(HumanoidNpc who, ServerPlayer player) {
                    return "odo";
                }

                @Override
                public boolean truce(HumanoidNpc who, LivingEntity other) {
                    return true;
                }
            }, new Still());
            level.addFreshEntity(odo);
            here.put("odo", odo);
        }
        if (!done("tome") && !things.containsKey("tome")) {
            BlockPos p = at("tome").get(0);
            things.put("tome", Keepsake.lay(level, middle(p).add(0, 0.35, 0), null, new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK), "tome"));
        }
        Hero first = Heroes.of(guests.get(0));
        if (done("prelate") && !first.saga().flags().contains("shard_kept") && !first.saga().flags().contains("shard_broken") && !things.containsKey("shard")) {
            shard();
        }
        guard("warden", guests);
        guard("prelate", guests);
    }

    private HumanoidNpc here(String id) {
        return here.get(id);
    }

    /** Has nothing to do and does it in one place. */
    private static final class Still extends net.minecraft.world.entity.ai.goal.Goal {
        Still() {
            setFlags(java.util.EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return true;
        }
    }

    private HumanoidNpc rise(String role, Spot s, String name) {
        Vec3 at = Footing.on(level, s);
        HumanoidNpc npc = Cast.stand(c, role, name, at, s.yaw());
        level.addFreshEntity(npc);
        Magic.show(level, new SpellFx(SpellFx.Kind.RISE, "", npc.getId(), at, (float) npc.role().size()));
        Magic.sound(level, at, DynastySounds.RISE, 1);
        return npc;
    }

    // ---- the warden and the prelate

    private void guard(String who, List<ServerPlayer> guests) {
        if (done(who) || here(who) != null || who.equals("prelate") && !done("warden")) {
            return;
        }
        Foe f = foes.stream().filter(x -> x.role.equals(who)).findFirst().orElseThrow();
        BlockPos at = new BlockPos(f.at.x(), f.at.y(), f.at.z());
        if (!loaded(at) || guests.stream().noneMatch(p -> p.position().distanceTo(middle(at)) < 44)) {
            return;
        }
        HumanoidNpc npc = Cast.stand(c, who, who.equals("warden") ? "The Warden Below" : "The Drowned Prelate", Footing.on(level, f.at), f.at.yaw());
        int others = guests.size() - 1 + guests.stream().map(Heroes::of).filter(Hero::isMade).mapToInt(h -> h.saga().company().people().size()).sum();
        npc.toughen(1 + TOUGHER * Math.min(MINDED, others));
        npc.setPermanentlyInvulnerable(true);
        npc.pose("pray", Rest.STAND);
        boss = new Boss(npc, who, f.at);
        npc.give(boss, null);
        npc.setHomeTo(at, who.equals("warden") ? 9 : 11);
        level.addFreshEntity(npc);
        here.put(who, npc);
        if (who.equals("warden")) {
            bars("gate/shrine", true, false);
            bars("gate/bell", true, false);
            bars("gate/enter", false, false);
        } else {
            bars("gate/bell", false, false);
            at("ward").forEach(p -> light(p, true));
        }
    }

    private void bars(String gate, boolean shut, boolean loud) {
        List<BlockPos> cells = at(gate);
        for (BlockPos p : cells) {
            BlockState want = shut ? Blocks.IRON_BARS.defaultBlockState() : Blocks.AIR.defaultBlockState();
            level.setBlock(p, want, Block.UPDATE_CLIENTS);
        }
        for (BlockPos p : cells) {
            BlockState s = level.getBlockState(p);
            level.setBlock(p, Block.updateFromNeighbourShapes(s, level, p), Block.UPDATE_CLIENTS);
        }
        if (loud && !cells.isEmpty()) {
            sound(cells.get(cells.size() / 2), shut ? DynastySounds.GATE_SHUT : DynastySounds.GATE_OPEN, 1.4F);
        }
    }

    /** One of the two great guards, and the shape their fight takes. */
    private final class Boss implements Purpose {
        private final HumanoidNpc body;
        private final String name;
        private final Spot post;
        private boolean awake;
        private boolean spoken;
        private boolean second;
        /** Whether the guests know what protects the prelate. */
        private boolean told;
        private boolean third;
        private int nextBurst = 60;
        private int nextWave = 140;
        private int waving = -1;
        private int dazed;
        private int alone;

        Boss(HumanoidNpc body, String name, Spot post) {
            this.body = body;
            this.name = name;
            this.post = post;
        }

        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            return !awake;
        }

        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return name;
        }

        @Override
        public void provoked(HumanoidNpc who, LivingEntity by) {
            if (!awake) {
                begin();
            }
        }

        private boolean holy() {
            return name.equals("prelate");
        }

        private void begin() {
            awake = true;
            body.setPermanentlyInvulnerable(false);
            body.setOpen(false);
            body.pose("", Rest.STAND);
            bars(holy() ? "gate/bell" : "gate/enter", true, true);
            at(holy() ? "rune/bell" : "rune/warden").forEach(p -> light(p, true));
            Vec3 at = body.position();
            show(SpellFx.Kind.TOLL, at.add(0, 6, 0), 2);
            Magic.sound(level, at, DynastySounds.TOLL, 2.5F);
            if (holy()) {
                at("ward").forEach(p -> light(p, true));
                body.setShielded(true);
            }
        }

        private void tick(List<ServerPlayer> guests) {
            if (!body.isAlive()) {
                if (boss == this && !done(name)) {
                    boss = null;
                }
                return;
            }
            if (!awake) {
                ServerPlayer p = guests.stream().filter(g -> g.isAlive() && g.distanceTo(body) < (holy() ? 8 : 11)).findFirst().orElse(null);
                if (p != null && holy() && !spoken) {
                    spoken = true;
                    body.pose("", Rest.STAND);
                    body.setOpen(true);
                    dev.dynasty.mod.saga.Talks.begin(p, body);
                } else if (p != null && (!holy() || body.partner() == null)) {
                    begin();
                    body.setTarget(p);
                }
                return;
            }
            // Whoever guards this hall for ever does not tire of waiting: if everybody is gone, it all begins again.
            boolean anybody = guests.stream().anyMatch(g -> g.isAlive() && g.distanceTo(body) < 34);
            alone = anybody ? 0 : alone + 1;
            if (alone > 100) {
                body.discard();
                here.remove(name);
                boss = null;
                bursts.clear();
                alone(HumanoidNpc::discard);
                bars(holy() ? "gate/bell" : "gate/enter", false, true);
                return;
            }
            if (holy()) {
                prelate(guests);
            } else {
                warden(guests);
            }
            waves();
        }

        /** Below half his strength he calls two of the watch back to their posts, and brings the hammer down again and again. */
        private void warden(List<ServerPlayer> guests) {
            if (!second && body.getHealth() < body.getMaxHealth() * 0.55F) {
                second = true;
                nextWave = 190;
                wave(1);
                help(guests);
            } else if (second && --nextWave <= 0) {
                nextWave = 190;
                wave(1);
            }
        }

        private void help(List<ServerPlayer> guests) {
            for (int side : new int[] {-5, 5}) {
                Spot at = null;
                for (int near = 0; near < 4 && at == null; near++) {
                    Spot s = new Spot(post.x() + side - Integer.signum(side) * near, post.y(), post.z() + 3 - near, 0);
                    BlockPos p = new BlockPos(s.x(), s.y(), s.z());
                    at = level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.below()).isSolid() ? s : null;
                }
                if (at == null) {
                    continue;
                }
                HumanoidNpc help = rise("drowned_sentinel", at, "");
                help.give(new Purpose() {
                    @Override
                    public void fallen(HumanoidNpc who, LivingEntity by) {
                        Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1);
                    }
                }, null);
                guests.stream().findFirst().ifPresent(help::setTarget);
                here.put("help/" + side, help);
            }
        }

        /** Whoever was called to help does not outlast the one who called. */
        private void alone(java.util.function.Consumer<HumanoidNpc> end) {
            here.entrySet().removeIf(e -> {
                if (e.getKey().startsWith("help/")) {
                    end.accept(e.getValue());
                    return true;
                }
                return false;
            });
        }

        private void prelate(List<ServerPlayer> guests) {
            boolean warded = at("ward").stream().anyMatch(VaultDirector.this::isLit);
            if (warded && body.isShielded() && !told) {
                // Not everybody has met Odo, who knows how it is done.
                told = true;
                guests.forEach(g -> Heroes.of(g).notice("hint", Line.of("dynasty.notice.warded"), Line.of("dynasty.notice.warded.text")));
            }
            if (body.isShielded() && !warded) {
                body.setShielded(false);
                dazed = 90;
                show(SpellFx.Kind.WARD, body.position().add(0, 1.3, 0), 3);
                Magic.sound(level, body.position(), DynastySounds.WARD_BREAK, 1.6F);
                Combat.of(body).fighter().receive(new Blow(new Damage(Map.of(DamageType.ARCANE, 1.0)), 500, 500, true, false, 180));
                guests.forEach(g -> Heroes.of(g).notice("hint", Line.of("dynasty.notice.ward_broken"), Line.NONE));
            } else if (!second && !warded && body.getHealth() < body.getMaxHealth() * 0.6F) {
                second = true;
                at("ward").forEach(p -> {
                    light(p, true);
                    show(SpellFx.Kind.WAKE, middle(p).add(0, 0.6, 0), 1.6);
                });
                body.setShielded(true);
                told = false;
                show(SpellFx.Kind.TOLL, body.position().add(0, 6, 0), 3);
                Magic.sound(level, body.position(), DynastySounds.TOLL, 2.5F);
                help(guests);
            } else if (second && !third && !warded && body.getHealth() < body.getMaxHealth() * 0.28F) {
                third = true;
                show(SpellFx.Kind.TOLL, body.position().add(0, 6, 0), 3);
                Magic.sound(level, body.position(), DynastySounds.TOLL, 2.5F);
                guests.forEach(g -> Heroes.of(g).notice("hint", Line.of("dynasty.notice.floor"), Line.of("dynasty.notice.floor.text")));
            }
            if (third && --nextBurst <= 0) {
                nextBurst = 62;
                for (ServerPlayer g : guests) {
                    if (g.isAlive() && g.distanceTo(body) < 30) {
                        bursts.add(new Burst(g.position(), body));
                    }
                }
                sound(body.blockPosition(), DynastySounds.RUNE, 1);
            }
            if (dazed > 0) {
                dazed--;
            } else if (--nextWave <= 0) {
                nextWave = second ? 150 : 210;
                wave(second ? 2 : 1);
            }
        }

        private void wave(int count) {
            waving = 0;
            Combat.of(body).fighter().cast(Magic.casting(Magic.WAVE));
            Magic.sound(level, body.position(), DynastySounds.gather(Magic.WAVE), 1.4F);
            ringsLeft = count;
        }

        private int ringsLeft;

        private void waves() {
            if (waving < 0) {
                return;
            }
            int release = Magic.casting(Magic.WAVE).release();
            waving++;
            if (waving >= release && (waving - release) % 16 == 0) {
                ringsLeft--;
                rings.add(new Ring(body.position(), body));
                Magic.show(level, new SpellFx(SpellFx.Kind.WAVE, "", body.getId(), body.position(), 15));
                Magic.sound(level, body.position(), DynastySounds.WAVE, 1.6F);
                Magic.sound(level, body.position(), holy() ? DynastySounds.TOLL : DynastySounds.SLAM, 1.6F);
                if (ringsLeft <= 0) {
                    waving = -1;
                }
            }
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            did(name);
            boss = null;
            rings.clear();
            bursts.clear();
            alone(h -> h.kill(level));
            Magic.sound(level, who.position(), DynastySounds.DROWNED_DEATH, 1.6F);
            Magic.show(level, new SpellFx(SpellFx.Kind.FADE, name, who.getId(), who.position(), (float) who.role().size() * 2));
            for (ServerPlayer p : guests()) {
                Hero h = Heroes.of(p);
                h.hear("slay:" + name);
                if (h.isMade()) {
                    h.perform(Deed.parse("renown " + (holy() ? 12 : 5)));
                    h.perform(Deed.parse("give dynasty:" + (holy() ? "crosier" : "bell_maul") + " 1"));
                    h.perform(Deed.parse("give dynasty:imperial_steel " + (holy() ? 2 : 1)));
                }
            }
            if (holy()) {
                bars("gate/bell", false, true);
                at("ward").forEach(p -> light(p, false));
                shard();
            } else {
                for (String g : List.of("gate/enter", "gate/shrine", "gate/bell")) {
                    bars(g, false, true);
                }
            }
        }
    }

    private void shard() {
        BlockPos high = at("shard").get(0);
        Spot under = vault.spot("foe/bell/prelate");
        Vec3 low = new Vec3(under.x() + 0.5, under.y() + 1.1, under.z() + 0.5);
        things.put("shard", Keepsake.lay(level, middle(high), low, new ItemStack(dev.dynasty.mod.combat.DynastyItems.get("crown_shard")), "shard"));
        sound(high, DynastySounds.SHARD, 1.4F);
    }

    /** A ring of force that runs outward along the floor. Whoever jumps in time, or dashes through, is not touched. */
    private final class Ring {
        private static final double PACE = 0.5;
        private static final double FAR = 15;
        private final Vec3 from;
        private final HumanoidNpc by;
        private final java.util.Set<LivingEntity> met = new java.util.HashSet<>();
        private double radius = 1.2;

        Ring(Vec3 from, HumanoidNpc by) {
            this.from = from;
            this.by = by;
        }

        boolean tick() {
            radius += PACE;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, from).inflate(radius + 1, 2.5, radius + 1))) {
                double d = Math.hypot(e.getX() - from.x, e.getZ() - from.z);
                if (Math.abs(d - radius) < 0.75 && Math.abs(e.getY() - from.y) < 0.55 && by.isEnemy(e) && e.isAlive() && met.add(e)) {
                    Combat.strike(e, new Blow(new Damage(Map.of(DamageType.BLUNT, 14.0, DamageType.ARCANE, 12.0)), 30, 60, true, false, 180), by, by,
                            e.position().add(0, 0.8, 0));
                }
            }
            return radius < FAR;
        }
    }

    /** The floor glows where somebody stood, and a moment later the bell's voice comes up through it. */
    private final class Burst {
        private static final int WARNING = 26;
        private static final double WIDE = 1.9;
        private final Vec3 at;
        private final HumanoidNpc by;
        private int age;

        Burst(Vec3 at, HumanoidNpc by) {
            this.at = at;
            this.by = by;
        }

        boolean tick() {
            if (age % 6 == 0 && age < WARNING - 4) {
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + age * 0.1;
                    show(SpellFx.Kind.WAKE, at.add(Math.cos(a) * WIDE * 0.8, 0.15, Math.sin(a) * WIDE * 0.8), 0.8);
                }
            }
            if (++age < WARNING) {
                return true;
            }
            show(SpellFx.Kind.WARD, at.add(0, 0.7, 0), 2.2);
            Magic.sound(level, at, DynastySounds.RUNE_BURST, 1.2F);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(WIDE, 2, WIDE))) {
                if (Math.hypot(e.getX() - at.x, e.getZ() - at.z) < WIDE && by.isEnemy(e) && e.isAlive()) {
                    Combat.strike(e, new Blow(new Damage(Map.of(DamageType.ARCANE, 30.0)), 25, 60, true, false, 180), by, by, e.position().add(0, 0.8, 0));
                }
            }
            return false;
        }
    }

    // ---- places

    private void rest(List<ServerPlayer> guests) {
        BlockPos shrine = at("shrine").get(0);
        blessed.replaceAll((k, v) -> v - 10);
        for (ServerPlayer p : guests) {
            Hero h = Heroes.of(p);
            if (p.position().distanceTo(middle(shrine)) < 3.4 && blessed.getOrDefault(p.getUUID(), 0) <= 0 && h.isMade()
                    && (h.wounds() > 5 || h.saga().mana() < h.sheet().maxMana() * 0.9)) {
                blessed.put(p.getUUID(), 1200);
                p.setHealth(p.getMaxHealth());
                h.saga().mana(h.sheet().maxMana());
                h.company().rest();
                Magic.show(level, new SpellFx(SpellFx.Kind.HEAL, "mend", p.getId(), p.position(), 2));
                sound(shrine, DynastySounds.cast("mend"), 1);
                h.notice("hint", Line.of("dynasty.notice.shrine"), Line.of("dynasty.notice.shrine.text"));
            }
            if (done("return") && at("return").stream().anyMatch(r -> p.position().distanceTo(Vec3.atBottomCenterOf(r)) < 1.3)) {
                Spot step = vault.spot("step");
                Topics.tell(p, new Topics.Scene("dark"));
                Magic.sound(level, p.position(), DynastySounds.WAKE, 1);
                p.teleportTo(level, step.x() + 0.5, step.y(), step.z() + 0.5, java.util.Set.of(), step.yaw(), 0, true);
            }
        }
    }

    /**
     * The story of the shard is over: the way home opens.
     *
     * @param c campaign
     */
    public static void settle(Campaign c) {
        VaultDirector v = of();
        if (v != null) {
            v.did("return");
            v.at("rune/gate").forEach(p -> v.light(p, true));
            v.at("rune/gate").stream().findFirst().ifPresent(p -> {
                v.show(SpellFx.Kind.WAKE, middle(p).add(0, 1, 0), 3);
                v.sound(p, DynastySounds.WAKE, 1.5F);
            });
        }
    }

    /**
     * Something struck a point in space: a blade, a spell. Braziers go out.
     *
     * @param level level
     * @param at where
     * @param reach how far it reached
     */
    public static void struck(ServerLevel level, Vec3 at, double reach) {
        VaultDirector v = current;
        if (v == null || v.level != level || v.boss == null || !v.boss.awake || !v.boss.holy()) {
            return;
        }
        for (BlockPos p : v.at("ward")) {
            if (v.isLit(p) && middle(p).distanceTo(at) < reach + 0.75) {
                v.light(p, false);
                v.show(SpellFx.Kind.WARD, middle(p).add(0, 0.4, 0), 2);
                v.sound(p, DynastySounds.WARD_BREAK, 1);
            }
        }
    }

    private void use(ServerPlayer p, BlockPos pos, BlockState s) {
        Hero h = Heroes.of(p);
        if (h == null || !h.isMade()) {
            return;
        }
        if (s.getBlock() instanceof Strongbox) {
            if (!s.getValue(Strongbox.OPEN)) {
                level.setBlock(pos, s.setValue(Strongbox.OPEN, true), Block.UPDATE_ALL);
                sound(pos, DynastySounds.STRONGBOX, 1);
                h.coin(1400);
                h.perform(Deed.parse("give dynasty:tonic 2"));
                h.perform(Deed.parse("give dynasty:imperial_sword 1"));
                h.perform(Deed.parse("give dynasty:imperial_steel 2"));
            }
            return;
        }
        if (sealTurning >= 0) {
            return;
        }
        // Whoever won both halves and woke the stones gets in, even if one half has since been thrown into a pond.
        if (h.value("quest:bell") == TURNS) {
            h.perform(Deed.parse("take dynasty:seal_half 2"));
            sealTurning = 0;
            Spot step = vault.spot("step");
            // In front of the stone, or the door would hide its own light.
            Vec3 out = new Vec3(step.x() + 0.5, sealMiddle().y, step.z() + 0.5).subtract(sealMiddle()).normalize();
            show(SpellFx.Kind.SEAL, sealMiddle().add(out.scale(1.5)), 1);
            Magic.sound(level, sealMiddle(), DynastySounds.SEAL, 2);
            tolls(new BlockPos(step.x(), step.y(), step.z()));
        } else {
            boolean whole = h.value("item:seal_half") >= 2 || h.value("quest:bell") == TURNS - 1 || h.value("quest:bell") == TURNS - 2;
            h.notice("hint", Line.of("dynasty.notice.sealed"), Line.of(whole ? "dynasty.notice.sealed.stones" : h.value("item:seal_half") == 1 ? "dynasty.notice.sealed.half" : "dynasty.notice.sealed.none"));
            sound(pos, DynastySounds.WARD, 0.6F);
        }
    }

    private void tolls(BlockPos at) {
        Magic.sound(level, middle(at), DynastySounds.TOLL_FAR, 1.4F);
    }

    private Vec3 sealMiddle() {
        Vec3 sum = Vec3.ZERO;
        for (BlockPos p : at("seal")) {
            sum = sum.add(middle(p));
        }
        return sum.scale(1.0 / at("seal").size());
    }

    /** The great wheel turns, and then its pieces sink back into the hill one after the other. */
    private void turnSeal() {
        if (sealTurning < 0) {
            return;
        }
        sealTurning++;
        if (sealTurning >= 50 && sealTurning % 4 == 0) {
            List<BlockPos> left = at("seal").stream().filter(p -> level.getBlockState(p).getBlock() instanceof VaultSeal)
                    .sorted(java.util.Comparator.comparingInt((BlockPos p) -> -p.getY())).toList();
            if (left.isEmpty()) {
                sealTurning = -1;
                for (ServerPlayer p : level.players()) {
                    if (p.position().distanceTo(sealMiddle()) < 40) {
                        Heroes.of(p).hear("open:vault");
                    }
                }
            } else {
                BlockPos p = left.get(0);
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                show(SpellFx.Kind.WARD, middle(p), 0.9);
            }
        }
    }

    /** Every night, an hour before midnight, thirteen strokes under the ground. */
    private void toll() {
        if (done("prelate")) {
            return;
        }
        if (stroke < 0) {
            if (c.minute() >= 1380 && tolled != c.day()) {
                tolled = c.day();
                stroke = 0;
            }
            return;
        }
        if (stroke % STROKE == 0) {
            for (ServerPlayer p : level.players()) {
                double d = Math.hypot(p.getX() - vault.x(), p.getZ() - vault.z());
                if (d < HEARD * 1.6 && !vault.holds(p.getBlockX(), p.getBlockY(), p.getBlockZ())) {
                    Vec3 way = new Vec3(vault.x() - p.getX(), 0, vault.z() - p.getZ()).normalize().scale(12);
                    level.playSound(null, p.getX() + way.x, p.getY() - 6, p.getZ() + way.z, DynastySounds.TOLL_FAR, net.minecraft.sounds.SoundSource.AMBIENT,
                            (float) Math.clamp(1.6 - d / HEARD, 0.25, 1.3), 1);
                }
            }
        }
        if (++stroke >= STROKES * STROKE) {
            stroke = -1;
        }
    }

    /**
     * @param id hall and number, or the name of a guard
     * @return whether that one has been beaten for good
     */
    public static boolean isBeaten(String id) {
        VaultDirector v = of();
        return v != null && (v.done(id) || v.done("foe/" + id));
    }

    /** @return ids of everything in the vault that has to be beaten, halls first */
    public static Iterator<String> guards() {
        VaultDirector v = of();
        return v == null ? List.<String>of().iterator() : v.foes.stream().map(f -> HALLS.contains(f.room) ? f.id : f.role).toList().iterator();
    }

    /**
     * The tome was read.
     *
     * @param c campaign
     */
    public static void read(Campaign c) {
        c.marks().add(DONE + "tome");
    }
}
