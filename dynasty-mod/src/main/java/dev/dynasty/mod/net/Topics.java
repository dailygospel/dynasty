package dev.dynasty.mod.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** What {@link News} can be about. */
public final class Topics {
    /** Reads and writes the records. */
    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private Topics() {
    }

    /**
     * Who the player is and what they have; comes whenever any of it changed.
     *
     * @param saga their part in the campaign, as it is saved; one entry named {@code me}
     */
    public record Self(JsonElement saga) {
    }

    /**
     * The world as the player would know it.
     *
     * @param day day of the campaign
     * @param minute minute of the day
     * @param place name of the settlement or place one stands in; {@link Line#NONE} in the wilds
     * @param zone what kind of place it is: wild, village, town, castle, camp, vault
     * @param marks what the compass points at
     * @param names what the names in texts stand for
     * @param company health of the company, 0 to 100, by follower number; below 0 while knocked down
     * @param works work taken on
     */
    public record World(long day, int minute, Line place, String zone, List<Mark> marks, Map<String, String> names, Map<Integer, Integer> company,
                        List<Work> works) {
    }

    /**
     * Work taken on from a board.
     *
     * @param id contract
     * @param title what is to be done
     * @param text until when and for how much
     * @param ready whether only the pay is still to be fetched
     */
    public record Work(String id, Line title, Line text, boolean ready) {
    }

    /**
     * A place on compass and map.
     *
     * @param kind what is there: quest, side, work, village, town, castle
     * @param label what it is called
     * @param x block x
     * @param y block y
     * @param z block z
     */
    public record Mark(String kind, Line label, int x, int y, int z) {
    }

    /**
     * What changes on the map as days go by.
     *
     * @param parties lords on the road
     * @param owners ruling kingdom's name by settlement
     */
    public record Realm(List<Rider> parties, Map<Integer, String> owners) {
    }

    /**
     * A lord on the road.
     *
     * @param name who
     * @param soldiers how many ride along
     * @param x block x
     * @param z block z
     */
    public record Rider(String name, int soldiers, int x, int z) {
    }

    /**
     * Somebody says something and waits for an answer.
     *
     * @param who entity id of the speaker; -1 for a thing that is read or looked at
     * @param name name of the speaker
     * @param title who that is
     * @param text what they say
     * @param answers what can be answered
     */
    public record Say(int who, Line name, Line title, Line text, List<Answer> answers) {
    }

    /**
     * Something to answer.
     *
     * @param index position to send back
     * @param text the words
     * @param open whether it can be chosen
     * @param needs what it takes: a talent such as {@code presence 5}, or {@code coin 1500}; empty if nothing
     */
    public record Answer(int index, Line text, boolean open, String needs) {
    }

    /** The conversation is over. */
    public record Hush() {
    }

    /**
     * Something to celebrate or to know, shown at the edge of the screen.
     *
     * @param icon picture: quest, done, skill, level, perk, coin, spell, company, place, work, lost, hint
     * @param title headline
     * @param text more about it
     */
    public record Notice(String icon, Line title, Line text) {
    }

    /**
     * A counter to stand at.
     *
     * @param kind market, shop, hire or board
     * @param title who runs it
     * @param rows what lies on it
     */
    public record Counter(String kind, Line title, List<Row> rows) {
    }

    /**
     * One thing on a counter.
     *
     * @param id name to send back
     * @param title what it is
     * @param text more about it
     * @param stock how much there is; -1 if it does not run out
     * @param buy price for the player, in pence
     * @param sell what the player gets, in pence; 0 if it is not taken
     * @param trend price compared to the usual one, in per cent
     * @param open whether it can be had
     */
    public record Row(String id, Line title, Line text, int stock, long buy, long sell, int trend, boolean open) {
    }

    /**
     * Something for the eyes and ears of the player alone.
     *
     * @param name what: rest, dark, dawn, creation, defeat
     */
    public record Scene(String name) {
    }

    /**
     * Sends news.
     *
     * @param player to whom
     * @param news one of the records above
     */
    public static void tell(ServerPlayer player, Record news) {
        ServerPlayNetworking.send(player, new News(news.getClass().getSimpleName().toLowerCase(Locale.ROOT), GSON.toJson(news)));
    }
}
