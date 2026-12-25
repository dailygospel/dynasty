package dev.dynasty.mod.gametest;

import dev.dynasty.combat.Grade;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Enchanted;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.magic.Spell;
import dev.dynasty.rpg.work.Enchantment;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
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
        for (Enchantment e : Campaign.rules().enchantments().values()) {
            if (e.place() == Enchantment.Place.WEAPON && (only.isEmpty() || List.of(only.split(",")).contains(e.id()))) {
                strike(context, e);
            }
        }
        Guide.leave(context);
    }

    /** Lays an enchantment on a sword, looks at it from the front, and strikes somebody with it. */
    private static void strike(ClientGameTestContext context, Enchantment e) {
        Guide.onServer(context, (s, p) -> {
            p.teleportTo(s.overworld(), field.x, GROUND, field.z, Set.of(), 0, 6, true);
            ItemStack sword = Make.set(new ItemStack(DynastyItems.get("arming_sword")), Grade.MASTERWORK);
            Enchanted.lay(sword, e.id(), 1.5, 1);
            p.setItemSlot(EquipmentSlot.MAINHAND, sword);
        });
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(25);
        shoot(context, e.id() + "-idle");
        Guide.onServer(context, (s, p) -> Magic.show(s.overworld(), new SpellFx(SpellFx.Kind.INSCRIBE, e.id(), p.getId(), p.position(), 1)));
        for (int i = 0; i < 4; i++) {
            context.waitTicks(9);
            shoot(context, e.id() + "-laid-" + i);
        }
        Guide.onServer(context, (s, p) -> {
            for (int i = 0; i < 2; i++) {
                HumanoidNpc n = DynastyEntities.person("brute").create(s.overworld(), EntitySpawnReason.COMMAND);
                n.snapTo(field.x + i * 2.2, GROUND, field.z + 2 + i * 1.4, 180, 0);
                n.setPersistenceRequired();
                n.setNoAi(true);
                s.overworld().addFreshEntity(n);
            }
        });
        context.waitTicks(20);
        for (CameraType camera : new CameraType[] {CameraType.THIRD_PERSON_BACK, CameraType.FIRST_PERSON}) {
            context.runOnClient(m -> m.options.setCameraType(camera));
            context.waitTicks(4);
            context.getInput().pressKey(o -> o.keyAttack);
            for (int i = 0; i < 7; i++) {
                context.waitTicks(2);
                shoot(context, e.id() + (camera == CameraType.FIRST_PERSON ? "-own-" : "-hit-") + i);
            }
            context.waitTicks(20);
        }
        Guide.onServer(context, (s, p) -> s.overworld().getEntitiesOfClass(Entity.class, new AABB(field, field).inflate(60), x -> x != p).forEach(Entity::discard));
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
