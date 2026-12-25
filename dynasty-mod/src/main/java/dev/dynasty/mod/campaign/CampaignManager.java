package dev.dynasty.mod.campaign;

import com.google.gson.JsonElement;
import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.worldgen.ContinentGenerator;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.persistence.PersistenceException;
import dev.dynasty.rpg.Sagas;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.terrain.Blueprints;
import dev.dynasty.terrain.LandModel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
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
    private static final int HOURS = 24;
    /** Minecraft's day begins at six in the morning. */
    private static final int DAWN = 6;
    private static volatile Campaign current;
    private static boolean recovered;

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
        return Optional.ofNullable(current).map(Campaign::sim);
    }

    /** @return the running campaign; null in worlds that are not campaigns */
    public static Campaign campaign() {
        return current;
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
        CampaignSaves saves = new CampaignSaves(store, content, version, List.of(Sagas.CODEC, LayoutCodec.INSTANCE));
        SimpleEventBus events = new SimpleEventBus();
        try {
            boolean resumed = store.exists();
            CampaignSaves.Loaded loaded = resumed ? saves.loadAll(events) : null;
            Simulation sim = resumed ? loaded.simulation() : Simulation.create(settings, content, events);
            Sagas sagas = resumed ? Sagas.read((JsonElement) loaded.extras().get(Sagas.CODEC.sectionId())) : new Sagas();
            int layout = resumed ? (Integer) loaded.extras().get(LayoutCodec.INSTANCE.sectionId()) : LandModel.LAYOUT;
            // The physical world must keep the shape it was generated with, whatever the realms do later.
            LiveLand.bind(new LandModel(sim.map(), sim.state(), Blueprints.load("ostrane"), layout));
            current = new Campaign(server, sim, saves, sagas, layout);
            recovered = resumed && !loaded.problems().isEmpty();
            if (recovered) {
                DynastyMod.LOG.warn("Recovered the campaign from the save before the last: {}", loaded.problems());
            }
            if (!resumed) {
                saves.write(snapshot(current));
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
            // Whoever falls loses coin and time, never the quest items in their pack.
            rules.set(GameRules.KEEP_INVENTORY, true, server);
            rules.set(GameRules.SHOW_DEATH_MESSAGES, false, server);
            rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
            // Wounds heal by DYNASTY's own pace, see Combatant.
            rules.set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
        }
    }

    /** The old server may still be winding down when the next world opens, and must not take the new campaign with it. */
    private static void stop(MinecraftServer server) {
        Campaign c = current;
        if (c != null && c.server() == server) {
            current = null;
            LiveLand.clear();
        }
    }

    /** @return whether the last save was damaged and the one before it had to be used; says so once */
    public static boolean tellRecovered() {
        boolean was = recovered;
        recovered = false;
        return was;
    }

    private static void save() {
        if (current == null) {
            return;
        }
        try {
            current.saves().write(snapshot(current));
        } catch (IOException e) {
            // The previous save is still intact, and the next autosave tries again.
            DynastyMod.LOG.error("Could not save the campaign", e);
        }
    }

    private static CampaignSaves.Snapshot snapshot(Campaign c) {
        return c.saves().snapshot(c.sim(), Map.of(Sagas.CODEC.sectionId(), c.sagas().write(), LayoutCodec.INSTANCE.sectionId(), c.layout()));
    }

    /** The realms live by the same sun as the player: whoever sleeps through a night finds that the world did not. */
    private static void tick(MinecraftServer server) {
        if (current != null && server.tickRateManager().runsNormally()) {
            long hour = server.overworld().getOverworldClockTime() / TICKS_PER_HOUR + DAWN;
            long behind = behind(hour, current.sim().clock().tick());
            if (behind > 0) {
                current.sim().advance(behind);
            }
        }
    }

    /**
     * How far the realms move on in one tick. Days that they missed are made up for one at a time, so that nobody notices. If
     * somebody has turned the sun back, the realms have lived through those days already, and only keep to the hour.
     *
     * @param hour hours since the first midnight, by the sun
     * @param tick hours since then that the realms have lived through
     * @return hours to go on, at most a day
     */
    static long behind(long hour, long tick) {
        return hour > tick ? Math.min(hour - tick, HOURS) : Math.floorMod(hour - tick, (long) HOURS);
    }
}
