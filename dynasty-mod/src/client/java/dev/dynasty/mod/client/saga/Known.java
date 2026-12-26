package dev.dynasty.mod.client.saga;

import com.google.gson.JsonParseException;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.holding.HoldingScreen;
import dev.dynasty.mod.client.holding.Siting;
import dev.dynasty.mod.client.hud.BattleHud;
import dev.dynasty.mod.client.hud.Curtain;
import dev.dynasty.mod.client.hud.Notices;
import dev.dynasty.mod.client.hud.Wheel;
import dev.dynasty.mod.client.screen.CounterScreen;
import dev.dynasty.mod.client.screen.CreationScreen;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.net.News;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.mod.saga.ManaState;
import dev.dynasty.rpg.Saga;
import dev.dynasty.rpg.Sagas;
import dev.dynasty.rpg.character.Sheet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** The latest news from the server. Nothing here is ever changed by the client itself; it can only make a {@link Wish}. */
public final class Known {
    private static final Topics.World NOWHERE = new Topics.World(0, 0, dev.dynasty.mod.net.Line.NONE, "wild", "", List.of(), Map.of(), Map.of(), List.of(), List.of());

    private static Saga saga = new Saga();
    private static Topics.World world = NOWHERE;
    private static Topics.Realm realm = new Topics.Realm(List.of(), Map.of(), List.of(), List.of());
    private static Topics.@Nullable Court court;
    private static final Topics.Crowns NOBODY = new Topics.Crowns(-1, false, 0, List.of());
    private static Topics.Crowns crowns = NOBODY;
    private static Topics.Throne throne = Topics.Throne.NONE;
    private static Topics.Reach reach = Topics.Reach.NOTHING;
    private static Topics.Battle battle = Topics.Battle.NONE;
    private static float mana;
    private static float mostMana = 1;
    private static List<String> free = List.of();
    private static boolean unmade;

    private Known() {
    }

    /** Registers receivers. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(News.TYPE, (n, context) -> hear(context.client(), n));
        ClientPlayNetworking.registerGlobalReceiver(ManaState.TYPE, (m, context) -> {
            mana = m.now();
            mostMana = Math.max(1, m.most());
            free = m.free();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> forget());
    }

    private static void forget() {
        saga = new Saga();
        world = NOWHERE;
        realm = new Topics.Realm(List.of(), Map.of(), List.of(), List.of());
        court = null;
        crowns = NOBODY;
        throne = Topics.Throne.NONE;
        battle = Topics.Battle.NONE;
        reach = Topics.Reach.NOTHING;
        mana = 0;
        free = List.of();
        unmade = false;
        Notices.clear();
        BattleHud.clear();
        Wheel.clear();
        Curtain.clear();
        Siting.clear();
    }

    private static void hear(Minecraft client, News n) {
        try {
            switch (n.topic()) {
                case "self" -> saga = Sagas.single(read(n, Topics.Self.class).saga());
                case "world" -> world = read(n, Topics.World.class);
                case "realm" -> realm = read(n, Topics.Realm.class);
                case "court" -> court = read(n, Topics.Court.class);
                case "crowns" -> crowns = read(n, Topics.Crowns.class);
                case "throne" -> throne = read(n, Topics.Throne.class);
                case "battle" -> battle = read(n, Topics.Battle.class);
                case "aftermath" -> BattleHud.show(read(n, Topics.Aftermath.class));
                case "notice" -> Notices.add(read(n, Topics.Notice.class));
                case "say" -> TalkScreen.show(client, read(n, Topics.Say.class));
                case "hush" -> TalkScreen.end(client);
                case "counter" -> CounterScreen.show(client, read(n, Topics.Counter.class));
                case "holding" -> HoldingScreen.show(client, read(n, Topics.Holding.class));
                case "draft" -> Siting.hear(read(n, Topics.Draft.class));
                case "verdict" -> Siting.hear(read(n, Topics.Verdict.class));
                case "reach" -> reach = read(n, Topics.Reach.class);
                case "scene" -> scene(client, read(n, Topics.Scene.class).name());
                default -> DynastyMod.LOG.warn("Unknown news: {}", n.topic());
            }
        } catch (JsonParseException e) {
            DynastyMod.LOG.error("Could not read news about {}", n.topic(), e);
        }
    }

    private static <T> T read(News n, Class<T> type) {
        return Topics.GSON.fromJson(n.body(), type);
    }

    private static void scene(Minecraft client, String name) {
        if (name.equals("creation")) {
            unmade = true;
            CreationScreen.open(client);
        } else {
            if (name.equals("begin")) {
                unmade = false;
            }
            Curtain.scene(name);
        }
    }

    /**
     * Asks the server for something.
     *
     * @param kind what
     * @param what name of the thing concerned
     * @param count how many, or which
     */
    public static void wish(Wish.Kind kind, String what, int count) {
        ClientPlayNetworking.send(new Wish(kind, what, count));
    }

    /** @return what the player could put a hand on just now */
    public static Topics.Reach reach() {
        return reach;
    }

    /** @return the player's part in the campaign */
    public static Saga saga() {
        return saga;
    }

    /** @return the player's character, once made */
    public static Optional<Sheet> sheet() {
        return saga.sheet();
    }

    /** @return whether the character still has to be made */
    public static boolean isUnmade() {
        return unmade;
    }

    /** @return the world around the player */
    public static Topics.World world() {
        return world;
    }

    /** @return who travels and who rules */
    public static Topics.Realm realm() {
        return realm;
    }

    /** @return the player's place in the realm; null before anything is known */
    public static Topics.@Nullable Court court() {
        return court;
    }

    /** @return how the crowns get on */
    public static Topics.Crowns crowns() {
        return crowns;
    }

    /** @return the player's own crown; {@link Topics.Throne#NONE} if they wear none */
    public static Topics.Throne throne() {
        return throne;
    }

    /** @return the battle the player takes part in; {@link Topics.Battle#NONE} if none */
    public static Topics.Battle battle() {
        return battle;
    }

    /** @return mana left */
    public static float mana() {
        return mana;
    }

    /**
     * @param spell spell id
     * @return whether it would cost nothing right now
     */
    public static boolean isFree(String spell) {
        return free.contains(spell);
    }

    /** @return share of all mana that is left */
    public static float manaShare() {
        return Math.clamp(mana / mostMana, 0, 1);
    }
}
