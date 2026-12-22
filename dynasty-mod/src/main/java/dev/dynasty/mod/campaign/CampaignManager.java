package dev.dynasty.mod.campaign;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.worldgen.ContinentGenerator;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.persistence.PersistenceException;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.terrain.Blueprints;
import dev.dynasty.terrain.LandModel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Owns the campaign of the running server. Loaded before the first chunk is asked for and saved together with the world,
 * in {@code <world>/dynasty}, so that the two never drift apart.
 */
public final class CampaignManager {
    /** Game ticks in one strategic hour. */
    private static final int TICKS_PER_HOUR = 1000;
    private static volatile Campaign current;

    /** What runs while a world is open. */
    private static final class Campaign {
        final MinecraftServer server;
        final Simulation sim;
        final CampaignSaves saves;
        int elapsed;

        Campaign(MinecraftServer server, Simulation sim, CampaignSaves saves) {
            this.server = server;
            this.sim = sim;
            this.saves = saves;
        }
    }

    private CampaignManager() {
    }

    /** Hooks into the server lifecycle. */
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(CampaignManager::start);
        ServerLifecycleEvents.SERVER_STARTED.register(CampaignManager::quietVanilla);
        ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> save());
        ServerTickEvents.END_SERVER_TICK.register(CampaignManager::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(CampaignManager::stop);
    }

    /** @return the running campaign's simulation; empty in worlds that are not campaigns */
    public static Optional<Simulation> simulation() {
        return Optional.ofNullable(current).map(c -> c.sim);
    }

    private static void start(MinecraftServer server) {
        Optional<ContinentGenerator> generator = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).stream()
                .map(LevelStem::generator).filter(ContinentGenerator.class::isInstance).map(ContinentGenerator.class::cast)
                .findFirst();
        if (generator.isEmpty()) {
            return;
        }
        long begin = System.nanoTime();
        CampaignSettings settings = generator.get().choices().withSeed(server.getWorldGenSettings().options().seed());
        GameContent content = GameContent.loadBundled();
        CampaignStore store = new CampaignStore(server.getWorldPath(LevelResource.ROOT).resolve("dynasty"));
        String version = FabricLoader.getInstance().getModContainer(DynastyMod.MOD_ID).orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
        CampaignSaves saves = new CampaignSaves(store, content, version);
        SimpleEventBus events = new SimpleEventBus();
        try {
            boolean resumed = store.exists();
            Simulation sim = resumed ? saves.load(events) : Simulation.create(settings, content, events);
            // The physical world must keep the shape it was generated with, whatever the realms do later.
            LiveLand.bind(new LandModel(sim.map(), sim.state(), Blueprints.load("ostrane")));
            current = new Campaign(server, sim, saves);
            if (!resumed) {
                saves.write(saves.snapshot(sim));
            }
            DynastyMod.LOG.info("{} campaign {} in {} ms", resumed ? "Resumed" : "Created", settings, (System.nanoTime() - begin) / 1_000_000);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read or write the campaign", e);
        } catch (PersistenceException e) {
            throw new IllegalStateException("Could not load the campaign: " + e.getMessage(), e);
        }
    }

    /** The overworld's own wanderers have no place in this one; DYNASTY fields its own from M8 on. */
    private static void quietVanilla(MinecraftServer server) {
        if (current != null) {
            GameRules rules = server.getGameRules();
            rules.set(GameRules.SPAWN_PATROLS, false, server);
            rules.set(GameRules.SPAWN_WANDERING_TRADERS, false, server);
            rules.set(GameRules.SPAWN_PHANTOMS, false, server);
            rules.set(GameRules.SPAWN_WARDENS, false, server);
            rules.set(GameRules.RAIDS, false, server);
            // Wounds heal by DYNASTY's own pace, see Combatant.
            rules.set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
        }
    }

    /** The old server may still be winding down when the next world opens, and must not take the new campaign with it. */
    private static void stop(MinecraftServer server) {
        Campaign c = current;
        if (c != null && c.server == server) {
            current = null;
            LiveLand.clear();
        }
    }

    private static void save() {
        if (current == null) {
            return;
        }
        try {
            current.saves.write(current.saves.snapshot(current.sim));
        } catch (IOException e) {
            // The previous save is still intact, and the next autosave tries again.
            DynastyMod.LOG.error("Could not save the campaign", e);
        }
    }

    private static void tick(MinecraftServer server) {
        if (current != null && server.tickRateManager().runsNormally() && ++current.elapsed >= TICKS_PER_HOUR) {
            current.elapsed = 0;
            current.sim.advance(1);
        }
    }
}
