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
     * @param leads what else could be done, the most important first
     */
    public record World(long day, int minute, Line place, String zone, List<Mark> marks, Map<String, String> names, Map<Integer, Integer> company,
                        List<Work> works, List<Lead> leads) {
    }

    /**
     * Something the player could do next.
     *
     * @param text what
     * @param how where to begin
     */
    public record Lead(Line text, Line how) {
    }

    /**
     * Work taken on from a board.
     *
     * @param id contract
     * @param title what is to be done
     * @param text what it is about, until when and for how much
     * @param step what to do next, and how much of it is left
     * @param ready whether only the pay is still to be fetched
     */
    public record Work(String id, Line title, Line text, Line step, boolean ready) {
    }

    /**
     * A place on compass and map.
     *
     * @param kind what is there: quest, side, work, battle, host, stash, horse, village, town, castle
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
     * @param armies hosts of crowns at war
     * @param wars crowns that are at war, by twos
     */
    public record Realm(List<Rider> parties, Map<Integer, String> owners, List<Army> armies, List<String> wars) {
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
     * A host of a crown.
     *
     * @param crown whose it is
     * @param arms whose colours it wears
     * @param against whom it is raised against
     * @param marshal who leads it
     * @param soldiers how many there are
     * @param stage gathering, marching, waiting, facing or homeward
     * @param side -1 if the player's own crown fights it, 1 if it is theirs, 0 otherwise
     * @param x block x
     * @param z block z
     * @param hours hours until it fights; -1 if nobody knows
     */
    public record Army(String crown, String arms, String against, String marshal, int soldiers, String stage, int side, int x, int z, int hours) {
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
     * @param needs what it takes, separated by commas: a talent such as {@code presence 5}, or {@code coin 1500}; empty if nothing
     * @param way how it tries to convince somebody: flattery, reason, threat, honesty; empty if it does not
     * @param odds chance of that, in per cent; 0 if it was tried in vain only lately
     */
    public record Answer(int index, Line text, boolean open, String needs, String way, int odds) {
    }

    /**
     * The player's place in the realm.
     *
     * @param rank what the world takes them for
     * @param crown kingdom they serve; empty if none
     * @param ruler who rules it
     * @param house the player's house; empty before they swore fealty
     * @param served days in that service
     * @param retainer pence a crown pays them per day while they are for hire
     * @param chest pence their land has brought in
     * @param fiefs land they hold
     * @param lords lords they have met, best friends first
     */
    public record Court(String rank, String crown, String ruler, String house, long served, long retainer, long chest, List<Fief> fiefs, List<Acquaintance> lords) {
    }

    /**
     * Land the player holds.
     *
     * @param name what it is called
     * @param kind what it is, as a text key
     * @param tax how it is taxed: light, standard, heavy
     * @param loyalty 0 to 100
     * @param prosperity 0 to 100
     */
    public record Fief(String name, String kind, String tax, int loyalty, int prosperity) {
    }

    /**
     * A lord the player has met.
     *
     * @param name who
     * @param house their house
     * @param crown whom they serve
     * @param opinion what they think of the player, -100 to 100
     * @param where where they are said to be
     * @param trait what they are like, as a text key after an at sign
     */
    public record Acquaintance(String name, String house, String crown, int opinion, Line where, String trait) {
    }

    /**
     * A battle the player takes part in.
     *
     * @param stage forming, fighting or over; empty if there is none any more
     * @param side which side is theirs, 0 or 1
     * @param hosts both sides
     * @param bands groups that take their orders
     * @param horn whether it begins when the player says so
     * @param hours hours of the campaign until it begins anyway; -1 if it waits for the player
     */
    public record Battle(String stage, int side, List<Host> hosts, List<Band> bands, boolean horn, int hours) {
        /** No battle. */
        public static final Battle NONE = new Battle("", 0, List.of(), List.of(), false, -1);
    }

    /**
     * One side of a battle.
     *
     * @param title whose it is
     * @param arms whose colours it wears
     * @param came everybody it brought
     * @param left those who still stand, reserves included
     * @param reserve those who wait behind the field
     * @param courage how far they are from running: 100 as long as they are as good as whole, 0 when they run
     */
    public record Host(String title, String arms, int came, int left, int reserve, int courage) {
    }

    /**
     * A group that takes the player's orders.
     *
     * @param name foot, bows, horse, leaders, or company and a number for the player's own people
     * @param count how many still stand
     * @param order follow, hold, charge or retreat
     * @param formation line, wall, loose or wedge
     * @param fire whether its archers shoot as they see fit
     * @param bows whether they are archers
     */
    public record Band(String name, int count, String order, String formation, boolean fire, boolean bows) {
    }

    /**
     * How a battle ended.
     *
     * @param won whether the player's side won
     * @param side which side was theirs
     * @param hosts both sides, as they left the field
     * @param felled enemies who fell by the player's own hand
     * @param ordered orders they gave
     * @param seconds how long it took
     * @param renown renown it brought
     * @param influence influence it brought
     * @param coin pence it brought
     */
    public record Aftermath(boolean won, int side, List<Host> hosts, int felled, int ordered, int seconds, int renown, int influence, long coin) {
    }

    /**
     * What the player could put a hand on just now.
     *
     * @param kind steal, band for an outlaw's things, search for things nobody would miss, bed for one the player may sleep in,
     *     inn for one that is not paid, lodging for anybody else's, door or box of a cell; empty for nothing
     * @param whose name of the place it belongs to; empty if none
     * @param seen whether somebody is watching who would mind
     */
    public record Reach(String kind, String whose, boolean seen) {
        /** Nothing at all. */
        public static final Reach NOTHING = new Reach("", "", false);
    }

    /** The conversation is over. */
    public record Hush() {
    }

    /**
     * Something to celebrate or to know, shown at the edge of the screen.
     *
     * @param icon picture: quest, done, skill, level, perk, coin, spell, company, place, work, lost, hint, crown,
     *     favour, slight, honour, honour_lost, wanted, influence, approve, disapprove, won, unmoved, battle, battle_foe
     * @param title headline
     * @param text more about it
     */
    public record Notice(String icon, Line title, Line text) {
    }

    /**
     * A counter to stand at.
     *
     * @param kind market, shop, forge, hire or board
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
     * @param name what: rest, dark, dawn, creation, defeat, jail, served, freed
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
