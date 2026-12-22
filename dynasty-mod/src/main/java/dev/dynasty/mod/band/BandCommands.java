package dev.dynasty.mod.band;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import java.util.Comparator;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** What a wanderer starts with, and commands for trying out fights: {@code /dynasty kit}, {@code band}, {@code hideout}. */
public final class BandCommands {
    private static final AttachmentType<Boolean> EQUIPPED = AttachmentRegistry.create(DynastyMod.id("equipped"),
            b -> b.persistent(com.mojang.serialization.Codec.BOOL).copyOnDeath());

    private BandCommands() {
    }

    /** Registers commands and the starting kit. */
    public static void register() {
        ServerPlayerEvents.JOIN.register(player -> {
            if (CampaignManager.simulation().isPresent() && !player.hasAttached(EQUIPPED)) {
                player.setAttached(EQUIPPED, true);
                kit(player);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(Commands.literal("dynasty")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("kit").executes(c -> {
                    kit(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("band").then(Commands.argument("size", IntegerArgument.integer(1, 20)).executes(c ->
                        band(c.getSource(), IntegerArgument.getInteger(c, "size")))))
                .then(Commands.literal("hideout").executes(c -> hideout(c.getSource())))));
    }

    private static int band(CommandSourceStack source, int size) {
        ServerLevel level = source.getLevel();
        var at = source.getPosition();
        double yaw = Math.toRadians(source.getRotation().y);
        BlockPos middle = Bands.ground(level, (int) (at.x - Math.sin(yaw) * 14), (int) (at.z + Math.cos(yaw) * 14));
        int n = Bands.spawn(level, middle, size, 5, -1).size();
        source.sendSuccess(() -> Component.translatable("dynasty.command.band", n), true);
        return n;
    }

    private static int hideout(CommandSourceStack source) {
        if (CampaignManager.simulation().isEmpty()) {
            source.sendFailure(Component.translatable("dynasty.command.no_campaign"));
            return 0;
        }
        var at = source.getPosition();
        return LiveLand.model().map().pointsOfInterest().stream().filter(p -> p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT)
                .min(Comparator.comparingDouble(p -> Math.hypot(p.x() - at.x, p.z() - at.z))).map(p -> {
                    source.sendSuccess(() -> Component.translatable("dynasty.command.hideout", p.name(), p.x(), p.z()), false);
                    return 1;
                }).orElse(0);
    }

    private static void kit(ServerPlayer player) {
        give(player, 0, new ItemStack(DynastyItems.get("arming_sword")));
        give(player, 1, new ItemStack(DynastyItems.get("greatsword")));
        give(player, 2, new ItemStack(DynastyItems.get("hunting_bow")));
        give(player, 3, new ItemStack(DynastyItems.ARROW, 32));
        ItemStack shield = new ItemStack(DynastyItems.get("round_shield"));
        if (player.getOffhandItem().isEmpty()) {
            player.setItemSlot(EquipmentSlot.OFFHAND, shield);
        } else {
            player.getInventory().add(shield);
        }
    }

    private static void give(ServerPlayer player, int slot, ItemStack stack) {
        if (player.getInventory().getItem(slot).isEmpty()) {
            player.getInventory().setItem(slot, stack);
        } else {
            player.getInventory().add(stack);
        }
    }
}
