package dev.dynasty.strategy.economy;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Good;
import dev.dynasty.content.Recipe;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.core.time.Season;
import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.holding.Boons;
import dev.dynasty.strategy.holding.Stewardship;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The daily economy: people farm, mine and craft; they eat and wear things out; villages and castles trade with their
 * market town; owners tax, pay soldiers and keep court; prices follow scarcity.
 *
 * <p>Goods and money are whole numbers (thousandths of a unit, pence), so nothing is ever lost to rounding. Every
 * payment debits one purse and credits another; coin enters or leaves the world only in {@code mintAndWear}.
 * Goods do not yet move between towns: that is what makes caravans worth running in a later milestone.
 */
public final class EconomySystem {
    /** Price elasticity of scarcity. */
    static final double ELASTICITY = 0.6;
    /** Lowest and highest price as a multiple of base. */
    static final double MIN_PRICE = 0.25;
    static final double MAX_PRICE = 4.0;
    /** Coin per head the mints aim for, in pence. */
    static final long COIN_PER_HEAD = 2500;
    /** Pence a day that each head on their land leaves a lord who plays, at the usual tax. The estate runs on the rest. */
    private static final double DUES = 1.5;
    /** Pence a day a crown pays a lord who plays for keeping one of its castles, besides the soldiers in it. */
    private static final double WARD = 2400;
    /** Days of wages a lord who plays has in the chest before more soldiers are hired; everybody else is more careful. */
    private static final int BOLD = 4;
    private static final int CAREFUL = 20;
    /** Daily pay of a soldier in pence. */
    static final long WAGE = 150;

    private static final int YEAR = CampaignDate.DAYS_PER_YEAR;

    private final GameContent content;
    private final ContinentMap map;
    private final RandomStreams streams;
    private final Stewardship stewardship;
    private final List<Good> goods;
    private final List<Recipe> recipes;
    private final int goodCount;
    /** Goods in the order households buy them: cheapest food first, then everything else. */
    private final List<Good> shopping;
    /** Yield per worker-day by settlement and good. */
    private final double[][] yields;

    /**
     * @param content content
     * @param map continent
     * @param streams campaign randomness
     * @param stewardship what lords who play make of their holdings
     */
    public EconomySystem(GameContent content, ContinentMap map, RandomStreams streams, Stewardship stewardship) {
        this.content = content;
        this.map = map;
        this.streams = streams;
        this.stewardship = stewardship;
        this.goods = content.goods();
        this.recipes = content.recipes();
        this.goodCount = goods.size();
        this.shopping = goods.stream().sorted(Comparator.comparingDouble((Good g) ->
                g.isFood() ? g.basePrice() / g.nutrition() : 1e9).thenComparing(Good::id)).toList();
        this.yields = new double[map.sites().size()][goodCount];
        for (SettlementSite s : map.sites()) {
            s.yields().forEach((id, y) -> yields[s.id().value()][content.good(id)
                    .orElseThrow(() -> new IllegalStateException("Map uses unknown good " + id)).index()] = y);
        }
    }

    /** Working copy of one settlement for the length of a day. */
    private final class Town {
        final Settlement was;
        final SettlementSite site;
        final int clan;
        final long[] stock;
        final long[] demand;
        final long[] price;
        /** Everything wanted today, met or not, in thousandths. */
        final double[] want = new double[goodCount];
        int people;
        int soldiers;
        long purse;
        double hunger;
        double comfort;
        double paid = 1;
        /** What its lord has made of it; nothing where nobody plays. */
        final Boons boons;
        final int garrison;
        final double room;

        Town(Settlement s, Boons b, int guards) {
            boons = b;
            garrison = guards;
            room = map.site(s.id()).capacity() + b.get(Boon.ROOM);
            was = s;
            site = map.site(s.id());
            clan = s.owner().value();
            stock = s.market().stock().toArray();
            demand = s.market().demand().toArray();
            price = s.market().price().toArray();
            people = s.population();
            soldiers = s.garrison();
            purse = s.purse();
        }

