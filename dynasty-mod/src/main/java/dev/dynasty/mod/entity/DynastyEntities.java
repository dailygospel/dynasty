package dev.dynasty.mod.entity;

import dev.dynasty.mod.DynastyMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** DYNASTY entity types. */
public final class DynastyEntities {
    /** Spike A humanoid. Summon with {@code /summon dynasty:wanderer}. */
    public static final EntityType<WandererNpc> WANDERER = register("wanderer",
            EntityType.Builder.<WandererNpc>of(WandererNpc::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(10));

    private DynastyEntities() {
    }

    /** Forces class init and registers attributes. */
    public static void register() {
        FabricDefaultAttributeRegistry.register(WANDERER, WandererNpc.createAttributes());
    }

    private static <T extends net.minecraft.world.entity.Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }
}
