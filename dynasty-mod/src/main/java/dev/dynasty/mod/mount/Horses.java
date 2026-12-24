package dev.dynasty.mod.mount;

import dev.dynasty.combat.mounted.Steed;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.Combat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** The kinds of horses there are. One entity type each, like people have one for every role. */
public final class Horses {
    /** Where a rider's feet hang, below the seat. */
    public static final float SEAT = 0.6F;
    private static final Map<String, EntityType<Warhorse>> KINDS = new LinkedHashMap<>();
    private static final Map<String, EntityType<Warhorse>> WILD = new LinkedHashMap<>();
    /** Kinds that roam the land. Destriers are bred by people, and nobody lets a packhorse go. */
    private static final List<String> FREE = List.of("rouncey", "courser");

    private Horses() {
    }

    /** Registers one type per kind of horse, and another for those of them that are wild. */
    public static void register() {
        for (Steed steed : Combat.content().steeds().values()) {
            float size = size(steed);
            KINDS.put(steed.id(), type(steed.id(), steed, size, MobCategory.MISC));
            if (FREE.contains(steed.id())) {
                EntityType<Warhorse> type = type("wild_" + steed.id(), steed, size, MobCategory.CREATURE);
                WILD.put(steed.id(), type);
                SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Wildness::grazes);
            }
        }
        Wildness.register();
    }

    private static EntityType<Warhorse> type(String name, Steed steed, float size, MobCategory category) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, DynastyMod.id(name));
        EntityType<Warhorse> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Warhorse>of((t, level) -> new Warhorse(t, level, steed), category).sized(1.3F * size, 1.6F * size).eyeHeight(1.7F * size).passengerAttachments(1.42F * size).clientTrackingRange(8).updateInterval(2).noLootTable().build(key));
        FabricDefaultAttributeRegistry.register(type, Warhorse.attributes(steed));
        return type;
    }

    static boolean isWild(EntityType<?> type) {
        return WILD.containsValue(type);
    }

    /** @return entity types of the horses that roam the land, by kind of horse */
    public static Map<String, EntityType<Warhorse>> wild() {
        return WILD;
    }

    /**
     * @param level level
     * @param kind kind of horse
     * @return a wild horse, not yet in the world
     */
    public static Warhorse wild(Level level, String kind) {
        return WILD.get(kind).create(level, EntitySpawnReason.EVENT);
    }

    /**
     * @param steed kind of horse
     * @return its size relative to a riding horse
     */
    public static float size(Steed steed) {
        return (float) (1 + (steed.weight() - 1) * 0.2);
    }

    /** @return entity types by kind of horse */
    public static Map<String, EntityType<Warhorse>> kinds() {
        return KINDS;
    }

    /**
     * @param level level
     * @param kind kind of horse
     * @return a new horse, not yet in the world
     */
    public static Warhorse create(Level level, String kind) {
        EntityType<Warhorse> t = KINDS.get(kind);
        if (t == null) {
            throw new IllegalArgumentException("No horse is a '" + kind + "'");
        }
        return t.create(level, EntitySpawnReason.EVENT);
    }
}