        double cover(Good g) {
            return stock[g.index()] / Math.max(1.0, demand[g.index()]);
        }

        double target(Good g) {
            return demand[g.index()] * g.coverDays();
        }
    }

    /**
     * Fills a newly founded world with people, goods and coin.
     *
     * @param state state to fill
     */
    public void seed(WorldState state) {
        SplittableRandom rng = streams.stream("economy/seed");
        MoneySupply money = state.money();
        for (Settlement s : List.copyOf(state.settlements().values())) {
            if (s.ruined()) {
                continue;
            }
            SettlementSite site = map.site(s.id());
            double fill = switch (s.type()) {
                case TOWN -> 0.6;
                case CASTLE -> 0.5;
                case VILLAGE -> 0.7;
            };
            int people = (int) (site.capacity() * fill * (0.85 + 0.3 * rng.nextDouble()));
            int soldiers = garrisonTarget(s.type()) / 2;
            long[] stock = new long[goodCount];
            long[] demand = new long[goodCount];
            long[] price = new long[goodCount];
            for (Good g : goods) {
                double want = people * (g.perCapita() + (g.isFood() ? 0.2 / g.nutrition() : 0)) + soldiers * g.perSoldier();
                demand[g.index()] = (long) (want * Market.UNIT);
                stock[g.index()] = (long) (demand[g.index()] * g.coverDays() * (0.5 + 0.5 * rng.nextDouble()));
                price[g.index()] = g.basePrice();
            }
            long purse = people * COIN_PER_HEAD;
            money = money.mint(purse);
            state.put(s.withEconomy(people, soldiers, 50, 60, 50, 0, purse,
                    new Market(GoodVector.of(stock), GoodVector.of(demand), GoodVector.of(price))));
        }
        state.setMoney(money);
    }

    /**
     * Runs one day.
     *
     * @param state state to advance
     */
    public void day(WorldState state) {
        long day = state.day();
        List<Town> towns = new ArrayList<>();
        Town[] byId = new Town[map.sites().size()];
        for (Settlement s : state.settlements().values()) {
            if (!s.ruined()) {
                Boons b = stewardship.boons(state, s.id());
                Town t = new Town(s, b, Stewardship.garrison(state, s, b));
                towns.add(t);
                byId[s.id().value()] = t;
            }
        }
        long[] clans = new long[state.clans().lastKey().value() + 1];
        state.clans().values().forEach(c -> clans[c.id().value()] = c.treasury());
        long[] crowns = new long[state.kingdoms().lastKey().value() + 1];
        state.kingdoms().values().forEach(k -> crowns[k.id().value()] = k.treasury());

        Season season = Season.values()[(int) (Math.floorMod(day, (long) YEAR) / CampaignDate.DAYS_PER_SEASON)];
        double[] harvest = harvests(Math.floorDiv(day, (long) YEAR));
        for (Town t : towns) {
            gather(t, byId[t.site.marketTown().value()], season, harvest[t.site.region().value()]);
            if (t.was.type() == SettlementType.TOWN) {
                craft(t);
            }
            consume(t);
        }
        for (Town t : towns) {
            if (t.was.type() != SettlementType.TOWN) {
                trade(t, byId[t.site.marketTown().value()]);
            }
        }
        finance(state, towns, byId, clans, crowns);
        if (Math.floorMod(day, 7L) == 0) {
            SplittableRandom rng = streams.stream("economy/people", day);
            towns.forEach(t -> population(t, rng));
            for (Town t : towns) {
                if (t.was.type() != SettlementType.TOWN) {
                    migrate(t, byId[t.site.marketTown().value()], rng);
                }
            }
            state.setMoney(mintAndWear(state, towns, clans, crowns));
        }
        for (Town t : towns) {
            settle(state, t);
        }
        for (Clan c : List.copyOf(state.clans().values())) {
            if (c.treasury() != clans[c.id().value()]) {
                state.put(c.withTreasury(clans[c.id().value()]));
            }
        }
        for (Kingdom k : List.copyOf(state.kingdoms().values())) {
            if (k.treasury() != crowns[k.id().value()]) {
                state.put(k.withTreasury(crowns[k.id().value()]));
            }
        }
    }

