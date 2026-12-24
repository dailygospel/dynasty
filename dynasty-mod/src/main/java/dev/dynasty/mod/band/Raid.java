package dev.dynasty.mod.band;

import dev.dynasty.combat.Grade;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.Role.Side;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.LeaveGoal;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Red Hamo comes for his half of the harvest, in three waves. It lasts as long as somebody is there to stand against it:
 * if the player falls or runs, the outlaws take what they can carry and will be back when the horn is blown again.
 */
public final class Raid {
    private static final double STAGE = 4;
    private static final int CHECK = 10;
    /** Who comes with each wave. */
    private static final List<List<String>> WAVES = List.of(List.of("cutthroat", "thief", "cutthroat"), List.of("cutthroat", "archer", "thief"),
            List.of("hamo", "archer", "cutthroat"));
    private static final int MILITIA = 5;
    /** Share of their health the villagers bind up for a defender before the next wave. */
    private static final float BOUND = 0.5F;
    /** One more outlaw a wave for so many who fight beside the players. */
    private static final int MATES = 2;
    private static final int FIRST_PAUSE = 160;
    private static final int PAUSE = 260;
    /** Ticks without anybody to fight until the outlaws have won. */
    private static final int DESERTED = 200;
    /** Ticks in which somebody has to have got somewhere. */
    private static final int STUCK = 240;
    /** Ticks without a scratch on any outlaw until those who came are taken for unable to get at anybody. */
    private static final int QUIET = 1200;
    private static final double FAR = 72;

    private static Raid now;

    private record Step(Vec3 at, int tick) {
    }

    private final Campaign c;
    private final ServerLevel level;
    private final BlockPos middle;
    private final int reach;
    private final double side;
    private final List<HumanoidNpc> outlaws = new ArrayList<>();
    private final List<HumanoidNpc> militia = new ArrayList<>();
    private final Map<HumanoidNpc, Step> steps = new HashMap<>();
    private int wave;
    private int pause = FIRST_PAUSE;
    private int deserted;
    private int clock;
    private float strength;
    private int struck;

