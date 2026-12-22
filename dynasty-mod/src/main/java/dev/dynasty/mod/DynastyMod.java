package dev.dynasty.mod;

import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.worldgen.DynastyWorldgen;
import net.fabricmc.api.ModInitializer;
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
        DynastyEntities.register();
    }
}