    /** Good and bad years, per region. */
    private double[] harvests(long year) {
        SplittableRandom rng = streams.stream("economy/harvest", year);
        double land = 0.9 + 0.2 * rng.nextDouble();
        double[] out = new double[map.regions().size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = land * (0.75 + 0.25 * (rng.nextDouble() + rng.nextDouble()));
        }
        return out;
    }

    /** Work on the land. Hands go where the pay is best, but nobody plants vineyards while the granary is empty. */
    private void gather(Town t, Town market, Season season, double harvest) {
        double[] y = yields[t.site.id().value()];
        double workers = t.people * 0.5 * fieldShare(t) * (0.75 + 0.5 * t.was.prosperity() / 100) * (1 - 0.4 * t.was.hunger()) * (1 + t.boons.get(Boon.HARVEST));
        // Crowded land yields less per head. In a half-empty settlement the few who stay work only the best plots.
        double space = t.room / Math.max(1.0, t.people);
        double room = space < 1 ? space : Math.clamp(space / 2, 1.0, 1.8);
        double urgency = Math.clamp(1 + (110 - foodDays(t)) / 20, 1.0, 6.0);
        double[] w = new double[goodCount];
        double sum = 0;
        for (Good g : goods) {
            int i = g.index();
            if (y[i] > 0) {
                // Worth the better of keeping it or carting it to market, as long as the market still has room for it.
                boolean sells = market.stock[i] < 2.5 * market.target(g);
                double value = Math.max(t.price[i], sells ? market.price[i] * 0.92 : 0);
                double pay = y[i] * value * (g.isFood() ? urgency : 1);
                w[i] = pay * pay;
                sum += w[i];
            }
        }
        for (Good g : goods) {
            int i = g.index();
            if (w[i] > 0) {
                double s = w[i] / sum;
                double weather = g.nutrition() > 0 || g.category() == dev.dynasty.content.GoodCategory.LUXURY ? harvest : 1;
                double units = workers * s * (1 - 0.3 * s) * y[i] * room * g.yieldIn(season) * weather;
                t.stock[i] += (long) (units * Market.UNIT);
            }
        }
    }

    private double foodDays(Town t) {
        double food = 0;
        for (Good g : goods) {
            food += t.stock[g.index()] * g.nutrition();
        }
        return food / Market.UNIT / Math.max(1, t.people + t.soldiers);
    }

    /** Share of workers on the land. Townsfolk leave their workshops for the fields when bread runs short. */
    private double fieldShare(Town t) {
        return switch (t.was.type()) {
            case VILLAGE -> 1.0;
            case CASTLE -> 0.9;
            case TOWN -> 0.5 + 0.45 * Math.clamp(1 - foodDays(t) / 60, 0.0, 1.0);
        };
    }

