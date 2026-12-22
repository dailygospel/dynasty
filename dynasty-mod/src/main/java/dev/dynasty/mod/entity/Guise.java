package dev.dynasty.mod.entity;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.rpg.character.Sheet;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** What a player's character looks like, known to everybody who can see them: the clothes of their past. */
public final class Guise {
    /** Pasts in the order of the looks in {@code tools/art/townsfolk.py}; every one dresses a man and a woman. */
    private static final List<String> PASTS = List.of("squire", "hedge_mage", "huntsman", "foundling", "sellsword", "pedlar");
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
     * @param look number of its appearance; odd ones are women
     * @return name of the look; empty if there is none for this past
     */
    public static String of(String past, int look) {
        int n = PASTS.indexOf(past);
        return n < 0 ? "" : "wanderer_" + (2 * n + (look & 1));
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
