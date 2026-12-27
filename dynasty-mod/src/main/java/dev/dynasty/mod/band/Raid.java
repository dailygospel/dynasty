package dev.dynasty.mod.band;

import dev.dynasty.combat.Grade;
import dev.dynasty.combat.Role.Side;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.LeaveGoal;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.stage.Scenery;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Scenes;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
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
 * Somebody comes in waves: Red Hamo for his half of the harvest, or what climbs out of the ground once the bells have stopped.
 * It lasts as long as somebody is there to stand against it: if the player falls or runs, it is lost, and begins again when
 * the word is given again.
 */
public final class Raid {
    private static final int CHECK = 10;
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
    /** How far off those appear who come over open ground. */
    private static final double OPEN = 36;
    /** Ticks somebody who has yielded gets their breath back before they walk off. */
    private static final int BREATH = 80;

    private static Raid now;

    private record Step(Vec3 at, int tick) {
    }

    /**
     * One of those who come.
     *
     * @param role what they are
     * @param name what they are called; empty for one of many
     * @param tougher how much more they can take than others of their kind
     * @param woman whether somebody whose clothes do not say so is a woman
     */
    record Comer(String role, String name, double tougher, boolean woman) {
        Comer(String role) {
            this(role, "", 1);
        }

        Comer(String role, String name, double tougher) {
            this(role, name, tougher, false);
        }
    }

    /**
     * What is coming, and what it is about.
     *
     * @param id name of its lines in the language file
     * @param middle what they are after
     * @param reach how far from there it is still about it
     * @param site the settlement it happens to; null if they come out of the ground right there
     * @param waves who comes, one wave after the other
     * @param more who comes besides if somebody has brought friends
     * @param helpers who fights along
     * @param hue colour in which they rise out of the ground; empty if they walk
     * @param won what is done for everybody who stood against it, once it is over
     * @param lost what is done if nobody did
     * @param mercy whether whoever is beaten yields instead of dying
     * @param words what is said on the way, by the name of its line; null if that is in the language file under the name of what is coming
     */
    record Plan(String id, BlockPos middle, int reach, SitePlan site, List<List<Comer>> waves, List<String> more, List<Comer> helpers, String hue, Consumer<Hero> won, Runnable lost, boolean mercy,
                Function<String, Line> words) {
        Plan(String id, BlockPos middle, int reach, SitePlan site, List<List<Comer>> waves, List<String> more, int levies, String hue, Consumer<Hero> won, Runnable lost) {
            this(id, middle, reach, site, waves, more, java.util.Collections.nCopies(levies, new Comer("levy")), hue, won, lost, false, null);
        }
    }

    private static List<Comer> wave(String... roles) {
        return Stream.of(roles).map(Comer::new).toList();
    }

    private final Campaign c;
    private final ServerLevel level;
    private final Plan plan;
    private final BlockPos middle;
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

