package dev.dynasty.mod.band;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.Delve;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Commands for trying things out: {@code /dynasty kit}, {@code band}, {@code hideout}, {@code vault}, {@code tell} and {@code learn}. */
public final class BandCommands {
    private BandCommands() {
    }

    /** Registers the commands. */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(Commands.literal("dynasty")
                .then(cheat("kit").executes(c -> {
                    kit(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(cheat("band").then(Commands.argument("size", IntegerArgument.integer(1, 20)).executes(c ->
                        band(c.getSource(), IntegerArgument.getInteger(c, "size")))))
                .then(cheat("hideout").executes(c -> hideout(c.getSource())))
                .then(cheat("vault").executes(c -> {
                    var step = LiveLand.model().vault().spot("step");
                    c.getSource().getPlayerOrException().teleportTo(step.x() + 0.5, step.y(), step.z() + 0.5);
                    return 1;
                }))
                .then(delves())
                .then(cheat("tell").then(Commands.argument("deed", StringArgument.greedyString()).executes(c -> {
                    Hero hero = Heroes.of(c.getSource().getPlayerOrException());
                    if (hero == null || !hero.isMade()) {
                        c.getSource().sendFailure(Component.translatable("dynasty.command.no_campaign"));
                        return 0;
                    }
                    hero.perform(Deed.parse(StringArgument.getString(c, "deed")));
                    return 1;
                })))
                .then(cheat("learn").then(Commands.argument("skill", StringArgument.word())
                        .then(Commands.argument("uses", IntegerArgument.integer(1, 5000)).executes(c -> {
                            Hero hero = Heroes.of(c.getSource().getPlayerOrException());
                            hero.practise(Skill.valueOf(StringArgument.getString(c, "skill").toUpperCase(Locale.ROOT)), IntegerArgument.getInteger(c, "uses"));
                            return 1;
                        }))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
    }

    /** One word for every kind of place under the land; it leads to the nearest. */
    private static LiteralArgumentBuilder<CommandSourceStack> delves() {
        LiteralArgumentBuilder<CommandSourceStack> all = cheat("delve");
        for (String kind : Campaign.rules().depths().keySet()) {
            all.then(Commands.literal(kind).executes(c -> {
                var at = c.getSource().getPosition();
                Optional<Delve> to = LiveLand.model().delves().stream().filter(d -> d.kind().equals(kind)).min(Comparator.comparingDouble(d -> Math.hypot(d.x() - at.x, d.z() - at.z)));
                to.ifPresent(d -> teleport(c.getSource(), d.step().x(), d.step().y(), d.step().z()));
                return to.isPresent() ? 1 : 0;
            }));
        }
        return all;
    }

    private static void teleport(CommandSourceStack source, int x, int y, int z) {
        if (source.getEntity() instanceof ServerPlayer p) {
            p.teleportTo(x + 0.5, y, z + 0.5);
        }
    }

    private static int band(CommandSourceStack source, int size) {
        ServerLevel level = source.getLevel();
        var at = source.getPosition();
        double yaw = Math.toRadians(source.getRotation().y);
        BlockPos middle = Footing.ground(level, (int) (at.x - Math.sin(yaw) * 14), (int) (at.z + Math.cos(yaw) * 14));
        int n = Bands.spawn(level, middle, size, 5, Purpose.NONE).size();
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