    /** Workshops pick the most profitable work, then make what their materials allow. */
    private void craft(Town t) {
        double hands = t.people * 0.5 * (1 - fieldShare(t)) * (0.75 + 0.5 * t.was.prosperity() / 100) * (1 - 0.4 * t.was.hunger()) * (1 + t.boons.get(Boon.CRAFT));
        double[] w = new double[recipes.size()];
        double sum = 0;
        for (int r = 0; r < w.length; r++) {
            Recipe recipe = recipes.get(r);
            double margin = t.price[recipe.output().index()];
            for (Recipe.Input in : recipe.inputs()) {
                margin -= in.amount() * t.price[in.good().index()];
            }
            // Demand for a workshop's goods also limits how many hands it hires.
            double glut = Math.max(1, t.cover(recipe.output()) / recipe.output().coverDays());
            double pay = Math.max(0, margin) / recipe.labour() / glut;
            w[r] = pay * pay;
            sum += w[r];
        }
        // Idle hands: when nothing pays, craftsmen only work part of the day.
        double floor = 200.0 * 200.0;
        for (int r = 0; r < w.length; r++) {
            Recipe recipe = recipes.get(r);
            Good out = recipe.output();
            double labour = hands * w[r] / (sum + floor);
            double need = Math.max(0, 1.5 * t.target(out) - t.stock[out.index()]) / Market.UNIT / 5;
            double units = Math.min(labour / recipe.labour(), need);
            double possible = units;
            for (Recipe.Input in : recipe.inputs()) {
                t.want[in.good().index()] += units * in.amount() * Market.UNIT;
                possible = Math.min(possible, t.stock[in.good().index()] / (6.0 * Market.UNIT * in.amount()));
            }
            if (possible <= 0) {
                continue;
            }
            for (Recipe.Input in : recipe.inputs()) {
                int i = in.good().index();
                t.stock[i] = Math.max(0, t.stock[i] - (long) Math.ceil(possible * in.amount() * Market.UNIT));
            }
            t.stock[out.index()] += (long) (possible * Market.UNIT);
        }
    }

    private void consume(Town t) {
        eat(t);
        double weight = 0;
        double met = 0;
        for (Good g : goods) {
            int i = g.index();
            double want = (t.people * g.perCapita() * (0.5 + t.was.prosperity() / 100)
                    + t.garrison * g.perSoldier()) * Market.UNIT;
            if (want > 0) {
                t.want[i] += want;
                long used = (long) Math.min(want, t.stock[i] / 8.0);
                t.stock[i] -= used;
                double importance = Math.sqrt(g.perCapita() * g.basePrice());
                weight += importance;
                met += importance * used / want;
            }
            t.stock[i] -= (long) Math.ceil(t.stock[i] * g.spoilage());
        }
        t.comfort = met / weight;
    }

    /** People prefer variety and bargains, and tighten their belts when the stores run low. */
    private void eat(Town t) {
        double need = (t.people + t.soldiers) * (double) Market.UNIT;
        double[] w = new double[goodCount];
        double sum = 0;
        double store = 0;
        double ideal = 0;
        for (Good g : goods) {
            if (g.isFood()) {
                int i = g.index();
                store += t.stock[i] * g.nutrition();
                double value = g.basePrice() / (double) t.price[i];
                w[i] = Math.min(need, t.stock[i] * g.nutrition()) * value * value;
                sum += w[i];
                double pull = value * value / g.basePrice() * g.nutrition();
                ideal += pull;
            }
        }
        double ration = Math.clamp(store / (need * 12), 0.0, 1.0);
        double serve = need * Math.min(1, 0.35 + 0.65 * ration);
        double eaten = 0;
        for (int pass = 0; pass < 2 && sum > 0; pass++) {
            double left = serve - eaten;
            double next = 0;
            for (Good g : goods) {
                int i = g.index();
                if (g.isFood() && w[i] > 0) {
                    long units = (long) Math.min(t.stock[i], left * w[i] / sum / g.nutrition());
                    t.stock[i] -= units;
                    eaten += units * g.nutrition();
                    w[i] = t.stock[i] * g.nutrition();
                    next += w[i];
                }
            }
            sum = next;
        }
        // What people would eat if every food were on the table; keeps demand alive for foods that are out of stock.
        for (Good g : goods) {
            if (g.isFood()) {
                int i = g.index();
                double value = g.basePrice() / (double) t.price[i];
                double pull = value * value / g.basePrice() * g.nutrition();
                t.want[i] += need * pull / ideal / g.nutrition();
            }
        }
        t.hunger = Math.clamp(1 - eaten / need - 1e-6, 0.0, 1.0);
    }