    private Raid(Campaign c, Plan plan) {
        this.c = c;
        this.level = c.level();
        this.plan = plan;
        this.middle = plan.middle;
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
     * The horn is blown, and Red Hamo comes.
     *
     * @param h who gave the word
     */
    public static void begin(Hero h) {
        if (now != null || h.value("quest:road") != 4) {
            return;
        }
        Campaign c = h.campaign();
        SitePlan site = c.plan(c.homeland().neighbour());
        start(c, new Plan("raid", green(c, site), site.reach(), site,
                List.of(wave("cutthroat", "thief", "cutthroat"), wave("cutthroat", "archer", "thief"), List.of(new Comer("hamo", "Red Hamo", 1), new Comer("archer"), new Comer("cutthroat"))),
                List.of("cutthroat", "archer"), 5, "", x -> {
                    boolean told = x.value("quest:road") == 4;
                    x.hear("hold:neighbour");
                    if (told) {
                        x.perform(Deed.parse("renown 4"));
                    }
                }, () -> lament("quest:road", 4, "raid")), h);
        now.horn(DynastySounds.HORN_CHARGE);
    }

    /**
     * The ground opens around the first village.
     *
     * @param h who gave the word
     */
    public static void rise(Hero h) {
        if (now != null || h.value("quest:thirteenth") != 2) {
            return;
        }
        Campaign c = h.campaign();
        SitePlan site = c.plan(c.homeland().home());
        start(c, new Plan("rising", green(c, site), site.reach(), site,
                List.of(wave("barrow_thrall", "ley_shade", "barrow_thrall"), wave("ash_sentinel", "barrow_bowman", "ley_shade", "barrow_thrall"),
                        List.of(new Comer("exarch", "The Emperor's Herald", 0.5), new Comer("ash_sentinel"), new Comer("ley_shade"))),
                List.of("ley_shade", "barrow_thrall"), 6, "star", x -> x.hear("hold:village"), () -> lament("quest:thirteenth", 2, "rising")), h);
        Magic.sound(c.level(), h.player().position(), DynastySounds.TOLL_FAR, 2);
    }

    /**
     * A fight out of one of the stories.
     *
     * @param c campaign
     * @param f which
     * @param middle where
     * @param h who gave the word or got there first
     */
    public static void begin(Campaign c, Scenes.Fight f, BlockPos middle, Hero h) {
        // Whoever walks beside the player already need not come a second time.
        List<Comer> beside = f.beside().stream().filter(x -> h.value("companion:" + x.role()) == 0).map(Raid::comer).toList();
        boolean begun = start(c, new Plan(f.id(), middle, 24, null, f.waves().stream().map(w -> w.who().stream().map(Raid::comer).toList()).toList(), f.more(), beside, f.hue(), x -> {
            x.hear(f.event());
            x.sync();
        }, () -> {
            Scenery.lost(c, f);
            for (Hero x : Heroes.all()) {
                if (x.isMade() && f.when().stream().allMatch(k -> k.holds(x))) {
                    x.notice("lost", said(x, f.id(), "lost", f.lost().title()), said(x, f.id(), "lost.text", f.lost().text()));
                }
            }
        }, f.mercy(), key -> words(h, f, key)), h);
        if (begun && f.hue().isEmpty()) {
            now.horn(DynastySounds.HORN_CHARGE);
        }
    }

    private static Comer comer(Scenes.Comer x) {
        return new Comer(x.role(), x.name(), x.tough(), x.woman());
    }

    private static Line said(Hero h, String fight, String key, String text) {
        return Line.fill("dynasty.fight." + fight + "." + key, text, h.names());
    }

    private static Line words(Hero h, Scenes.Fight f, String key) {
        String[] w = key.split("\\.");
        Scenes.Word x = w[0].equals("ready") ? f.ready() : w[0].equals("wave") ? f.waves().get(Integer.parseInt(w[1]) - 1).word() : null;
        return x == null ? Line.of("dynasty.notice.fight." + key) : said(h, f.id(), key, key.endsWith(".text") ? x.text() : x.title());
    }

    private static BlockPos green(Campaign c, SitePlan site) {
        SettlementSite s = site.info().site();
        return Footing.ground(c.level(), s.x() + 3, s.z() + 3);
    }

    private static void lament(String quest, int stage, String id) {
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.value(quest) == stage) {
                h.notice("lost", Line.of("dynasty.notice." + id + ".lost"), Line.of("dynasty.notice." + id + ".lost.text"));
            }
        }
    }

    /**
     * It begins.
     *
     * @param c campaign
     * @param plan what is coming
     * @param h who is there to meet it
     * @return whether it did; there is only ever one at a time
     */
    static boolean start(Campaign c, Plan plan, Hero h) {
        if (now != null) {
            return false;
        }
        now = new Raid(c, plan);
        for (int i = 0; i < plan.helpers.size(); i++) {
            Comer one = plan.helpers.get(i);
            double a = i * Math.PI * 2 / plan.helpers.size() + 0.4;
            HumanoidNpc npc = now.enter(one.role, h.player().blockPosition(), a, 3.5);
            if (npc != null) {
                if (one.name.isEmpty()) {
                    npc.setLook(now.level.getRandom().nextInt(1 << 16));
                } else {
                    npc.setName(one.name);
                    npc.setLook(one.woman, 2);
                    npc.toughen(one.tougher);
                }
                npc.give(new Purpose() {
                }, null);
                npc.setHomeTo(now.middle, 14);
                now.militia.add(npc);
            }
        }
        now.tell("hint", now.line("ready"), now.line("ready.text"));
        return true;
    }

    private Line line(String key) {
        return plan.words == null ? Line.of("dynasty.notice." + plan.id + "." + key) : plan.words.apply(key);
    }

    /** @return the outlaw nearest to anybody who fights them; empty while none is about */
    public static Optional<Vec3> foremost() {
        return now == null ? Optional.empty() : now.outlaws.stream().filter(LivingEntity::isAlive)
                .min(Comparator.comparingDouble(o -> now.level.players().stream().mapToDouble(p -> p.distanceToSqr(o)).min().orElse(0))).map(HumanoidNpc::position);
    }

    /**
     * @param id name of what is coming
     * @return whether that is what is going on just now
     */
    public static boolean is(String id) {
        return now != null && now.plan.id.equals(id);
    }

    /** @return which wave the village is facing, counted from 1; 0 if there is no raid */
    public static int wave() {
        return now == null ? 0 : now.wave;
    }

    private List<Hero> defenders() {
        List<Hero> out = new ArrayList<>();
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.player().isAlive() && !h.player().isSpectator() && Math.hypot(h.player().getX() - middle.getX(), h.player().getZ() - middle.getZ()) < plan.reach + 80) {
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
        if (outlaws.stream().anyMatch(Footing::isSwallowed)) {
            // Somebody has run so far that the land the outlaws stood on was put away. That is no victory.
            lose();
            return;
        }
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
        if (wave == plan.waves.size()) {
            win(defenders);
            return;
        }
        if (wave > 0 && pause == PAUSE) {
            horn(plan.hue.isEmpty() ? DynastySounds.HORN_RETREAT : DynastySounds.DROWNED);
            defenders.forEach(h -> h.player().heal(h.player().getMaxHealth() * BOUND));
            tell("hint", line("pause"), line(wave == plan.waves.size() - 1 ? "last" : "pause.text"));
        }
        pause -= CHECK;
        if (pause <= 0) {
            pause = PAUSE;
            come(defenders);
        }
    }

    // ---- the outlaws

    private void come(List<Hero> defenders) {
        List<Comer> who = new ArrayList<>(plan.waves.get(wave));
        int mates = defenders.size() - 1 + defenders.stream().mapToInt(h -> h.saga().company().people().size()).sum();
        for (int i = 0; !plan.more.isEmpty() && i < Math.min(4, mates / MATES); i++) {
            who.add(new Comer(plan.more.get(i % plan.more.size())));
        }
        // Never twice from the same side.
        BlockPos from = plan.site == null && !plan.hue.isEmpty() ? middle : edge(side + wave * Math.PI * 2 / plan.waves.size());
        wave++;
        for (int i = 0; i < who.size(); i++) {
            Comer one = who.get(i);
            HumanoidNpc npc = enter(one.role, from, i * Math.PI * 2 / who.size(), 4);
            if (npc == null) {
                continue;
            }
            if (!one.name.isEmpty()) {
                npc.setName(one.name);
                npc.setLook(one.woman, 2);
            } else {
                npc.setLook(level.getRandom().nextInt(1 << 16));
            }
            if (one.tougher != 1) {
                npc.toughen(one.tougher);
            }
            if (!plan.hue.isEmpty()) {
                Magic.show(level, new SpellFx(SpellFx.Kind.RISE, plan.hue, npc.getId(), npc.position(), (float) npc.role().size()));
                Magic.sound(level, npc.position(), DynastySounds.RISE, 1);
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
        horn(plan.hue.isEmpty() ? DynastySounds.HORN_SHORT : DynastySounds.TOLL_FAR);
        tell("order", line("wave." + wave), line("wave." + wave + ".text"));
    }

    /** Where the fields end, on dry ground as near to a direction as there is any. */
    private BlockPos edge(double direction) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        double d = plan.site == null ? OPEN : Math.min(FAR - 8, plan.reach + 14);
        for (int i = 0; i < 16; i++) {
            double off = (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * Math.PI / 8;
            BlockPos p = Footing.ground(level, (int) (middle.getX() + Math.cos(direction + off) * d), (int) (middle.getZ() + Math.sin(direction + off) * d));
            if (plan.site != null && plan.site.coverAt(p.getX(), p.getZ()) == Ground.BUILDING || !level.getFluidState(p).isEmpty() || !level.getFluidState(p.below()).isEmpty()) {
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
        /** Whoever comes against a player in a story is on the other side for as long as it lasts, whatever crown they serve. */
        @Override
        public Side side(HumanoidNpc who) {
            return who.role().side() == Side.CROWN ? Side.OUTLAW : who.role().side();
        }

        /** They have come for barley. Whoever does not raise a hand against them is let be. */
        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            return other instanceof HumanoidNpc npc && npc.role().side() == Side.CROWN && npc.role().weapon().type() == WeaponClass.UNARMED;
        }

        /** Among people who have agreed on it beforehand nobody dies of having lost. */
        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            if (!plan.mercy) {
                return false;
            }
            who.setHealth(1);
            who.setPermanentlyInvulnerable(true);
            who.setTarget(null);
            who.pose("yield", Rest.STAND);
            outlaws.remove(who);
            who.give(new Yielded(who.tickCount + BREATH), null);
            return true;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            if (who.role().id().equals("hamo")) {
                who.spawnAtLocation(level, Make.set(new ItemStack(DynastyItems.get("bearded_axe")), Grade.FINE));
                who.spawnAtLocation(level, new ItemStack(DynastyItems.STEEL, 2));
            }
        }
    }

    /** Beaten, and glad that it is over. */
    private record Yielded(int until) implements Purpose {
        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            return true;
        }

        @Override
        public Side side(HumanoidNpc who) {
            return Side.CROWN;
        }

        @Override
        public void tick(HumanoidNpc who) {
            var by = who.tickCount < until ? null : who.level().getNearestPlayer(who, FAR);
            if (by != null) {
                who.pose("", Rest.STAND);
                who.give(new Yielded(Integer.MAX_VALUE), new LeaveGoal(who, by));
            }
        }
    }

    // ---- how it ends

    private void win(List<Hero> defenders) {
        now = null;
        for (Hero h : defenders) {
            Magic.sound(level, h.player().position(), DynastySounds.VICTORY, 1);
            plan.won.accept(h);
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
        plan.lost.run();
    }
}
