package dev.dynasty.mod;

import dev.dynasty.mod.band.BandCommands;
import dev.dynasty.mod.band.Bands;
import dev.dynasty.mod.band.Raid;
import dev.dynasty.mod.band.Rifts;
import dev.dynasty.mod.band.Thieves;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastyParticles;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.crime.Stores;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.Guise;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.people.Travellers;
import dev.dynasty.mod.people.WornGround;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.stage.Scenery;
import dev.dynasty.mod.vault.Stones;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.mod.vault.VaultDirector;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.Hosts;
import dev.dynasty.mod.war.Leaguer;
import dev.dynasty.mod.war.Theatre;
import dev.dynasty.mod.war.WarCommands;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.mod.worldgen.Cellars;
import dev.dynasty.mod.worldgen.Daylight;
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
        Horses.register();
        Guise.register();
        Combat.register();
        Magic.register();
        Heroes.register();
        Law.register();
        Stores.register();
        Cellars.register();
        Daylight.register();
        Townsfolk.register();
        Travellers.register();
        WornGround.register();
        Cast.register();
        Bands.register();
        Thieves.register();
        Worksites.register();
        Raid.register();
        Rifts.register();
        Scenery.register();
        DelveDirector.register();
        VaultDirector.register();
        Stones.register();
        BandCommands.register();
        Battles.register();
        Theatre.register();
        Hosts.register();
        Leaguer.register();
        WarCommands.register();
        Ledger.register();
    }

    /**
     * @param path name of something of ours
     * @return its id
     */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
