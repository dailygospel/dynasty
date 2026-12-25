package dev.dynasty.mod.entity;

import dev.dynasty.combat.Role;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.magic.SpellBolt;
import dev.dynasty.mod.magic.SpellSign;
import dev.dynasty.mod.magic.SpiritWolf;
import dev.dynasty.mod.mount.Horses;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;

/** DYNASTY entity types. There is one per {@linkplain Role role}; summon them with {@code /summon dynasty:cutthroat}. */
public final class DynastyEntities {
    /** Up to this size somebody is merely tall, and gets through a door, which is two blocks high and, open, a little more than three quarters wide; whoever is larger is a giant. */
    private static final double GIANT = 1.2;
    private static final float DOOR = 1.95F;
    private static final float DOORWAY = 0.6F;
    private static final Map<String, EntityType<HumanoidNpc>> PEOPLE = new LinkedHashMap<>();
    /** An arrow in flight. */
    public static final EntityType<DynastyArrow> ARROW = register("hunting_arrow",
            EntityType.Builder.<DynastyArrow>of(DynastyArrow::new, MobCategory.MISC).sized(0.4F, 0.4F).eyeHeight(0.13F).clientTrackingRange(5)
                    .updateInterval(10).noLootTable());

    /** A spell in flight. */
    public static final EntityType<SpellBolt> BOLT = register("spell_bolt",
            EntityType.Builder.<SpellBolt>of(SpellBolt::new, MobCategory.MISC).sized(0.3F, 0.3F).clientTrackingRange(8).updateInterval(1).noSave().noSummon().noLootTable());
    /** A sign that a spell has written on the ground. */
    public static final EntityType<SpellSign> SIGN = register("spell_sign",
            EntityType.Builder.<SpellSign>of(SpellSign::new, MobCategory.MISC).sized(0.5F, 0.1F).clientTrackingRange(6).updateInterval(20).noSave().noSummon().noLootTable());
    /** A wolf that is not quite there. */
    public static final EntityType<SpiritWolf> SPIRIT_WOLF = register("spirit_wolf",
            EntityType.Builder.<SpiritWolf>of(SpiritWolf::new, MobCategory.MISC).sized(0.6F, 0.85F).eyeHeight(0.68F).clientTrackingRange(8).noSave().noLootTable());
    /** Something a story left lying there. */
    public static final EntityType<Keepsake> KEEPSAKE = register("keepsake",
            EntityType.Builder.<Keepsake>of(Keepsake::new, MobCategory.MISC).sized(0.7F, 0.7F).clientTrackingRange(6).updateInterval(2).noSave().noSummon().noLootTable());
    /** What a host puts up where it stays: standards, tents, racks. */
    public static final EntityType<Baggage> BAGGAGE = register("baggage",
            EntityType.Builder.<Baggage>of(Baggage::new, MobCategory.MISC).sized(1, 1).clientTrackingRange(10).updateInterval(20).noSave().noSummon().noLootTable());

    /** What a host builds before somebody else's walls. */
    public static final EntityType<SiegeEngine> SIEGE_ENGINE = register("siege_engine",
            EntityType.Builder.<SiegeEngine>of(SiegeEngine::new, MobCategory.MISC).sized(1, 1).clientTrackingRange(12).updateInterval(2).noSave().noSummon().noLootTable());

    private DynastyEntities() {
    }

    /** Registers one type per role. */
    public static void register() {
        FabricDefaultAttributeRegistry.register(SPIRIT_WOLF, SpiritWolf.attributes());
        for (Role role : Combat.content().roles().values()) {
            float size = (float) role.size();
            float tall = size < GIANT ? Math.min(DOOR, 1.9F * size) : 1.9F * size;
            float wide = size < GIANT ? Math.min(DOORWAY, 0.6F * size) : 0.6F * size;
            EntityType<HumanoidNpc> type = register(role.id(), EntityType.Builder.<HumanoidNpc>of((t, level) -> new HumanoidNpc(t, level, role),
                    MobCategory.MISC).sized(wide, tall).eyeHeight(1.68F * size).vehicleAttachment(new Vec3(0, Horses.SEAT * size, 0)).clientTrackingRange(8).updateInterval(2).noLootTable());
            FabricDefaultAttributeRegistry.register(type, HumanoidNpc.attributes(role));
            PEOPLE.put(role.id(), type);
        }
    }

    /** @return entity types by role */
    public static Map<String, EntityType<HumanoidNpc>> people() {
        return PEOPLE;
    }

    /**
     * @param role name of a role
     * @return its entity type
     * @throws IllegalArgumentException if there is none
     */
    public static EntityType<HumanoidNpc> person(String role) {
        EntityType<HumanoidNpc> t = PEOPLE.get(role);
        if (t == null) {
            throw new IllegalArgumentException("Nobody is a '" + role + "'");
        }
        return t;
    }

    private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, DynastyMod.id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }
}