    /** A village or castle sells what it can spare to its market town, then buys what it lacks. */
    private void trade(Town v, Town m) {
        for (Good g : goods) {
            int i = g.index();
            double spare = v.stock[i] - v.target(g) * 0.8;
            if (spare > 0) {
                double room = 2.5 * m.target(g) - m.stock[i];
                long units = (long) Math.max(0, Math.min(spare / 8, room / 5));
                long unitPrice = Math.max(1, m.price[i] * 92 / 100);
                units = Math.min(units, m.purse / 12 * Market.UNIT / unitPrice);
                long coin = units * unitPrice / Market.UNIT;
                if (units > 0 && coin > 0) {
                    v.stock[i] -= units;
                    m.stock[i] += units;
                    m.purse -= coin;
                    v.purse += coin;
                }
            }
        }
        long budget = v.purse / (v.hunger > 0 ? 3 : 10);
        // A town feeds its own people first: food leaves its gates only once three weeks are safely in store.
        double plenty = Math.clamp((foodDays(m) - 21) / 40, 0.0, 1.0);
        for (Good g : shopping) {
            int i = g.index();
            double lack = v.target(g) * 0.8 - v.stock[i];
            if (lack > 0) {
                double ask = Math.min(lack / 8, 2.0 * v.demand[i]);
                m.want[i] += ask;
                long unitPrice = Math.max(1, m.price[i] * 106 / 100);
                long units = (long) Math.min(ask, m.stock[i] / 12.0 * (g.isFood() ? plenty : 1));
                units = Math.min(units, budget * Market.UNIT / unitPrice);
                // Round the bill up so a small purchase is never free.
                long coin = Math.ceilDiv(units * unitPrice, Market.UNIT);
                if (units > 0 && coin <= v.purse) {
                    m.stock[i] -= units;
                    v.stock[i] += units;
                    v.purse -= coin;
                    m.purse += coin;
                    budget = Math.max(0, budget - coin);
                }
            }
        }
    }

    /** Taxes up; wages, court and crown spending down. */
    private void finance(WorldState state, List<Town> towns, Town[] byId, long[] clans, long[] crowns) {
        long[] before = clans.clone();
        for (Town t : towns) {
            long tax = t.purse * t.was.tax().rate() / 10_000;
            int crown = state.clans().get(t.was.owner()).kingdom().value();
            t.purse -= tax;
            crowns[crown] += tax / 4;
            clans[t.clan] += tax - tax / 4;
        }
        for (Town t : towns) {
            boolean played = state.clans().get(t.was.owner()).player();
            boolean ward = played && t.was.type() == SettlementType.CASTLE;
            if (ward) {
                int crown = state.clans().get(t.was.owner()).kingdom().value();
                long fee = Math.min((long) WARD, crowns[crown] / 60);
                crowns[crown] -= fee;
                clans[t.clan] += fee;
            }
            if (t.was.type() == SettlementType.CASTLE && !played) {
                // A castle household lives off its lord.
                long lack = Math.max(0, (t.people + t.soldiers) * COIN_PER_HEAD / 2 - t.purse);
                long upkeep = Math.min(clans[t.clan] / 30, lack / 10);
                clans[t.clan] -= upkeep;
                t.purse += upkeep;
            }
            long due = t.soldiers * WAGE;
            // The crown carries up to half the cost of defending the realm, and all of it where a castle is held for it.
            int crown = state.clans().get(t.was.owner()).kingdom().value();
            long aid = Math.min(ward ? due : due / 2, crowns[crown] / 60);
            crowns[crown] -= aid;
            t.purse += aid;
            due -= aid;
            long paid = Math.min(due, clans[t.clan]);
            clans[t.clan] -= paid;
            t.purse += paid;
            t.paid = due == 0 ? 1 : (double) paid / due;
            // A lord who plays pays for what stands there, and for the feasts.
            long upkeep = Math.min(played ? stewardship.upkeep(state, t.was.id()) : 0, clans[t.clan]);
            clans[t.clan] -= upkeep;
            t.purse += upkeep;
            // Keep three weeks of wages in hand before hiring; let men go when coin or bread runs short.
            if ((t.paid < 1 || t.hunger > 0.25 || t.soldiers > t.garrison && state.estates().containsKey(t.was.id())) && t.soldiers > 0) {
                t.soldiers--;
                t.people++;
            } else if (t.soldiers < t.garrison && clans[t.clan] > (played ? BOLD : CAREFUL) * WAGE * (t.soldiers + 10)
                    && t.people > 60 && t.hunger < 0.1) {
                t.soldiers++;
                t.people--;
            }
        }
        // Nobles and crowns live on their estates in turn, spending in each market about what they drew from it. Until
        // caravans exist nothing else carries coin between markets, so spending it all in one place would slowly
        // starve the others of money.
        long[] clanPeople = new long[clans.length];
        long[] crownPeople = new long[crowns.length];
        for (Town t : towns) {
            clanPeople[t.clan] += t.people;
            crownPeople[state.clans().get(t.was.owner()).kingdom().value()] += t.people;
        }
        long[] clanBudget = budgets(clans);
        // Whoever plays spends their own coin. The estate runs on most of what it brings in, and the rest is theirs to fetch.
        for (Clan c : state.clans().values()) {
            if (c.player()) {
                long gain = Math.max(0, clans[c.id().value()] - before[c.id().value()]);
                double dues = towns.stream().filter(t -> t.clan == c.id().value()).mapToDouble(t -> ((t.was.type() == SettlementType.CASTLE ? WARD : 0) + t.people * DUES) * t.was.tax().rate() / 100 * Math.max(0, 1 + t.boons.get(Boon.DUES))).sum();
                clanBudget[c.id().value()] = gain - Math.min(ward(towns, c) ? gain : gain / 2, (long) dues);
            }
        }
        long[] crownBudget = budgets(crowns);
        for (Town t : towns) {
            int crown = state.clans().get(t.was.owner()).kingdom().value();
            long fromClan = clanBudget[t.clan] * t.people / clanPeople[t.clan];
            long fromCrown = crownBudget[crown] * t.people / crownPeople[crown];
            clans[t.clan] -= fromClan;
            crowns[crown] -= fromCrown;
            court(byId[t.site.marketTown().value()], fromClan + fromCrown);
        }
        for (Clan c : state.clans().values()) {
            int i = c.id().value();
            if (clanPeople[i] == 0 && clanBudget[i] > 0) {
                clans[i] -= clanBudget[i];
                court(byId[map.site(state.kingdoms().get(c.kingdom()).capital()).marketTown().value()], clanBudget[i]);
            }
        }
    }

