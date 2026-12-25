package dev.dynasty.mod.gametest;

import com.mojang.authlib.GameProfile;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.Direction;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** A real player on the test server with nobody at the keyboard. Stands still, or fights with the habits of a player. */
public final class Swordsman {
    /** How somebody plays. */
    enum Habit { SKILLED, HAMMERING }

    private static final double WALK = 0.2;

    public final ServerPlayer player;
    private final SplittableRandom random;
    private Vec3 slide = Vec3.ZERO;
    private int slideFor;
    private int seen;
    private boolean awake;
    private int guardFor;
    private int wait;
    private int hold;
    private int clock;

    public Swordsman(ServerLevel level, Vec3 at, String weapon, String shield, long seed) {
        random = new SplittableRandom(seed);
        GameProfile profile = new GameProfile(UUID.randomUUID(), "swordsman");
        player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(at.x, at.y, at.z, 0, 0);
        player.setOnGround(true);
        if (weapon != null) {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get(weapon)));
        }
        if (shield != null) {
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(DynastyItems.get(shield)));
        }
        player.getInventory().setItem(8, new ItemStack(DynastyItems.ARROW, 64));
    }

    Fighter fighter() {
        return Combat.of(player).fighter();
    }

    /** Leaves the server. */
    public void leave() {
        player.level().getServer().getPlayerList().remove(player);
    }

    /** Fights whoever of these is nearest, for one tick. */
    void fight(List<? extends LivingEntity> foes, Habit habit) {
        LivingEntity foe = foes.stream().filter(LivingEntity::isAlive).min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (foe == null || !player.isAlive()) {
            return;
        }
        double dx = foe.getX() - player.getX();
        double dz = foe.getZ() - player.getZ();
        double d = Math.max(0.01, Math.hypot(dx, dz));
        Fighter me = fighter();
        if (me.act() != Act.STAGGER && me.act() != Act.REEL) {
            double lift = me.loadout().weapon().type() == WeaponClass.BOW ? d * d * 0.0037 : 0;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(foe.getEyeY() - 0.4 + lift - player.getEyeY(), d));
            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setXRot(pitch);
        }
        double forward = me.loadout().weapon().type() == WeaponClass.BOW ? shoot(me, d)
                : habit == Habit.SKILLED ? duel(me, Combat.of(foe).fighter(), d) : hammer(me, d);
        walk(me, dx / d, dz / d, forward, habit == Habit.SKILLED ? 0.3 : 0, forward > 0 && d > 4);
    }

    /** Steps where the client would. The server only ever hears of positions. */
    private void walk(Fighter me, double fx, double fz, double forward, double left, boolean run) {
        if (me.act() == Act.DODGE && me.actTick() <= 1 && slideFor <= 0) {
            Direction to = me.dodging();
            slide = new Vec3(fx * to.forward() + fz * to.left(), 0, fz * to.forward() - fx * to.left()).scale(Fighter.DODGE_DISTANCE / 7);
            slideFor = 7;
        } else if (me.act() == Act.STRIKE && me.actTick() == me.move().activeStart()) {
            slide = new Vec3(fx, 0, fz).scale(me.move().lunge() / 3);
            slideFor = 3;
        }
        double n = Math.max(1, Math.hypot(forward, left));
        double v = WALK * me.pace() * (run ? 1.3 : 1) / n;
        Vec3 step = new Vec3((fx * forward + fz * left) * v, 0, (fz * forward - fx * left) * v);
        if (slideFor-- > 0) {
            step = step.add(slide);
        }
        player.move(MoverType.SELF, step);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private double hammer(Fighter me, double d) {
        clock++;
        if (clock % 3 == 0 && d < 3.5) {
            me.press(d > 1.9 ? Direction.FORWARD : random.nextBoolean() ? Direction.LEFT : Direction.NONE);
        } else if (clock % 3 == 1) {
            me.release();
        }
        return d > 1.5 ? 1 : 0;
    }

    /** A quarter of a second to react, one attack in six missed altogether; blocks light blows, dodges heavy ones, answers. */
    private double duel(Fighter me, Fighter foe, double d) {
        if (hold-- <= 0) {
            me.release();
        }
        wait--;
        if (foe.loadout().weapon().type() == WeaponClass.BOW) {
            // Runs the archer down, shield up while the bow is bent.
            if (foe.act() == Act.DRAW && foe.actTick() > 12) {
                // And until the arrow has arrived.
                guardFor = 8;
            }
            me.guard(guardFor-- > 0 && d > 2.2);
            if (d < 2.3 && wait <= 0 && me.act() != Act.STRIKE && me.stamina() > 25) {
                me.press(Direction.FORWARD);
                wait = 10;
            }
            return d > 1.6 ? 1 : 0;
        }
        boolean threat = foe.isWindingUp() && d < 3.6;
        if (!threat) {
            seen = 0;
        } else {
            if (seen++ == 0) {
                awake = random.nextInt(6) != 0;
            }
            if (awake && seen > 5 + random.nextInt(2)) {
                if (!foe.move().heavy()) {
                    guardFor = 13;
                } else if (foe.move().activeStart() - foe.actTick() <= 2 && !foe.isHolding() && me.act() != Act.DODGE) {
                    me.dodge(random.nextBoolean() ? Direction.LEFT : Direction.RIGHT);
                }
            }
        }
        me.guard(guardFor-- > 0);
        boolean open = foe.act() == Act.REEL || foe.act() == Act.STAGGER
                || foe.act() == Act.STRIKE && foe.actTick() >= foe.move().activeEnd();
        if (d < 2.2 && !threat && me.act() != Act.STRIKE && me.stamina() > 35 && wait <= 0
                && (open || foe.act() != Act.GUARD && random.nextInt(14) == 0)) {
            me.guard(false);
            me.press(random.nextBoolean() ? Direction.LEFT : Direction.NONE);
            wait = open ? 6 : 16;
            hold = foe.act() == Act.REEL && foe.actTick() < 12 ? Fighter.HOLD + 3 : 0;
        }
        return me.stamina() < 30 ? -1 : d > 1.9 ? 1 : d < 1.4 ? -0.5 : 0;
    }

    private double shoot(Fighter me, double d) {
        if (me.act() == Act.READY) {
            me.press(Direction.NONE);
        } else if (me.act() == Act.DRAW && (me.actTick() > Fighter.FULL_DRAW + 1 || d < 3 && me.actTick() > 9)) {
            me.release();
        }
        if (d < 2.6 && me.stamina() > 50 && random.nextInt(8) == 0) {
            me.dodge(Direction.BACK);
        }
        return d < 9 ? -1 : 0;
    }
}
