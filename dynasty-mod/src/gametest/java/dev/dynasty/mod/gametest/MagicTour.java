package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.magic.Spell;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Casts every spell of the six disciplines through a real client, seen from behind the caster and through their eyes, and takes pictures from the
 * first gleam to the last ember. {@code -Dtour.scenes=ward,starfall} picks spells, {@code -Dtour.night=true} shows them in the dark.
 */
public final class MagicTour implements FabricClientGameTest {
    private static final double GROUND = 240;
    /** Ticks after the spell has left the hand at which a picture is taken. */
    private static final int[] MOMENTS = {1, 3, 4, 8, 14};
    /** Where the caster stands. */
    private static volatile Vec3 field;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("magic")) {
            Guide.finish(context);
            return;
        }
        context.getInput().resizeWindow(Guide.WIDTH, Guide.HEIGHT);
        Guide.begin(context, "Six Disciplines");
        context.runOnClient(m -> {
            m.options.renderDistance().set(8);
            m.gui.hud.toggle();
        });
        Guide.onServer(context, (s, p) -> {
            Guide.command(s, "time set " + (Boolean.getBoolean("tour.night") ? 18000 : 2500));
            Guide.command(s, "gamerule minecraft:spawn_mobs false");
            BlockPos middle = p.blockPosition();
            s.overworld().setChunkForced(middle.getX() >> 4, middle.getZ() >> 4, true);
            field = new Vec3(middle.getX() + 0.5, GROUND, middle.getZ() + 0.5);
            // A green high above the land, so that nothing stands in the way and nobody walks by.
            for (BlockPos b : BlockPos.betweenClosed(middle.getX() - 24, (int) GROUND - 1, middle.getZ() - 14, middle.getX() + 24, (int) GROUND - 1, middle.getZ() + 40)) {
                s.overworld().setBlockAndUpdate(b, Blocks.GRASS_BLOCK.defaultBlockState());
            }
            p.teleportTo(s.overworld(), field.x, GROUND, field.z, Set.of(), 0, 0, true);
            p.setGameMode(GameType.SURVIVAL);
            Hero hero = Heroes.of(p);
            for (Skill k : List.of(Skill.EVOCATION, Skill.RESTORATION, Skill.WARDING, Skill.ALTERATION, Skill.CONJURATION)) {
                hero.sheet().practise(k, 4000);
            }
            Campaign.rules().spells().keySet().forEach(hero.sheet()::learn);
            hero.sync();
        });
        context.waitTicks(80);
        String only = System.getProperty("tour.scenes", "");
        for (Spell spell : Campaign.rules().spells().values()) {
            if (only.isEmpty() || List.of(only.split(",")).contains(spell.id())) {
                cast(context, spell, false);
                cast(context, spell, true);
            }
        }
        context.runOnClient(m -> m.gui.hud.toggle());
        Guide.leave(context);
    }

    private static void cast(ClientGameTestContext context, Spell spell, boolean own) {
        Guide.onServer(context, (s, p) -> {
            Hero hero = Heroes.of(p);
            hero.sheet().arrange(0, spell.id());
            hero.saga().mana(hero.sheet().maxMana());
            hero.sync();
            float pitch = switch (spell.shape()) {
                case RUNE -> 24;
                case EARTH, STARFALL -> 14;
                default -> 4;
            };
            p.teleportTo(s.overworld(), field.x, GROUND, field.z, Set.of(), 0, pitch, true);
            for (int i = 0; i < 3; i++) {
                HumanoidNpc n = DynastyEntities.person(i == 1 ? "brute" : "cutthroat").create(s.overworld(), EntitySpawnReason.COMMAND);
                n.snapTo(field.x + (i - 1) * 2.4, GROUND, field.z + (spell.shape() == Spell.Shape.THRALL && i == 1 ? 4 : 8), 180, 0);
                n.setPersistenceRequired();
                n.setNoAi(true);
                s.overworld().addFreshEntity(n);
                if (spell.shape() == Spell.Shape.THRALL && i == 1) {
                    n.setNoAi(false);
                    n.hurtServer(s.overworld(), s.overworld().damageSources().generic(), 1000);
                }
            }
        });
        context.runOnClient(m -> m.options.setCameraType(own ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK));
        context.waitTicks(16);
        String name = spell.id() + (own ? "-own" : "");
        context.runOnClient(m -> OwnFight.cast(0, Magic.casting(spell.id())));
        int release = Magic.casting(spell.id()).release();
        context.waitTicks(Math.max(1, release - 3));
        shoot(context, name + "-0");
        context.waitTicks(3);
        for (int i = 0; i < MOMENTS.length; i++) {
            context.waitTicks(MOMENTS[i]);
            shoot(context, name + "-" + (i + 1));
        }
        if (spell.shape() == Spell.Shape.STARFALL) {
            for (int i = 6; i < 12; i++) {
                context.waitTicks(3);
                shoot(context, name + "-" + i);
            }
        }
        context.waitTicks(20);
        Guide.onServer(context, (s, p) -> s.overworld().getEntitiesOfClass(Entity.class, new AABB(field, field).inflate(60), e -> e != p).forEach(Entity::discard));
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("magic-" + name).withSize(Guide.WIDTH, Guide.HEIGHT));
    }
}
