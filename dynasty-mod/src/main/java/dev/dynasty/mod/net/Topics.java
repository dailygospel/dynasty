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
     * @param people whose settlement it is, such as sarith; empty in the wilds
     * @param marks what the compass points at
     * @param names what the names in texts stand for
     * @param company health of the company, 0 to 100, by follower number; below 0 while knocked down
     * @param works work taken on
     * @param leads what else could be done, the most important first
     */
    public record World(long day, int minute, Line place, String zone, String people, List<Mark> marks, Map<String, String> names, Map<Integer, Integer> company,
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
     * The player's own crown.
     *
     * @param realm what it is called; empty if they wear none
     * @param arms whose colours it wears
     * @param land how many places bend the knee to it
     * @param coffers pence in its treasury
     * @param spouse whom the player is married to; empty if nobody
     * @param laws laws by what they are about: all there are, made or not
     * @param vassals houses that serve it, best friends first
     * @param envoys who waits for an answer
     * @param gifts land of the player's that they could give away
     * @param arcane aether and rituals
     */
    public record Throne(String realm, String arms, int land, long coffers, String spouse, Map<String, List<Bill>> laws, List<Vassal> vassals, List<Guest> envoys, List<Land> gifts,
                         Arcane arcane) {
        /** No crown. */
        public static final Throne NONE = new Throne("", "", 0, 0, "", Map.of(), List.of(), List.of(), List.of(), new Arcane(0, 0, 0, List.of(), List.of()));
    }

    /**
     * What a crown has to do with magic.
     *
     * @param aether how much there is
     * @param room how much there could be
     * @param flow how much comes in a day
     * @param rituals all there are
     * @param fields parts of enemy land that could be cursed; the kind of each is the crown it belongs to
     */
    public record Arcane(double aether, int room, double flow, List<Ritual> rituals, List<Land> fields) {
    }

    /**
     * A ritual the magisters know.
     *
     * @param id which
     * @param aether what it burns
     * @param influence what it takes at court
     * @param gathers days until it works
     * @param lasts days it works
     * @param curse whether it is meant for an enemy
     * @param stage {@code gathers} or {@code works} if it is being held; empty if not
     * @param days days left of that stage
     * @param no why it cannot be held now; empty if it can
     * @param boons what it changes, by name
     */
    public record Ritual(String id, int aether, int influence, int gathers, int lasts, boolean curse, String stage, int days, String no, Map<String, Double> boons) {
    }

    /**
     * A law one could make, or take back.
     *
     * @param id which
     * @param on whether it is in force
     * @param cost influence it takes to make it, or to take it back
     * @param carried whether the lords agree to that
     * @param boons what it changes, by name; shares and points
     * @param voices what each lord says
     */
    public record Bill(String id, boolean on, int cost, boolean carried, Map<String, Double> boons, List<Voice> voices) {
    }

    /**
     * A lord in council.
     *
     * @param name who
     * @param aye whether they are for it
     * @param weight how much their word counts
     */
    public record Voice(String name, boolean aye, int weight) {
    }

    /**
     * A house that serves the player's crown.
     *
     * @param id number of the house
     * @param name the house
     * @param lord who leads it
     * @param opinion what they think of the player, -100 to 100
     * @param land what they hold
     */
    public record Vassal(int id, String name, String lord, int opinion, List<String> land) {
    }

    /**
     * An envoy.
     *
     * @param from number of the crown that sent them
     * @param name what it is called
     * @param arms whose colours it wears
     * @param what peace, alliance, pact or trade
     * @param days how long they wait
     */
    public record Guest(int from, String name, String arms, String what, int days) {
    }

    /**
     * A place to give away.
     *
     * @param id number of the settlement
     * @param name what it is called
     * @param kind what it is, as a text key
     */
    public record Land(int id, String name, String kind) {
    }

    /**
     * How the crowns get on, as far as everybody knows.
     *
     * @param mine the crown that concerns the player
     * @param sworn whether they have its ear
     * @param influence what they have to spend there
     * @param crowns all that stand, the player's own first
     */
    public record Crowns(int mine, boolean sworn, int influence, List<Crown> crowns) {
    }

    /**
     * A crown.
     *
     * @param id number of the kingdom
     * @param name what it is called
     * @param arms whose colours it wears
     * @param ruler who rules it
     * @param trait what they are like, as a text key; empty if nobody could say
     * @param land its share of all land, in per cent
     * @param might spears it could field, roughly
     * @param tired how weary of war its people are, 0 to 100
     * @param feeling how it gets on with the player's own crown, -100 to 100
     * @param bonds wars, treaties and sieges it has a part in
     * @param offers what the player's own crown could propose to it
     */
    public record Crown(int id, String name, String arms, String ruler, String trait, int land, int might, int tired, int feeling, List<Bond> bonds, List<Offer> offers) {
    }

    /**
     * Something between two crowns.
     *
     * @param kind war, truce, siege, alliance, pact, trade or tribute
     * @param other the other crown
     * @param text what
     * @param more how it goes, or how long it lasts
     */
    public record Bond(String kind, int other, Line text, Line more) {
    }

    /**
     * Something one crown could propose to another.
     *
     * @param kind war, peace, alliance, pact, trade or homage
     * @param cost influence it takes
     * @param no who would not have it: ours, theirs, or truce if it is too early; empty if it would be done
     * @param because what speaks for and against it, on either side
     */
    public record Offer(String kind, int cost, String no, List<Because> because) {
    }

    /**
     * A reason.
     *
     * @param ours whether it is the player's own crown that thinks so
     * @param text text key, for two names: whoever thinks so, and the other
     * @param weight how much it counts, 1 to 5; negative if it speaks against it
     */
    public record Because(boolean ours, String text, int weight) {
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
     * The books of a holding.
     *
     * @param open whether they are being opened, rather than brought up to date
     * @param id settlement
     * @param name what it is called
     * @param kind village, town or castle
     * @param places everything the player holds
     * @param here whether the player is there
     * @param prosperity 0 to 100
     * @param loyalty 0 to 100
     * @param security 0 to 100
     * @param people civilians
     * @param room people there is room for
     * @param soldiers garrison
     * @param wanted soldiers it is meant to have
     * @param food days its stores last
     * @param chest pence its lord's house has
     * @param purse pence the player carries
     * @param upkeep pence a day for buildings and policies
     * @param effects everything the player's doing changes, by name
     * @param tax light, standard or heavy
     * @param garrison watch, half or full
     * @param policies what can be ordered
     * @param governor who looks after it; null if nobody
     * @param candidates who could
     * @param houses what was built since the player came
     * @param sites how many buildings can go up at a time
     * @param projects what can be built
     * @param stores what builders can use
     * @param matter what waits for a decision; null if nothing
     * @param told what happened lately, the latest first
     */
    public record Holding(boolean open, int id, String name, String kind, List<Place> places, boolean here, int prosperity, int loyalty, int security, int people, int room,
                          int soldiers, int wanted, int food, long chest, long purse, long upkeep, Map<String, Double> effects, String tax, String garrison, List<Order> policies,
                          Official governor, List<Official> candidates, List<House> houses, int sites, List<Project> projects, List<Store> stores, Matter matter, List<Told> told) {
    }

    /**
     * One of the player's holdings.
     *
     * @param id settlement
     * @param name what it is called
     * @param kind village, town or castle
     */
    public record Place(int id, String name, String kind) {
    }

    /**
     * A policy.
     *
     * @param id name
     * @param on whether it is in force
     * @param price pence a day
     * @param effects what it changes, by name
     */
    public record Order(String id, boolean on, long price, Map<String, Double> effects) {
    }

    /**
     * Somebody who governs, or could.
     *
     * @param id who, to send back
     * @param name what they are called
     * @param about what they are to the player
     * @param skills skill by name
     * @param effects what they change, by name
     */
    public record Official(String id, String name, Line about, Map<String, Integer> skills, Map<String, Double> effects) {
    }

    /**
     * A building the player had put up, or put up themselves.
     *
     * @param id number within the holding
     * @param function what it is
     * @param state raising, standing or broken
     * @param byHand whether the player built it
     * @param percent how far it is
     * @param hours hours until it is done
     * @param x where it stands
     * @param z where it stands
     * @param lacks what is missing, by kind of fitting
     */
    public record House(int id, String function, String state, boolean byHand, int percent, int hours, int x, int z, Map<String, Integer> lacks) {
    }

    /**
     * Something that can be built.
     *
     * @param id kind of building
     * @param have how many there are
     * @param most how many there can be
     * @param upkeep pence a day once it stands
     * @param effects what it changes, by name
     * @param needs what makes a building one, by kind of fitting
     * @param plans blueprints builders know for it
     */
    public record Project(String id, int have, int most, long upkeep, Map<String, Double> effects, Map<String, Integer> needs, List<Plan> plans) {
    }

    /**
     * A blueprint and its price.
     *
     * @param id name
     * @param goods cartloads it takes, by good
     * @param stored how many of them are in store
     * @param lacking how many nobody has for sale
     * @param materials pence for the rest
     * @param crews who could build it
     */
    public record Plan(String id, Map<String, Integer> goods, Map<String, Integer> stored, Map<String, Integer> lacking, long materials, List<Crew> crews) {
    }

    /**
     * Builders for hire.
     *
     * @param hands how many
     * @param wages pence for all of them
     * @param hours hours of the campaign they take
     */
    public record Crew(int hands, long wages, int hours) {
    }

    /**
     * A good in the stores.
     *
     * @param good name
     * @param units cartloads there are
     * @param can cartloads the player could add from what they carry
     */
    public record Store(String good, int units, int can) {
    }

    /**
     * Something that has come up.
     *
     * @param id what
     * @param days days left to decide
     * @param options what could be done
     */
    public record Matter(String id, int days, List<Option> options) {
    }

    /**
     * A decision.
     *
     * @param id which
     * @param coin pence it costs
     * @param goods cartloads it costs, by good
     * @param skill skill that helps; empty if none does
     * @param odds chance in per cent that it goes well; -1 if there is nothing to go wrong
     * @param refusal why it cannot be chosen: coin or goods; empty if it can
     */
    public record Option(String id, long coin, Map<String, Integer> goods, String skill, int odds, String refusal) {
    }

    /**
     * Something that happened in a holding.
     *
     * @param day when
     * @param kind built, broken, mended, asked, settled, unrest or unpaid
     * @param text what
     */
    public record Told(long day, String kind, Line text) {
    }

    /**
     * What a blueprint looks like, for whoever is choosing a plot.
     *
     * @param plan blueprint
     * @param turns clockwise quarter turns
     * @param x blocks from west to east
     * @param y blocks from the lowest layer to the highest
     * @param z blocks from north to south
     * @param sink layers below the floor
     * @param cells blocks one can see: x, y and z in eight bits each, x lowest
     * @param colours their colours
     */
    public record Draft(String plan, int turns, int x, int y, int z, int sink, List<Integer> cells, List<Integer> colours) {
    }

    /**
     * Whether a building could go somewhere.
     *
     * @param plan blueprint
     * @param x lowest x that was asked about
     * @param z lowest z that was asked about
     * @param turns clockwise quarter turns
     * @param y lowest layer it would have there
     * @param no why not, in one word; empty if it could
     */
    public record Verdict(String plan, int x, int z, int turns, int y, String no) {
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