    private Raid(Campaign c) {
        this.c = c;
        this.level = c.level();
        SettlementSite s = c.sim().map().site(c.homeland().neighbour());
        this.middle = Footing.ground(level, s.x() + 3, s.z() + 3);
        this.reach = c.plan(s.id()).reach();
        this.side = level.getRandom().nextDouble() * Math.PI * 2;
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Raid::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> now = null);
    }

    private static void tick(MinecraftServer server) {
        if (now == null || !server.tickRateManager().runsNormally()) {
            return;
        }
        if (CampaignManager.campaign() != now.c) {
            now = null;
        } else if (++now.clock % CHECK == 0) {
            now.look();
        }
    }

    /**
     * The horn is blown.
     *
     * @param h who gave the word
     */
    public static void begin(Hero h) {
        if (now != null || h.value("quest:road") != STAGE) {
            return;
        }
        now = new Raid(h.campaign());
        now.horn(DynastySounds.HORN_CHARGE);
        for (int i = 0; i < MILITIA; i++) {
            double a = i * Math.PI * 2 / MILITIA + 0.4;
            HumanoidNpc npc = now.enter("levy", h.player().blockPosition(), a, 3.5);
            if (npc != null) {
                npc.setLook(now.level.getRandom().nextInt(1 << 16));
                npc.give(new Purpose() {
                }, null);
                npc.setHomeTo(now.middle, 14);
                now.militia.add(npc);
            }
        }
        now.tell("hint", Line.of("dynasty.notice.raid.ready"), Line.of("dynasty.notice.raid.ready.text"));
    }

    /** @return the outlaw nearest to anybody who fights them; empty while none is about */
    public static Optional<Vec3> foremost() {
        return now == null ? Optional.empty() : now.outlaws.stream().filter(LivingEntity::isAlive)
                .min(Comparator.comparingDouble(o -> now.level.players().stream().mapToDouble(p -> p.distanceToSqr(o)).min().orElse(0))).map(HumanoidNpc::position);
    }

    /** @return which wave the village is facing, counted from 1; 0 if there is no raid */
    public static int wave() {
        return now == null ? 0 : now.wave;
    }

    private List<Hero> defenders() {
        List<Hero> out = new ArrayList<>();
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.player().isAlive() && !h.player().isSpectator() && Math.hypot(h.player().getX() - middle.getX(), h.player().getZ() - middle.getZ()) < reach + 80) {
                out.add(h);
            }
        }
        return out;
    }

    private void tell(String icon, Line title, Line text) {
        defenders().forEach(h -> h.notice(icon, title, text));
    }

    private void horn(SoundEvent s) {
        Magic.sound(level, Vec3.atCenterOf(middle).add(0, 6, 0), s, 4);
    }

    private void look() {
        List<Hero> defenders = defenders();
        outlaws.removeIf(o -> !o.isAlive() || o.isRemoved());
        militia.removeIf(o -> !o.isAlive() || o.isRemoved());
        deserted = defenders.isEmpty() ? deserted + CHECK : 0;
        boolean fallen = false;
        for (Hero h : Heroes.all()) {
            fallen |= h.player().isDeadOrDying();
        }
        if (defenders.isEmpty() && (fallen || deserted >= DESERTED)) {
            lose();
            return;
        }
        if (defenders.isEmpty()) {
            return;
        }
        if (!outlaws.isEmpty()) {
            float health = (float) outlaws.stream().mapToDouble(LivingEntity::getHealth).sum();
            if (health != strength) {
                strength = health;
                struck = clock;
            }
            boolean quiet = clock - struck > QUIET;
            outlaws.forEach(o -> press(o, defenders, quiet));
            if (quiet) {
                struck = clock;
            }
            return;
        }
        if (wave == WAVES.size()) {
            win(defenders);
            return;
        }
        if (wave > 0 && pause == PAUSE) {
            horn(DynastySounds.HORN_RETREAT);
            defenders.forEach(h -> h.player().heal(h.player().getMaxHealth() * BOUND));
            tell("hint", Line.of("dynasty.notice.raid.pause"), Line.of(wave == WAVES.size() - 1 ? "dynasty.notice.raid.last" : "dynasty.notice.raid.pause.text"));
        }
        pause -= CHECK;
        if (pause <= 0) {
            pause = PAUSE;
            come(defenders);
        }
    }

    // ---- the outlaws

    private void come(List<Hero> defenders) {
        List<String> who = new ArrayList<>(WAVES.get(wave));
        int mates = defenders.size() - 1 + defenders.stream().mapToInt(h -> h.saga().company().people().size()).sum();
        for (int i = 0; i < Math.min(4, mates / MATES); i++) {
            who.add(i % 2 == 0 ? "cutthroat" : "archer");
        }
        // Never twice from the same side.
        BlockPos from = edge(side + wave * Math.PI * 2 / WAVES.size());
        wave++;
        for (int i = 0; i < who.size(); i++) {
            HumanoidNpc npc = enter(who.get(i), from, i * Math.PI * 2 / who.size(), 4);
            if (npc == null) {
                continue;
            }
            if (who.get(i).equals("hamo")) {
                npc.setName("Red Hamo");
            } else {
                npc.setLook(level.getRandom().nextInt(1 << 16));
            }
            npc.give(new Raider(), null);
            npc.setHomeTo(middle, 16);
            var sight = npc.getAttribute(Attributes.FOLLOW_RANGE);
            if (sight != null) {
                sight.setBaseValue(FAR);
            }
            outlaws.add(npc);
            press(npc, defenders, false);
        }
        horn(DynastySounds.HORN_SHORT);
        tell("order", Line.of("dynasty.notice.raid.wave." + wave), Line.of("dynasty.notice.raid.wave." + wave + ".text"));
    }

    /** Where the fields end, on dry ground as near to a direction as there is any. */
    private BlockPos edge(double direction) {
        SitePlan plan = c.plan(c.homeland().neighbour());
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        double d = Math.min(FAR - 8, reach + 14);
        for (int i = 0; i < 16; i++) {
            double off = (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * Math.PI / 8;
            BlockPos p = Footing.ground(level, (int) (middle.getX() + Math.cos(direction + off) * d), (int) (middle.getZ() + Math.sin(direction + off) * d));
            Ground g = plan.coverAt(p.getX(), p.getZ());
            if (g == Ground.BUILDING || !level.getFluidState(p).isEmpty() || !level.getFluidState(p.below()).isEmpty()) {
                continue;
            }
            double cost = Math.abs(off) * 6 + Math.abs(p.getY() - middle.getY()) + (Footing.unseen(level, Vec3.atBottomCenterOf(p)) ? 0 : 8);
            if (cost < least) {
                least = cost;
                best = p;
            }
        }
        return best == null ? middle : best;
    }

    private HumanoidNpc enter(String role, BlockPos around, double angle, double apart) {
        for (int tries = 0; tries < 14; tries++) {
            double a = angle + tries * 0.7;
            double d = apart + tries * 0.4;
            BlockPos p = Footing.ground(level, (int) Math.round(around.getX() + Math.cos(a) * d), (int) Math.round(around.getZ() + Math.sin(a) * d));
            HumanoidNpc npc = Cast.stand(c, role, "", Vec3.atBottomCenterOf(p),
                    (float) Math.toDegrees(Math.atan2(-(middle.getX() - p.getX()), middle.getZ() - p.getZ())));
            if (Math.abs(p.getY() - around.getY()) < 7 && level.getFluidState(p).isEmpty() && level.noCollision(npc)) {
                level.addFreshEntity(npc);
                return npc;
            }
            npc.discard();
        }
        return null;
    }

    /**
     * Sends an outlaw at whoever is nearest, and helps along whoever has lost the way.
     *
     * @param quiet whether nobody has been fighting for so long that even somebody close by and in plain sight must be out of reach
     */
    private void press(HumanoidNpc o, List<Hero> defenders, boolean quiet) {
        LivingEntity foe = o.getTarget();
        if (foe == null || !foe.isAlive()) {
            List<LivingEntity> all = new ArrayList<>(militia);
            defenders.forEach(h -> all.add(h.player()));
            all.stream().filter(e -> e.isAlive() && o.isEnemy(e)).min(Comparator.comparingDouble(o::distanceToSqr)).ifPresent(o::setTarget);
        }
        Step last = steps.get(o);
        if (!quiet && (last == null || last.at.distanceTo(o.position()) > 3)) {
            steps.put(o, new Step(o.position(), clock));
            return;
        }
        int waited = quiet ? 0 : clock - last.tick;
        LivingEntity near = defenders.stream().map(Hero::player).min(Comparator.comparingDouble(o::distanceToSqr)).orElseThrow();
        if (!quiet && (waited < STUCK || near.distanceTo(o) < 12 && near.hasLineOfSight(o) || waited < STUCK * 3 && !Footing.unseen(level, o.position()))) {
            return;
        }
        for (int i = 0; i < 16; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2;
            BlockPos p = Footing.ground(level, (int) (near.getX() + Math.cos(a) * 24), (int) (near.getZ() + Math.sin(a) * 24));
            Vec3 at = Vec3.atBottomCenterOf(p);
            if (level.getFluidState(p).isEmpty() && Footing.unseen(level, at) && Math.abs(p.getY() - near.getY()) < 8 && level.noCollision(o, o.getBoundingBox().move(at.subtract(o.position())))) {
                o.teleportTo(at.x, at.y, at.z);
                steps.put(o, new Step(at, clock));
                return;
            }
        }
    }

    private final class Raider implements Purpose {
        /** They have come for barley. Whoever does not raise a hand against them is let be. */
        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            return other instanceof HumanoidNpc npc && npc.role().side() == Side.CROWN && npc.role().weapon().type() == WeaponClass.UNARMED;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            if (who.role().id().equals("hamo")) {
                who.spawnAtLocation(level, Make.set(new ItemStack(DynastyItems.get("bearded_axe")), Grade.FINE));
                who.spawnAtLocation(level, new ItemStack(DynastyItems.STEEL, 2));
            }
        }
    }

    // ---- how it ends

    private void win(List<Hero> defenders) {
        now = null;
        for (Hero h : defenders) {
            Magic.sound(level, h.player().position(), DynastySounds.VICTORY, 1);
            boolean told = h.value("quest:road") == STAGE;
            h.hear("hold:neighbour");
            if (told) {
                h.perform(Deed.parse("renown 4"));
            }
        }
        home(defenders.getFirst());
    }

    private void home(Hero from) {
        militia.forEach(m -> m.give(Purpose.NONE, new LeaveGoal(m, from.player())));
    }

    private void lose() {
        now = null;
        outlaws.forEach(HumanoidNpc::discard);
        militia.forEach(HumanoidNpc::discard);
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.value("quest:road") == STAGE) {
                h.notice("lost", Line.of("dynasty.notice.raid.lost"), Line.of("dynasty.notice.raid.lost.text"));
            }
        }
    }
}
