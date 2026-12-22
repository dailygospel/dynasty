package dev.dynasty.mod;

import dev.dynasty.mod.band.BandCommands;
import dev.dynasty.mod.band.Bands;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastyParticles;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.worldgen.DynastyWorldgen;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common (logical server + client) entrypoint. */
public final class DynastyMod implements ModInitializer {
    /** Mod id / namespace. */
    public static final String MOD_ID = "dynasty";
    /** Shared logger. */
    public static final Logger LOG = LoggerFactory.getLogger("DYNASTY");

    @Override
    public void onInitialize() {
        LOG.info("DYNASTY initialising");
        DynastyBlocks.register();
        DynastyWorldgen.register();
        CampaignManager.register();
        DynastySounds.register();
        DynastyParticles.register();
        DynastyItems.register();
        DynastyEntities.register();
        Combat.register();
        Bands.register();
        BandCommands.register();
    }

    /**
     * @param path name of something of ours
     * @return its id
     */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
