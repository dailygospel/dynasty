package dev.dynasty.mod;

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
        dev.dynasty.mod.worldgen.DynastyWorldgen.register();
        dev.dynasty.mod.entity.DynastyEntities.register();
    }
}