    /** Whether somebody holds a castle, whose people are too few to leave anything over. */
    private static boolean ward(List<Town> towns, Clan c) {
        return towns.stream().anyMatch(t -> t.clan == c.id().value() && t.was.type() == SettlementType.CASTLE);
    }

    private static long[] budgets(long[] treasuries) {
        long[] out = new long[treasuries.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = treasuries[i] / 100;
        }
        return out;
    }

    /** Nobles buy fine goods where they can and pay for service with the rest; all of it reaches the townsfolk. */
    private void court(Town t, long budget) {
        t.purse += budget;
        for (Good g : goods) {
            if (g.courtShare() > 0) {
                int i = g.index();
                double want = budget * g.courtShare() * 0.5 / t.price[i] * Market.UNIT;
                t.want[i] += want;
                t.stock[i] -= (long) Math.min(want, t.stock[i] / 20.0);
            }
        }
    }

    private void population(Town t, SplittableRandom rng) {
        double crowd = t.people / t.room;
        double rate = 0.028 * (1 - crowd) + 0.012 * (t.was.prosperity() - 50) / 50 - 0.9 * t.hunger;
        double change = t.people * rate * 7 / YEAR;
        int whole = (int) Math.floor(change);
        t.people = Math.max(20, t.people + whole + (rng.nextDouble() < change - whole ? 1 : 0));
    }

    /** Families move between a market town and its villages, towards food, work and room. */
    private static void migrate(Town v, Town m, SplittableRandom rng) {
        double pull = appeal(m) - appeal(v);
        Town from = pull > 0 ? v : m;
        Town to = pull > 0 ? m : v;
        double movers = Math.min(from.people, to.people + 80) * 0.006 * Math.abs(pull);
        int n = Math.min((int) (movers + rng.nextDouble()), from.people - 20);
        from.people -= n;
        to.people += n;
    }

