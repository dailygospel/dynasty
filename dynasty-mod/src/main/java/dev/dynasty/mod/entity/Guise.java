package dev.dynasty.mod.entity;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.rpg.character.Appearance;
import dev.dynasty.rpg.character.Sheet;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** What a player's character looks like, known to everybody who can see them: the clothes of their past, and what the player chose. */
public final class Guise {
    private static final AttachmentType<String> WORN = AttachmentRegistry.create(DynastyMod.id("guise"),
            b -> b.syncWith(ByteBufCodecs.STRING_UTF8, AttachmentSyncPredicate.all()));

    private Guise() {
    }

    /** Makes the game aware of it. */
    public static void register() {
        DynastyMod.LOG.debug("Guises are kept as {}", WORN.identifier());
    }

    /**
     * @param past background of a character
     * @param look its {@link Appearance} as a number; odd ones are women
     * @return name of the look, as the client's wardrobe reads it
     */
    public static String of(String past, int look) {
        return "wanderer_" + past + "_" + look;
    }

    /**
     * @param who anybody
     * @return whether they wear the look of a woman
     */
    public static boolean isWoman(Entity who) {
        String look = worn(who);
        return !look.isEmpty() && (look.charAt(look.length() - 1) & 1) == 1;
    }

    /** Dresses a player as the character they made. */
    public static void wear(ServerPlayer player, Sheet sheet) {
        wear(player, of(sheet.background(), sheet.look()));
    }

    /**
     * Dresses a player.
     *
     * @param player who
     * @param look name of a look; empty for their own skin
     */
    public static void wear(ServerPlayer player, String look) {
        if (!look.equals(worn(player))) {
            player.setAttached(WORN, look);
        }
    }

    /**
     * @param who anybody
     * @return name of the look they wear; empty if they look like themselves
     */
    public static String worn(Entity who) {
        return who.getAttachedOrElse(WORN, "");
    }
}
