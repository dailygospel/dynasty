package dev.dynasty.mod.saga;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.band.Bands;
import dev.dynasty.mod.block.Strongbox;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.crime.Archers;
import dev.dynasty.mod.crime.Cell;
import dev.dynasty.mod.crime.Stores;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Townsfolk.Neighbour;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.crime.Rap;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What happens to thieves: who sees them, who comes for them, and where they spend the night. */
public final class Law {
    /** Blocks at which people notice what somebody does in broad daylight. */
    private static final double SIGHT = 16;
    private static final double CROUCHED = 0.45;
    private static final double DARK = 0.65;
    /** Guards have trained eyes, though whoever crouches gets past them as past anybody. */
    private static final double WATCH = 1.5;
    /** Ticks for which guards go on searching for somebody nobody has seen again. */
    private static final int SEARCH = 2400;
    /** Ticks after the last sight of somebody for which it is plain where they went. */
    private static final int WARM = 100;
    /** Blocks at which a guard knows somebody again who got away earlier. */
    private static final int KNOWN = 20;
    /** Guards who go after somebody for something small, and for something worse, which begins at so many pence. */
    private static final int PAIR = 3;
    private static final int POSSE = 6;
    private static final long WORSE = 500;
    /** Ticks for which nobody gets at somebody until they are told to come down, until that counts as resisting, and until archers come. */
    private static final int WARNED = 80;
    private static final int STUBBORN = 240;
    private static final int ARCHERS = 100;
    /** Ticks until there are new archers for those who fell. */
    private static final int RELIEF = 900;
    /** Blocks around somebody in which guards count as being after them. */
    private static final int CLOSE = 24;
    /** How often a guard asks before drawing a sword, and ticks between two times. */
    private static final int ASKS = 2;
    private static final int GRACE = 80;
    /** Ticks without a guard in sight until a fight is over. */
    private static final int QUIET = 1200;
    /** Blocks beyond the edge of a place at which its guards turn back. */
    private static final int BOUNDS = 80;
    /** How likely somebody is found in a stranger's bed before they are up. An innkeeper knows who has paid, and always looks. */
    private static final double FOUND = 2 / 3.0;
    /** Ticks until the screen has gone dark. */
    private static final int DUSK = 26;
    /** What a merchant pays for silver, compared to its worth. */
    private static final double PAWN = 0.6;
    private static final List<String> SILVER = List.of("dynasty:silver_ring", "dynasty:silver_cup", "dynasty:candlestick");
    private static final List<String> COINS = List.of("dynasty:penny", "dynasty:crown_coin");