    private static double appeal(Town t) {
        return t.was.prosperity() / 100 - 2 * t.hunger - 0.6 * t.people / t.room;
    }

    /** Keeps coin in step with population, so prices do not drift over the centuries. */
    private MoneySupply mintAndWear(WorldState state, List<Town> towns, long[] clans, long[] crowns) {
        long people = 0;
        for (Town t : towns) {
            people += t.people + t.soldiers;
        }
        MoneySupply money = state.money();
        long gap = people * COIN_PER_HEAD - money.circulating();
        if (gap > 0) {
            List<Kingdom> standing = state.standingKingdoms();
            long each = gap / 50 / standing.size();
            for (Kingdom k : standing) {
                crowns[k.id().value()] += each;
                money = money.mint(each);
            }
        } else {
            for (Town t : towns) {
                long worn = Math.min(t.purse / 200, -gap / 50 / towns.size());
                t.purse -= worn;
                money = money.retire(worn);
            }
        }
        return money;
    }

    /** Closes the day: updates demand, prices and mood, and writes the settlement back. */
    private void settle(WorldState state, Town t) {
        for (Good g : goods) {
            int i = g.index();
            t.demand[i] = Math.round(t.demand[i] + (t.want[i] - t.demand[i]) / 12);
            t.price[i] = Prices.of(g, t.people, t.demand[i], t.stock[i]);
        }
        Settlement s = t.was;
        Clan owner = state.clans().get(s.owner());
        int steward = state.lords().get(owner.head()).skills().stewardship();
        double fed = 1 - t.hunger;
        double wealth = Math.min(1, (double) t.purse / Math.max(1, t.people) / COIN_PER_HEAD);
        double prosperity = 5 + 25 * fed + 42 * t.comfort + 14 * wealth + 10 * s.security() / 100 + 0.4 * (steward - 9) + t.boons.get(Boon.PROSPERITY);
        double loyalty = 42 + 0.25 * s.prosperity() + (s.culture().equals(owner.culture()) ? 12 : -16) + s.tax().loyalty()
                + 0.8 * (steward - 9) - 60 * t.hunger + t.boons.get(Boon.LOYALTY);
        double guards = 1 - StrictMath.exp(-(t.soldiers + 0.3 * s.militia()) / (12 + 0.05 * t.people));
        double security = 22 + 62 * guards + 0.12 * s.loyalty() - 25 * t.hunger + t.boons.get(Boon.SECURITY);
        if (t.hunger > 0.3 && s.hunger() <= 0.3) {
            famine(state, s);
        }
        state.put(s.withEconomy(t.people, t.soldiers, drift(s.prosperity(), prosperity), drift(s.loyalty(), loyalty),
                drift(s.security(), security), t.hunger, t.purse,
                new Market(GoodVector.of(t.stock), GoodVector.of(t.demand), GoodVector.of(t.price))));
    }

    /** Records a famine at most once a year per settlement. */
    private void famine(WorldState state, Settlement s) {
        List<ChronicleEntry> log = state.chronicle();
        for (int i = log.size() - 1; i >= 0 && log.get(i).day() > state.day() - YEAR; i--) {
            if (log.get(i).kind() == ChronicleKind.FAMINE && log.get(i).args().get(0).equals(s.name())) {
                return;
            }
        }
        state.record(new ChronicleEntry(state.day(), ChronicleKind.FAMINE, List.of(s.name())));
    }

    private static double drift(double from, double to) {
        return Math.clamp(from + (to - from) * 0.02, 0.0, 100.0);
    }

    /**
     * @param type settlement type
     * @return soldiers its owner tries to keep there
     */
    public static int garrisonTarget(SettlementType type) {
        return switch (type) {
            case TOWN -> 80;
            case CASTLE -> 100;
            case VILLAGE -> 0;
        };
    }
}
