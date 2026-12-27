package dev.dynasty.mod.worldgen;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Shows light the way it is. Light is worked out a little after a block has changed, and Minecraft tells players about it only
 * at the edge of what they see. Whoever is sent a chunk between the two sees the new blocks in the old light, black where there was
 * rock, for as long as they stay. So whatever is built while land comes into view is followed by its light once that is done.
 */
public final class Daylight {
    private static final Set<Long> CHANGED = new HashSet<>();
    private static ServerLevel where;

    private Daylight() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(s -> send());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CHANGED.clear();
            where = null;
        });
    }

    /**
     * Blocks of a chunk have changed without giving or taking light beyond it.
     *
     * @param level level
     * @param chunk where
     */
    public static void follow(ServerLevel level, ChunkPos chunk) {
        if (where != level) {
            send();
            where = level;
        }
        CHANGED.add(chunk.pack());
    }

    /**
     * A block has changed, and maybe the light around it.
     *
     * @param level level
     * @param at where
     */
    public static void follow(ServerLevel level, BlockPos at) {
        follow(level, new BoundingBox(at));
    }

    /**
     * Something has been built, and maybe light falls out of it.
     *
     * @param level level
     * @param box what it fills
     */
    static void follow(ServerLevel level, BoundingBox box) {
        for (int x = (box.minX() >> 4) - 1; x <= (box.maxX() >> 4) + 1; x++) {
            for (int z = (box.minZ() >> 4) - 1; z <= (box.maxZ() >> 4) + 1; z++) {
                follow(level, new ChunkPos(x, z));
            }
        }
    }

    private static void send() {
        if (CHANGED.isEmpty()) {
            return;
        }
        ServerLevel level = where;
        var light = level.getChunkSource().getLightEngine();
        for (long k : List.copyOf(CHANGED)) {
            ChunkPos at = new ChunkPos(ChunkPos.getX(k), ChunkPos.getZ(k));
            light.waitForPendingTasks(at.x(), at.z()).thenRunAsync(() -> {
                var players = level.getChunkSource().chunkMap.getPlayers(at, false);
                if (!players.isEmpty() && level.getChunkSource().getChunkNow(at.x(), at.z()) != null) {
                    var packet = new ClientboundLightUpdatePacket(at, light, null, null);
                    players.forEach(p -> p.connection.send(packet));
                }
            }, level.getServer());
        }
        CHANGED.clear();
    }
}