    /** What the guards have taken off somebody, saved with that player so that nothing is ever lost or doubled. */
    private record Kept(int cell, List<ItemStack> things) {
        private static final Codec<Kept> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("cell").forGetter(Kept::cell),
                ItemStack.CODEC.listOf().fieldOf("things").forGetter(Kept::things)).apply(i, Kept::new));
    }

    private static final AttachmentType<Kept> KEPT = AttachmentRegistry.create(DynastyMod.id("kept"), b -> b.persistent(Kept.CODEC).copyOnDeath());

    /** What is going on around one player just now. None of it matters once they leave. */
    private static final class Trouble {
        private int alarm = -1;
        private int until;
        private int fighting = -1;
        private int calm;
        /** Whether they crouched when they last had nothing open. */
        private boolean low;
        /** When and where somebody last saw them. */
        private int seenAt;
        private Vec3 seen = Vec3.ZERO;
        /** For how many ticks no guard could get at them, and when archers were last sent for. */
        private int aloft;
        private int called = -RELIEF;
        private int asked;
        private int grace;
        private HumanoidNpc guard;
        private long greedy = -1;
        /** The place that wants them for nothing worse than sleeping there, and when it last found them at it. */
        private int bed = -1;
        private int bedAt;
        private int told = -1;
        private Topics.Reach reach = Topics.Reach.NOTHING;
        private Runnable next;
        private int at;
    }

    private static final Map<UUID, Trouble> TROUBLE = new HashMap<>();

    private Law() {
    }

    /** Hooks into the server. */
    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p
                && use(p, hit.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        // Nobody digs their way out with a spoon.
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> !(player instanceof ServerPlayer p) || p.isCreative()
                || !(Heroes.of(p) instanceof Hero h) || !cell(h).filter(c -> c.holds(pos)).isPresent());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> TROUBLE.clear());
    }

    private static Trouble of(Player p) {
        return TROUBLE.computeIfAbsent(p.getUUID(), u -> new Trouble());
    }

    /** They left; what they did stays in the books. */
    static void forget(ServerPlayer p) {
        TROUBLE.remove(p.getUUID());
    }

    private static int now(ServerPlayer p) {
        return p.level().getServer().getTickCount();
    }

    private static int id(SitePlan plan) {
        return plan.info().site().id().value();
    }

    private static long fine(Hero h, int town) {
        return town < 0 ? 0 : h.saga().rap().fine(town, h.campaign().day());
    }

    /** Whose watch the player has to do with: the one that locked them up, or else the one of the place they are in. */
    private static int town(Hero h) {
        SitePlan here = h.here();
        return h.saga().rap().isLocked() ? h.saga().rap().by() : here == null ? -1 : id(here);
    }

    /** The cell the player sits in. */
    private static Optional<Cell> cell(Hero h) {
        if (!h.saga().rap().isLocked()) {
            return Optional.empty();
        }
        SettlementId at = new SettlementId(h.saga().rap().cell());
        return Cell.at(h.campaign(), at, h.player().blockPosition()).or(() -> Cell.of(h.campaign(), at));
    }

    // ---- eyes

    /**
     * @param who somebody
     * @param p a player
     * @return whether they would notice what the player does
     */
    public static boolean sees(HumanoidNpc who, ServerPlayer p) {
        if (!who.isAlive() || who.rest() == Rest.LIE) {
            return false;
        }
        // The game lets go of the crouch key while a chest is open; whoever crept up to it still kneels before it.
        boolean low = p.isCrouching() || p.containerMenu != p.inventoryMenu && of(p).low;
        Campaign c = CampaignManager.campaign();
        double reach = SIGHT * (low ? CROUCHED : who.purpose() instanceof Neighbour b && b.isGuard() ? WATCH : 1) * (c != null && c.isNight() ? DARK : 1);
        double d = who.distanceTo(p);
        if (d > reach) {
            return false;
        }
        Vec3 to = p.position().subtract(who.position()).multiply(1, 0, 1).normalize();
        // Very near, footsteps and breathing are enough.
        return (d < (low ? 1.5 : 3.5) || to.dot(Vec3.directionFromRotation(0, who.getYHeadRot())) > 0.1) && who.hasLineOfSight(p);
    }

    /**
     * @param p a player
     * @param among who might be looking
     * @return the nearest of them who is; empty if nobody is
     */
    public static Optional<HumanoidNpc> witness(ServerPlayer p, Collection<HumanoidNpc> among) {
        return among.stream().filter(n -> sees(n, p)).min(Comparator.comparingDouble(p::distanceToSqr));
    }

    private static List<HumanoidNpc> neighbours(ServerPlayer p, int town, double distance, boolean guards) {
        return p.level().getEntitiesOfClass(HumanoidNpc.class, p.getBoundingBox().inflate(distance),
                n -> n.isAlive() && n.purpose() instanceof Neighbour b && id(b.home()) == town && (!guards || b.isGuard()));
    }

    // ---- stealing

    /**
     * Somebody took something that came with the world.
     *
     * @param p who
     * @param from whose it was
     * @param all everything they took since they opened it, by item
     * @param more what of it is new
     * @return whether they were caught at it
     */
    public static boolean taken(ServerPlayer p, Stores.Store from, Map<String, Integer> all, Map<String, Integer> more) {
        if (p.isCreative() || from.owner() == Stores.Owner.NOBODY || !(Heroes.of(p) instanceof Hero h) || !h.isMade()) {
            return false;
        }
        if (from.owner() == Stores.Owner.BAND) {
            if (!Bands.robbed(p, from.hideout())) {
                return false;
            }
            h.notice("wanted", Line.of("dynasty.notice.robbed"), Line.of("dynasty.notice.robbed.text"));
            return true;
        }
        SettlementId at = from.plan().info().site().id();
        if (Court.isMine(h, at)) {
            return false;
        }
        Trouble t = of(p);
        if (t.greedy != h.campaign().day()) {
            // The company has eyes as well, but says so only once a day.
            t.greedy = h.campaign().day();
            h.seen(CompanionProfile.Leaning.GREED);
        }
        HumanoidNpc saw = witness(p, neighbours(p, at.value(), SIGHT, false)).orElse(null);
        if (saw == null) {
            return false;
        }
        h.saga().rap().steal(at.value(), all, Campaign.rules().loot().worth(all), h.campaign().day());
        saw.getLookControl().setLookAt(p);
        saw.playSound(DynastySounds.Voice.CRY.of(saw), 1.2F, saw.getVoicePitch());
        p.level().sendParticles(ParticleTypes.ANGRY_VILLAGER, saw.getX(), saw.getEyeY() + 0.6, saw.getZ(), 3, 0.25, 0.15, 0.25, 0);
        alarm(h, at.value());
        t.asked = 0;
        t.told = at.value();
        t.bed = -1;
        h.notice("wanted", Line.of("dynasty.notice.thief"), Line.of("dynasty.notice.thief.text", from.plan().info().name(), Gossip.money(fine(h, at.value()))));
        h.sync();
        return true;
    }

    /**
     * Somebody lies down where they have no right to. Seen, they do not get to sleep; unseen, they do, and may be found in the morning.
     *
     * @param h who
     * @param b in whose bed
     */
    static void trespass(Hero h, Beds.Bed b) {
        ServerPlayer p = h.player();
        Trouble t = of(p);
        SettlementId at = b.plan().info().site().id();
        if (t.bed == at.value() && now(p) - t.bedAt < SEARCH && fine(h, at.value()) > 0) {
            // The guards are on their way: this is no time to turn over.
            h.notice("wanted", Line.of("dynasty.notice.bed.awake"), Line.of("dynasty.notice.bed.awake.text"));
            return;
        }
        HumanoidNpc saw = witness(p, neighbours(p, at.value(), SIGHT, false)).orElse(null);
        if (saw != null) {
            saw.getLookControl().setLookAt(p);
            saw.playSound(DynastySounds.Voice.CRY.of(saw), 1.2F, saw.getVoicePitch());
            p.level().sendParticles(ParticleTypes.ANGRY_VILLAGER, saw.getX(), saw.getEyeY() + 0.6, saw.getZ(), 3, 0.25, 0.15, 0.25, 0);
        } else {
            Deeds.sleep(h, 1);
            Topics.tell(p, new Topics.Scene("rest"));
            if (!b.inn() && p.getRandom().nextDouble() >= FOUND) {
                h.notice("hint", Line.of("dynasty.notice.bed.lucky"), Line.of("dynasty.notice.bed.lucky.text"));
                h.presence().autosave(true);
                return;
            }
        }
        boolean only = fine(h, at.value()) == 0 || t.bed == at.value();
        h.saga().rap().add(at.value(), Rap.TRESPASS, h.campaign().day());
        alarm(h, at.value());
        t.asked = 0;
        t.told = at.value();
        t.bed = only ? at.value() : -1;
        t.bedAt = now(p);
        h.notice("wanted", Line.of(saw != null ? "dynasty.notice.bed.seen" : "dynasty.notice.bed.found"),
                Line.of(b.inn() ? "dynasty.notice.bed.inn" : "dynasty.notice.bed.home", b.plan().info().name(), Gossip.money(fine(h, at.value()))));
        h.sync();
        if (saw == null) {
            // Only now, or loading the game would undo the fine and keep the night.
            h.presence().autosave(true);
        }
    }

    private static void alarm(Hero h, int town) {
        Trouble t = of(h.player());
        t.alarm = town;
        t.until = now(h.player()) + SEARCH;
        t.seenAt = now(h.player());
        t.seen = h.player().position();
    }

    /**
     * @param guard a guard who is after somebody
     * @param p whom
     * @return whether it is plain where they are; otherwise one has to look for them
     */
    public static boolean knows(HumanoidNpc guard, ServerPlayer p) {
        return now(p) - of(p).seenAt < WARM || sees(guard, p);
    }

    /**
     * @param p somebody guards are after
     * @return where they were last seen
     */
    public static Vec3 last(ServerPlayer p) {
        return of(p).seen;
    }

    // ---- the watch

    /**
     * @param guard a guard with nothing better to do
     * @return whom they should have a word with; null if there is nobody
     */
    public static ServerPlayer wanted(HumanoidNpc guard) {
        if (!(guard.purpose() instanceof Neighbour b) || guard.getTarget() != null || !(guard.level() instanceof ServerLevel level)) {
            return null;
        }
        int town = id(b.home());
        for (ServerPlayer p : level.players()) {
            double d = guard.distanceTo(p);
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || !(Heroes.of(p) instanceof Hero h) || !h.isMade() || h.saga().rap().isLocked()
                    || fine(h, town) == 0) {
                continue;
            }
            Trouble t = of(p);
            boolean seen = sees(guard, p);
            if (t.fighting >= 0 || t.next != null || now(p) < t.grace || h.talk() != null && h.talk().who() != guard
                    || !(t.alarm == town && now(p) < t.until) && !(seen && d < KNOWN)) {
                continue;
            }
            if (neighbours(p, town, d, true).stream().filter(g -> g != guard && g.distanceTo(p) < d).count() >= (fine(h, town) < WORSE ? PAIR : POSSE)) {
                continue;
            }
            if (seen) {
                alarm(h, town);
            }
            return p;
        }
        return null;
    }

    /**
     * A guard has caught up with somebody.
     *
     * @param guard who
     * @param p with whom
     */
    public static void confront(HumanoidNpc guard, ServerPlayer p) {
        if (!(Heroes.of(p) instanceof Hero h) || h.talk() != null || guard.partner() != null || !(guard.purpose() instanceof Neighbour b)) {
            return;
        }
        Trouble t = of(p);
        if (t.next != null || t.fighting >= 0 || now(p) < t.grace || h.saga().rap().isLocked() || fine(h, id(b.home())) == 0) {
            // Another guard was quicker, and the matter is settled or about to be.
            return;
        }
        if (t.asked++ >= ASKS) {
            resist(h, id(b.home()));
            return;
        }
        if (p.containerMenu != p.inventoryMenu) {
            p.closeContainer();
        }
        t.guard = guard;
        Talks.begin(p, guard, "arrest");
    }

    /**
     * @param other somebody
     * @param town settlement
     * @return whether its guards have drawn their swords on them
     */
    public static boolean isFighting(LivingEntity other, SitePlan town) {
        return other instanceof ServerPlayer p && TROUBLE.get(p.getUUID()) instanceof Trouble t && t.fighting == id(town);
    }

    private static void resist(Hero h, int town) {
        Trouble t = of(h.player());
        if (town < 0 || t.fighting >= 0) {
            return;
        }
        t.fighting = town;
        t.bed = -1;
        t.calm = 0;
        alarm(h, town);
        h.saga().rap().add(town, Rap.RESISTING, h.campaign().day());
        h.notice("wanted", Line.of("dynasty.notice.resist"), Line.of("dynasty.notice.resist.text"));
        rouse(h.player(), town);
    }

    private static boolean rouse(ServerPlayer p, int town) {
        List<HumanoidNpc> guards = neighbours(p, town, 64, true);
        // Swords ring far, and wake people up.
        guards.stream().filter(g -> g.getTarget() == null && (sees(g, p) || g.distanceTo(p) < 40)).forEach(g -> g.setTarget(p));
        return guards.stream().anyMatch(g -> g.getTarget() == p);
    }

    /** Whether somebody has built themselves in: nobody can see them, and everybody knows where they are. */
    private static boolean immured(ServerPlayer p) {
        ServerLevel level = p.level();
        BlockPos feet = p.blockPosition();
        return !clear(level, feet.above(2)) && net.minecraft.core.Direction.Plane.HORIZONTAL.stream().noneMatch(d -> clear(level, feet.relative(d)) && clear(level, feet.above().relative(d)));
    }

    private static boolean clear(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty();
    }

    /** Whether guards stand around somebody without getting at them: on a pillar, on a roof, behind blocks. */
    private static boolean aloft(ServerPlayer p, List<HumanoidNpc> guards) {
        return guards.stream().anyMatch(g -> g.rest() != Rest.LIE && Math.hypot(g.getX() - p.getX(), g.getZ() - p.getZ()) < CLOSE) && guards.stream().noneMatch(g -> gets(g, p));
    }

    /** Whether a guard has somebody before their sword, or is on a way that leads there. Those who only walk their rounds are on other ways. */
    private static boolean gets(HumanoidNpc g, ServerPlayer p) {
        return Math.hypot(g.getX() - p.getX(), g.getZ() - p.getZ()) < 4 && Math.abs(g.getY() - p.getY()) < 1.8 && g.hasLineOfSight(p)
                || g.getNavigation().getPath() instanceof Path way && way.canReach() && way.getTarget().closerThan(p.blockPosition(), 4);
    }

    /** Somebody is after them, all the while: whoever sees them says so, and whoever is out of reach of swords gets arrows. */
    private static void hunt(Hero h, Trouble t, int town) {
        ServerPlayer p = h.player();
        List<HumanoidNpc> people = neighbours(p, town, SIGHT * WATCH, false);
        boolean walled = immured(p);
        if (walled && now(p) - t.seenAt < SEARCH || witness(p, people).isPresent() || Archers.see(p)) {
            alarm(h, town);
        }
        List<HumanoidNpc> guards = people.stream().filter(n -> n.purpose() instanceof Neighbour b && b.isGuard()).toList();
        if (p.getY() < h.campaign().plan(new SettlementId(town)).info().site().groundY() - 5) {
            // Under the ground nobody is out of reach, it only takes the guards a while to come down.
            t.aloft = 0;
            return;
        }
        if (h.talk() != null || now(p) - t.seenAt >= WARM || !aloft(p, guards)) {
            t.aloft = Math.max(0, t.aloft - 40);
            return;
        }
        t.aloft += 20;
        if (t.fighting < 0) {
            if (t.aloft == WARNED) {
                h.notice("wanted", Line.of("dynasty.notice.aloft"), Line.of("dynasty.notice.aloft.text"));
                guards.stream().min(Comparator.comparingDouble(p::distanceToSqr)).ifPresent(g -> g.playSound(DynastySounds.Voice.CRY.of(g), 1.2F, g.getVoicePitch()));
            } else if (t.aloft >= STUBBORN) {
                resist(h, town);
            }
        } else if (t.aloft >= ARCHERS && !walled && now(p) - t.called > RELIEF) {
            SitePlan plan = h.campaign().plan(new SettlementId(town));
            if (Archers.call(p, plan)) {
                t.called = now(p);
                h.notice("wanted", Line.of("dynasty.notice.archers"), Line.of("dynasty.notice.archers.text"));
            }
        }
    }

    /**
     * A guard fell.
     *
     * @param town whose
     * @param by who did it; may be null
     * @param who the guard
     */
    public static void slain(SitePlan town, LivingEntity by, HumanoidNpc who) {
        Hero h = Heroes.victor(who, by);
        if (h != null && isFighting(h.player(), town)) {
            h.saga().rap().add(id(town), Rap.BLOOD, h.campaign().day());
            h.saga().standing().honour(-10);
            h.seen(CompanionProfile.Leaning.CRUELTY);
            h.notice("honour_lost", Line.of("dynasty.notice.honour.down", 10), Line.of("dynasty.notice.blood.text", town.info().name(), Gossip.money(fine(h, id(town)))));
        }
    }

    // ---- what one can say to them

    static double value(Hero h, String of) {
        long fine = fine(h, town(h));
        return switch (of) {
            case "bed" -> fine > 0 && of(h.player()).bed == town(h) ? 1 : 0;
            case "payable" -> fine > 0 && h.isMade() && h.sheet().purse() >= fine ? 1 : 0;
            default -> fine >= Rap.BLOOD ? 1 : 0;
        };
    }

    /** Pence a merchant would give for the silver the player carries. */
    static long silver(Hero h) {
        long worth = 0;
        for (String item : SILVER) {
            worth += (long) h.count(item, 0) * Campaign.rules().loot().worth().get(item);
        }
        return Math.round(worth * PAWN);
    }

    static void names(Hero h, Map<String, String> m) {
        long fine = fine(h, town(h));
        int nights = Rap.nights(fine);
        m.put("fine", Gossip.money(fine));
        m.put("sentence", Line.of(nights == 1 ? "dynasty.crime.night" : "dynasty.crime.nights", nights).nested());
        m.put("silver", Gossip.money(silver(h)));
    }

    static void perform(Hero h, String verb) {
        int town = town(h);
        switch (verb) {
            case "pawn" -> {
                long pay = silver(h);
                SILVER.forEach(i -> {
                    int n = h.count(i, 0);
                    if (n > 0) {
                        h.count(i, n);
                    }
                });
                h.coin(pay);
                h.campaign().level().playSound(null, h.player(), DynastySounds.COIN, SoundSource.PLAYERS, 0.8F, 1);
            }
            case "fine" -> {
                long fine = fine(h, town);
                if (town >= 0 && fine > 0 && h.coin(-fine)) {
                    h.campaign().sim().apply(new StrategicCommand.Spend(new SettlementId(town), fine));
                    settle(h, town);
                }
            }
            case "pardon" -> settle(h, town);
            case "resist" -> resist(h, town);
            case "jail" -> {
                if (town >= 0) {
                    imprison(h, town, true);
                }
            }
            case "serve" -> {
                if (h.saga().rap().isLocked()) {
                    int nights = Rap.nights(fine(h, town));
                    Topics.tell(h.player(), new Topics.Scene("served"));
                    later(h, () -> {
                        Deeds.sleep(h, nights);
                        h.saga().rap().clear(town);
                        release(h);
                    });
                }
            }
            case "breakout" -> cell(h).ifPresent(c -> {
                h.saga().rap().add(town, Rap.ESCAPE, h.campaign().day());
                h.saga().rap().unlock();
                c.open(h.campaign().level(), true);
                h.notice("wanted", Line.of("dynasty.notice.breakout"), Line.of("dynasty.notice.breakout.text"));
            });
            default -> throw new IllegalArgumentException("The watch does not '" + verb + "'");
        }
    }

    /** Nothing is owed any more: what was stolen goes back, and so does what the guards were keeping. */
    private static void settle(Hero h, int town) {
        confiscate(h, town);
        h.saga().rap().clear(town);
        Trouble t = of(h.player());
        t.bed = -1;
        t.alarm = -1;
        t.fighting = -1;
        t.aloft = 0;
        t.asked = 0;
        if (h.saga().rap().isLocked()) {
            Topics.tell(h.player(), new Topics.Scene("freed"));
            later(h, () -> release(h));
        } else {
            giveBack(h);
        }
    }

    private static void confiscate(Hero h, int town) {
        long coins = 0;
        boolean any = false;
        for (Map.Entry<String, Integer> e : h.saga().rap().restore(town).entrySet()) {
            if (COINS.contains(e.getKey())) {
                coins += (long) e.getValue() * Campaign.rules().loot().worth().get(e.getKey());
            } else {
                // Never more than was taken: whatever else is of the same kind is theirs.
                int n = Math.min(e.getValue(), h.count(e.getKey(), 0));
                if (n > 0) {
                    h.count(e.getKey(), n);
                    any = true;
                }
            }
        }
        h.coin(-Math.min(coins, h.sheet().purse()));
        if (any) {
            h.notice("lost", Line.of("dynasty.notice.confiscated"), Line.NONE);
        }
    }

    // ---- the cell

    private static void later(Hero h, Runnable then) {
        Trouble t = of(h.player());
        t.next = then;
        t.at = now(h.player()) + DUSK;
    }

    /** Off to the nearest cell, once it is dark or at once. */
    private static void imprison(Hero h, int by, boolean gently) {
        Trouble t = of(h.player());
        t.fighting = -1;
        t.alarm = -1;
        t.asked = 0;
        Cell cell = Cell.near(h.campaign(), new SettlementId(by)).orElse(null);
        if (cell == null) {
            // A land without cells settles things on the spot.
            h.coin(-Math.min(h.sheet().purse(), fine(h, by)));
            settle(h, by);
            return;
        }
        Topics.tell(h.player(), new Topics.Scene("jail"));
        if (gently) {
            later(h, () -> lock(h, by, cell));
        } else {
            lock(h, by, cell);
        }
    }

    private static void lock(Hero h, int by, Cell cell) {
        ServerPlayer p = h.player();
        ServerLevel level = h.campaign().level();
        h.hush();
        p.closeContainer();
        p.stopRiding();
        confiscate(h, by);
        disarm(h, id(cell.plan()));
        h.company().disband();
        h.saga().rap().lock(by, id(cell.plan()));
        cell.prepare(level);
        Vec3 at = cell.inside();
        p.teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), cell.yaw(), 8, true);
        p.setHealth(p.getMaxHealth());
        h.notice("lost", Line.of("dynasty.notice.jailed", cell.plan().info().name()), Line.of("dynasty.notice.jailed.text"));
        h.sync();
        h.presence().autosave(true);
    }

    private static void disarm(Hero h, int cell) {
        var pack = h.player().getInventory();
        List<ItemStack> things = new ArrayList<>(Optional.ofNullable(h.player().getAttached(KEPT)).map(Kept::things).orElse(List.of()));
        for (int i = 0; i < pack.getContainerSize(); i++) {
            ItemStack s = pack.getItem(i);
            if (s.getItem() instanceof WeaponItem || s.getItem() instanceof ShieldItem) {
                things.add(pack.removeItemNoUpdate(i));
            }
        }
        if (!things.isEmpty()) {
            h.player().setAttached(KEPT, new Kept(cell, things));
        }
    }

    private static boolean giveBack(Hero h) {
        Kept k = h.player().removeAttached(KEPT);
        if (k != null) {
            k.things.forEach(s -> h.give(s.copy()));
        }
        return k != null;
    }

    private static void release(Hero h) {
        int from = h.saga().rap().cell();
        h.saga().rap().unlock();
        giveBack(h);
        if (from >= 0) {
            SettlementSite s = h.campaign().plan(new SettlementId(from)).info().site();
            BlockPos at = Footing.ground(h.campaign().level(), s.x() + 3, s.z() + 3);
            h.player().teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
        h.notice("done", Line.of("dynasty.notice.free"), Line.of("dynasty.notice.free.text"));
        h.sync();
        h.presence().autosave(true);
    }

    /**
     * Somebody wakes up after a defeat.
     *
     * @param h who
     * @return whether they wake up behind bars
     */
    static boolean captured(Hero h) {
        Trouble t = of(h.player());
        int by = h.saga().rap().isLocked() ? h.saga().rap().by() : t.fighting;
        if (by < 0) {
            return false;
        }
        imprison(h, by, false);
        return true;
    }

    /** Doors, and the box with a prisoner's things. */
    private static boolean use(ServerPlayer p, BlockPos pos) {
        BlockState s = p.level().getBlockState(pos);
        boolean door = s.is(Blocks.IRON_DOOR);
        if (!door && !(s.getBlock() instanceof Strongbox) || !(Heroes.of(p) instanceof Hero h) || !h.isMade()) {
            return false;
        }
        Cell cell = cell(h).orElseGet(() -> Optional.ofNullable(h.campaign().planAt(pos, 0)).flatMap(plan -> Cell.at(h.campaign(), plan.info().site().id(), pos)).orElse(null));
        if (cell == null || !cell.holds(pos)) {
            return false;
        }
        boolean locked = h.saga().rap().isLocked();
        if (door) {
            if (locked) {
                Talks.look(p, "cell", Vec3.atCenterOf(cell.door()), () -> { });
            } else {
                cell.open(p.level(), !p.level().getBlockState(cell.door()).getValue(DoorBlock.OPEN));
            }
        } else if (!locked && p.getAttached(KEPT) instanceof Kept k && k.cell == id(cell.plan())) {
            giveBack(h);
            p.level().setBlock(pos, s.setValue(Strongbox.OPEN, true), net.minecraft.world.level.block.Block.UPDATE_ALL);
            p.level().playSound(null, pos, DynastySounds.STRONGBOX, SoundSource.BLOCKS, 0.9F, 1);
            h.notice("done", Line.of("dynasty.notice.kept"), Line.NONE);
        }
        return true;
    }

    // ---- every tick

    static void tick(Hero h) {
        ServerPlayer p = h.player();
        Trouble t = of(p);
        if (p.containerMenu == p.inventoryMenu) {
            t.low = p.isCrouching();
        }
        if (t.next != null && now(p) >= t.at) {
            Runnable then = t.next;
            t.next = null;
            then.run();
        }
        if (h.talk() != null && t.guard != null && h.talk().who() == t.guard) {
            t.grace = now(p) + GRACE;
        }
        if (p.tickCount % 4 == 0) {
            Topics.Reach now = reach(h);
            if (!now.equals(t.reach)) {
                t.reach = now;
                Topics.tell(p, now);
            }
            purse(h);
        }
        if (p.tickCount % 20 == 0) {
            around(h, t);
        }
    }

    private static void around(Hero h, Trouble t) {
        ServerPlayer p = h.player();
        if (h.saga().rap().isLocked() && t.next == null && p.isAlive() && cell(h).filter(c -> c.holds(p.blockPosition())).isEmpty()) {
            // Carried off by something stronger than a lock.
            h.saga().rap().unlock();
        } else if (h.saga().rap().isLocked() && t.next == null && p.isAlive() && fine(h, h.saga().rap().by()) == 0) {
            // Paid or pardoned, but gone from the world before the door was opened.
            release(h);
        }
        if (p.isAlive() && (t.fighting >= 0 || t.alarm >= 0 && now(p) < t.until) && !h.saga().rap().isLocked()) {
            hunt(h, t, t.fighting >= 0 ? t.fighting : t.alarm);
        }
        if (t.fighting >= 0 && p.isAlive()) {
            SitePlan plan = h.campaign().plan(new SettlementId(t.fighting));
            double far = Math.hypot(p.getX() - plan.info().site().x(), p.getZ() - plan.info().site().z());
            t.calm = rouse(p, t.fighting) || immured(p) && now(p) - t.seenAt < WARM ? 0 : t.calm + 20;
            if (far > plan.reach() + BOUNDS || t.calm > QUIET) {
                t.fighting = -1;
                t.alarm = -1;
                t.asked = 0;
                h.notice("wanted", Line.of("dynasty.notice.away"), Line.of("dynasty.notice.away.text", plan.info().name(), Gossip.money(fine(h, id(plan)))));
            }
        }
        SitePlan here = h.campaign().planAt(p.blockPosition(), 6);
        if (here == null) {
            t.told = -1;
        } else if (t.told != id(here)) {
            t.told = id(here);
            if (fine(h, id(here)) > 0 && !h.saga().rap().isLocked()) {
                h.notice("wanted", Line.of("dynasty.notice.wanted", here.info().name()), Line.of("dynasty.notice.wanted.text", Gossip.money(fine(h, id(here)))));
            }
        }
    }

    /** Coins do not lie about in a pack, they go into the purse. */
    private static void purse(Hero h) {
        long pence = 0;
        for (String coin : COINS) {
            int n = h.count(coin, 0);
            if (n > 0) {
                h.count(coin, n);
                pence += (long) n * Campaign.rules().loot().worth().get(coin);
            }
        }
        if (pence > 0) {
            h.coin(pence);
            h.campaign().level().playSound(null, h.player(), DynastySounds.COIN, SoundSource.PLAYERS, 0.6F, 1.05F);
        }
    }

    /** What the player could put a hand on, and whether anybody would mind. */
    private static Topics.Reach reach(Hero h) {
        ServerPlayer p = h.player();
        if (!p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu || !(p.pick(p.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)) {
            return Topics.Reach.NOTHING;
        }
        BlockPos at = hit.getBlockPos();
        Cell cell = cell(h).orElse(null);
        if (cell != null) {
            return at.equals(cell.door()) || at.equals(cell.door().above()) ? new Topics.Reach("door", "", false) : Topics.Reach.NOTHING;
        }
        if (p.getAttached(KEPT) != null && p.level().getBlockState(at).getBlock() instanceof Strongbox) {
            return new Topics.Reach("box", "", false);
        }
        if (Beds.of(p.level(), at) instanceof Beds.Bed b) {
            return Beds.welcome(h, b) ? new Topics.Reach("bed", "", false)
                    : new Topics.Reach(b.inn() ? "inn" : "lodging", b.plan().info().name(), witness(p, neighbours(p, id(b.plan()), SIGHT, false)).isPresent());
        }
        Stores.Store s = Stores.of(p.level(), at);
        if (s == null) {
            return Topics.Reach.NOTHING;
        }
        return switch (s.owner()) {
            case NOBODY -> new Topics.Reach("search", "", false);
            case BAND -> new Topics.Reach("band", "", Bands.watched(p, s.hideout()));
            case TOWN -> Court.isMine(h, s.plan().info().site().id()) ? new Topics.Reach("search", "", false)
                    : new Topics.Reach("steal", s.plan().info().name(), witness(p, neighbours(p, id(s.plan()), SIGHT, false)).isPresent());
        };
    }
}
