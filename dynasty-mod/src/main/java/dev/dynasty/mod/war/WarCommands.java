package dev.dynasty.mod.war;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.strategy.war.Roster;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Commands for trying battles out: {@code /dynasty battle} and {@code /dynasty horn}. */
public final class WarCommands {
    /** Share of each kind in an army of all arms. */
    private static final Map<TroopKind, Double> ALL_ARMS = new EnumMap<>(Map.of(TroopKind.LEVY, 0.3, TroopKind.FOOTMAN, 0.24, TroopKind.GUARDSMAN, 0.08,
            TroopKind.BOWMAN, 0.18, TroopKind.MARKSMAN, 0.06, TroopKind.RIDER, 0.09, TroopKind.LANCER, 0.05));

    private static final GameContent CONTENT = GameContent.loadBundled();

    private WarCommands() {
    }

    /** Registers the commands. */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(Commands.literal("dynasty")
                .then(Commands.literal("battle").then(Commands.argument("size", IntegerArgument.integer(2, 300))
                        .executes(c -> battle(c.getSource(), IntegerArgument.getInteger(c, "size"), "ostrane", "vaelmark"))
                        .then(culture("ours").then(culture("theirs").executes(c -> battle(c.getSource(), IntegerArgument.getInteger(c, "size"),
                                StringArgument.getString(c, "ours"), StringArgument.getString(c, "theirs")))))))
                .then(Commands.literal("horn").executes(c -> mayTry(c.getSource()) && Battles.all().stream().filter(FieldBattle::sound).count() > 0 ? 1 : 0))));
    }

    /**
     * Campaigns are played without cheats, and still whoever plays alone may stage a battle to see how the game copes.
     * It pays nothing.
     *
     * @param source who asks
     * @return whether they may stage battles; tells them if not
     */
    private static boolean mayTry(CommandSourceStack source) {
        boolean may = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)
                || source.getEntity() instanceof ServerPlayer p && source.getServer().isSingleplayerOwner(p.nameAndId());
        if (!may) {
            source.sendFailure(Component.translatable("dynasty.command.not_yours"));
        }
        return may;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> culture(String name) {
        ServerOnlyCustomSuggestion known = (server, c, b) -> {
            cultures().filter(k -> k.startsWith(b.getRemainingLowerCase())).forEach(b::suggest);
            return b.buildFuture();
        };
        return Commands.argument(name, StringArgument.word()).suggests(known.toBrigadier());
    }

    /** What a people is called, as the campaign has it. */
    private static String title(String culture) {
        return CONTENT.culture(DynastyId.of(culture)).name();
    }

    private static Stream<String> cultures() {
        return Campaign.rules().troops().values().stream().map(t -> t.culture().substring("dynasty:".length())).distinct();
    }

    /**
     * An army of all arms.
     *
     * @param size how many people
     * @return who they are
     */
    public static Roster allArms(int size) {
        EnumMap<TroopKind, Integer> men = new EnumMap<>(TroopKind.class);
        int left = size;
        for (Map.Entry<TroopKind, Double> e : ALL_ARMS.entrySet()) {
            int n = (int) (e.getValue() * size);
            men.put(e.getKey(), n);
            left -= n;
        }
        men.merge(TroopKind.LEVY, left, Integer::sum);
        return new Roster(men);
    }

    private static int battle(CommandSourceStack source, int size, String ours, String theirs) {
        if (!mayTry(source)) {
            return 0;
        }
        List<String> known = cultures().toList();
        if (!known.contains(ours) || !known.contains(theirs)) {
            source.sendFailure(Component.translatable("dynasty.command.no_culture"));
            return 0;
        }
        var at = source.getPosition();
        double yaw = Math.toRadians(source.getRotation().y);
        BlockPos middle = Footing.ground(source.getLevel(), (int) (at.x - Math.sin(yaw) * 36), (int) (at.z + Math.cos(yaw) * 36));
        FieldBattle b = Battles.begin(source.getLevel(), -1, middle, -Math.sin(yaw), Math.cos(yaw),
                new Muster(title(ours), ours, ours, 8, 0.5, allArms(size), List.of()), new Muster(title(theirs), theirs, theirs, 8, 0.5, allArms(size), List.of()));
        if (source.getEntity() instanceof ServerPlayer p) {
            b.enter(p, 0, Set.of("foot", "bows", "horse"));
        }
        source.sendSuccess(() -> Component.translatable("dynasty.command.battle", size, size), true);
        return size;
    }
}
