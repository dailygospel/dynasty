package dev.dynasty.mod.campaign;

import dev.dynasty.content.Culture;
import dev.dynasty.content.Good;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.Saga;
import dev.dynasty.rpg.Sagas;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.terrain.Homeland;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.people.Folk;
import dev.dynasty.terrain.people.Resident;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Everything about the campaign that is being played. Server thread only. */
public final class Campaign {
    /** Minutes of a day. */
    public static final int MINUTES = 1440;
    /** Minute of the day at which honest people go to bed. */
    public static final int DUSK = 1230;
    /** Minute of the day at which they are up again. */
    public static final int DAWN = 330;
    private static final RpgContent RULES = RpgContent.loadBundled();
    /** Under this name the world itself keeps what stories changed in it. */
    private static final String WORLD = "*world";
    private static final int DAY = 24000;

    private final MinecraftServer server;
    private final Simulation sim;
    private final CampaignSaves saves;
    private final Sagas sagas;
    private final int layout;
    private final Map<SettlementId, List<Resident>> folk = new HashMap<>();

    Campaign(MinecraftServer server, Simulation sim, CampaignSaves saves, Sagas sagas, int layout) {
        this.server = server;
        this.sim = sim;
        this.saves = saves;
        this.sagas = sagas;
        this.layout = layout;
    }

    /** @return rules and texts of the role-playing side */
    public static RpgContent rules() {
        return RULES;
    }

    /** @return the server it runs on */
    public MinecraftServer server() {
        return server;
    }

    /** @return where it takes place */
    public ServerLevel level() {
        return server.overworld();
    }

    /** @return realms, markets and armies */
    public Simulation sim() {
        return sim;
    }

    /** @return the land and what stands on it */
    public LandModel land() {
        return LiveLand.model();
    }

    /** @return edition of the settlement plans this world is built by */
    int layout() {
        return layout;
    }

    /** @return where the story begins */
    public Homeland homeland() {
        return land().homeland();
    }

    CampaignSaves saves() {
        return saves;
    }

    Sagas sagas() {
        return sagas;
    }

    /**
     * @param player a player
     * @return their part in it
     */
    public Saga saga(ServerPlayer player) {
        return sagas.of(server.isSingleplayerOwner(player.nameAndId()) ? "owner" : player.getUUID().toString());
    }

    /** @return what stories have changed in the world, for everybody */
    public Set<String> marks() {
        return sagas.of(WORLD).flags();
    }

    /** @return hideouts whose masters still have a part to play; their people keep the peace at first, so that nobody can be sent to clear them */
    public Set<Integer> told() {
        Set<Integer> out = new HashSet<>();
        if (!marks().contains("rook_dead")) {
            out.add(homeland().camp());
        }
        if (!marks().contains("vane_dead")) {
            out.add(homeland().den());
        }
        return out;
    }

    /**
     * @param plan a settlement
     * @return everybody who lives there
     */
    public List<Resident> folk(SitePlan plan) {
        return folk.computeIfAbsent(plan.info().site().id(), id -> {
            Culture culture = sim.content().culture(plan.info().culture());
            return Folk.of(plan, culture, (x, z) -> LiveLand.chunk(x >> 4, z >> 4).ground(LiveLand.column(x, z)),
                    new RandomStreams(sim.map().settings().seed()));
        });
    }

    /** @return days since the campaign began, counted at midnight */
    public long day() {
        return (level().getOverworldClockTime() + DAY / 4) / DAY;
    }

    /** @return minute of the day, 0 to 1439 */
    public int minute() {
        return (int) (Math.floorMod(level().getOverworldClockTime() + DAY / 4, (long) DAY) * MINUTES / DAY);
    }

    /** @return whether honest people are in bed */
    public boolean isNight() {
        int m = minute();
        return m >= DUSK || m < DAWN;
    }

    /**
     * @param id a settlement
     * @return its state
     */
    public Settlement settlement(SettlementId id) {
        return sim.state().settlements().get(id);
    }

    /**
     * @param id a settlement
     * @return its layout
     */
    public SitePlan plan(SettlementId id) {
        return land().plans().stream().filter(p -> p.info().site().id().equals(id)).findFirst().orElseThrow();
    }

    /**
     * @param at a place
     * @param slack blocks beyond the last house that still count
     * @return the settlement there; null in the wilds
     */
    public SitePlan planAt(BlockPos at, int slack) {
        SitePlan best = null;
        double near = Double.MAX_VALUE;
        for (SitePlan p : land().plans()) {
            double d = Math.hypot(p.info().site().x() - at.getX(), p.info().site().z() - at.getZ());
            if (!p.info().ruined() && d < p.reach() + slack && d < near) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    /** @return the goods merchants deal in, in the order they are shown */
    public List<Good> goods() {
        return RULES.goods().keySet().stream().map(path -> sim.content().good(DynastyId.parse("dynasty:" + path)).orElseThrow()).toList();
    }
}
