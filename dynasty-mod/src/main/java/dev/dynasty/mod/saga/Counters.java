package dev.dynasty.mod.saga;

import dev.dynasty.content.Good;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.mount.Wildness;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.company.Mount;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.rpg.work.Board;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.rpg.work.Tale;
import dev.dynasty.rpg.work.Stalls;
import dev.dynasty.rpg.work.Ware;
import dev.dynasty.strategy.economy.Counter;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Markets, shops, the captain's table and the notice board. Prices are the server's; the player only says how much of what. */
final class Counters {
    /**
     * Where the player is standing and what is on offer.
     *
     * @param kind market, shop, forge, hire or board
     * @param shop which shop
     * @param town whose
     * @param at where, so that nobody buys from afar
     */
    record Desk(String kind, String shop, SettlementId town, Vec3 at) {
    }

    /** Soldiers a castle must have before its captain lets a trained one go. */
    private static final int SPARE = 8;

    private Counters() {
    }

    private static Desk open(Hero hero, String kind, String shop) {
        SitePlan here = hero.here();
        if (here == null) {
            return null;
        }
        Desk d = new Desk(kind, shop, here.info().site().id(), hero.player().position());
        hero.desk(d);
        return d;
    }

    static void market(Hero hero) {
        if (open(hero, "market", "") != null) {
            show(hero);
        }
    }

    static void shop(Hero hero, String shop) {
        if (open(hero, "shop", shop) != null) {
            show(hero);
        }
    }

    static void forge(Hero hero) {
        if (open(hero, "forge", "") != null) {
            show(hero);
        }
    }

    /** The splinters of the crown lie ready, and wait for one piece of work. */
    static void crownforge(Hero hero) {
        if (!hero.saga().flags().contains(Forge.OWED)) {
            return;
        }
        if (Forge.masterworks(hero).isEmpty()) {
            hero.notice("hint", Line.of("dynasty.notice.no_masterwork"), Line.of("dynasty.notice.no_masterwork.text"));
        } else if (open(hero, "crownforge", "") != null) {
            show(hero);
        }
    }

    static void enchant(Hero hero) {
        if (open(hero, "enchant", "") != null) {
            show(hero);
        }
    }

    static void hire(Hero hero) {
        if (open(hero, "hire", "") != null) {
            show(hero);
        }
    }

    /** An order lends out those it has trained. */
    static void enrol(Hero hero, String order) {
        if (open(hero, "hire", order) != null) {
            show(hero);
        }
    }

    /** Who can be hired where the player stands: the soldiers of the people who live there, or those of an order. */
    private static List<Troop> troops(Desk d, Settlement s) {
        return d.shop.isEmpty() ? Campaign.rules().troops(s.culture().toString()) : Campaign.rules().order(d.shop);
    }

    static void board(Hero hero) {
        if (open(hero, "board", "") != null) {
            show(hero);
        }
    }

    static long charmed(Hero hero, long price) {
        return Math.round(price * (1 - hero.sheet().charm()));
    }

    /** What a good costs on average across the land just now. */
    private static double usual(Campaign c, Good g) {
        return c.sim().state().settlements().values().stream().mapToLong(s -> s.market().price().get(g)).average().orElse(g.basePrice());
    }

    static void show(Hero hero) {
        Desk d = hero.desk();
        Campaign c = hero.campaign();
        Settlement s = c.settlement(d.town);
        List<Topics.Row> rows = new ArrayList<>();
        switch (d.kind) {
            case "market" -> {
                for (Good g : c.goods()) {
                    Counter.Deal buy = Counter.buy(s, g, 1);
                    Counter.Deal sell = Counter.sell(s, g, 1);
                    int stock = Counter.buy(s, g, 999).units();
                    long price = s.market().price().get(g);
                    Line about = hero.saga().contracts().stream().filter(w -> lacking(hero, w) > 0 && good(w).equals(g.id().path())).findFirst()
                            .map(w -> Line.of("dynasty.work.wanted", goods(hero, w).nested(), hero.name(new SettlementId(w.to())))).orElse(Line.of("dynasty.good." + g.id().path() + ".text"));
                    rows.add(new Topics.Row(g.id().path(), Line.of("dynasty.good." + g.id().path()), about,
                            stock, buy.units() == 0 ? 0 : buy.pence(), sell.pence(), (int) Math.round(100.0 * price / usual(c, g)), stock > 0));
                }
            }
            case "shop" -> {
                if (!kinds(hero).isEmpty()) {
                    List<Mount> own = hero.saga().stabled();
                    for (int i = 0; i < own.size(); i++) {
                        Mount m = own.get(i);
                        rows.add(new Topics.Row(stall(m) + ":" + i, m.name().isEmpty() ? Line.of("entity.dynasty." + m.kind()) : Line.plain(m.name()), Line.NONE, 1, 0, 0, 100, true));
                    }
                }
                for (Stalls.Offer o : stalls(hero)) {
                    rows.add(new Topics.Row(stall(o.horse()), Line.plain(o.horse().name()), Line.NONE, 1, traded(hero, o), 0, 100, true));
                }
                for (Ware w : Campaign.rules().shops().get(d.shop)) {
                    long price = charmed(hero, w.price());
                    if (!w.horse().isEmpty()) {
                        continue;
                    }
                    if (w.spell().isEmpty()) {
                        var stack = Hero.stack(w.item());
                        rows.add(new Topics.Row(w.item(), Line.of(stack.getItem().getDescriptionId()), sold(hero, w) ? about(stack) : Line.of("dynasty.shop.rank", "@dynasty.rank." + w.rank().key()),
                                -1, price, 0, 100, sold(hero, w)));
                    } else {
                        var spell = Campaign.rules().spells().get(w.spell());
                        rows.add(new Topics.Row("spell:" + w.spell(), Line.of("dynasty.shop.tome", "@dynasty.spell." + w.spell()),
                                hero.sheet().spells().contains(w.spell()) ? Line.of("dynasty.shop.known")
                                        : !spell.isWithin(hero.sheet()) ? Line.of("dynasty.shop.skill", "@dynasty.skill." + spell.school().key(), spell.needs()) : Line.fill("dynasty.spell." + w.spell() + ".text", spell.text(), Map.of()), 1, price, 0, 100,
                                !hero.sheet().spells().contains(w.spell()) && spell.isWithin(hero.sheet())));
                    }
                }
            }
            case "forge" -> {
                rows.addAll(Forge.rows(hero, d.town));
                rows.addAll(Crafts.toils(hero, Skill.SMITHING, d.town));
            }
            case "crownforge" -> rows.addAll(Forge.masterworks(hero));
            case "enchant" -> {
                // Everybody can mend lamps; the rest is for a few.
                rows.addAll(Crafts.toils(hero, Skill.ENCHANTING, d.town));
                rows.addAll(Crafts.enchantments(hero, d.town));
            }
            case "hire" -> {
                for (Troop t : troops(d, s)) {
                    String no = refusal(hero, s, t);
                    rows.add(new Topics.Row(t.id(), Line.of("dynasty.troop." + t.id()), !no.isEmpty() ? Line.of("dynasty.shop." + no, s.name(), hero.saga().rank().soldiers())
                            : Line.of("dynasty.shop.wage", Gossip.money(t.wage())), 1, charmed(hero, t.bounty()), 0, 100, no.isEmpty()));
                }
            }
            default -> {
                boolean full = hero.saga().contracts().size() >= dev.dynasty.rpg.Saga.CONTRACTS;
                for (Contract w : offers(hero, d.town)) {
                    boolean taken = hero.saga().took(w.id());
                    rows.add(new Topics.Row(w.id(), title(hero, w), full && !taken ? Line.of("dynasty.work.full") : notice(hero, w), 1, 0, w.pay(), 100, !taken && !full));
                }
            }
        }
        Topics.tell(hero.player(), new Topics.Counter(d.kind.equals("shop") ? "shop/" + d.shop : d.kind, Line.of("dynasty.counter." + d.kind
                + (d.kind.equals("forge") && Ledger.hasSmithy(hero, d.town) || d.kind.equals("enchant") && Ledger.hasTower(hero, d.town) ? ".own" : d.shop.isEmpty() ? "" : "." + d.shop), s.name()), rows));
    }

    /** The best armour is not for everybody who can pay for it. */
    private static boolean sold(Hero hero, Ware w) {
        return hero.saga().rank().compareTo(w.rank()) >= 0;
    }

    /**
     * There is always a farmer's child with a spear. Trained soldiers have to be spared from the walls, and the best of them
     * follow nobody who does not serve their crown.
     *
     * @return why a soldier cannot be had here; empty if they can
     */
    private static String refusal(Hero hero, Settlement s, Troop t) {
        if (hero.saga().company().soldiers() >= hero.saga().rank().soldiers()) {
            return "company_full";
        }
        if (!t.order().isEmpty()) {
            // They are nobody's garrison, and no crown's either.
            return "";
        }
        if (t.tier() > 1 && s.garrison() < SPARE) {
            return "none_spare";
        }
        int crown = hero.campaign().sim().state().kingdomOf(s).value();
        return t.tier() > 2 && hero.saga().standing().crown() != crown ? "not_ours" : "";
    }

    /** What a thing on a shelf is good for, if that is not plain to see. */
    private static Line about(ItemStack stack) {
        if (Wildness.likes(stack) > 0) {
            return Line.of("dynasty.shop.treat");
        }
        return stack.is(DynastyItems.TONIC) ? Line.of("dynasty.item.tonic") : Meals.of(stack).map(Meals::effect).orElse(Line.NONE);
    }

    // ---- deals

    private static boolean at(Hero hero, String kind) {
        return hero.desk() != null && hero.desk().kind.equals(kind);
    }

    private static void ring(Hero hero) {
        hero.campaign().level().playSound(null, hero.player(), DynastySounds.COIN, SoundSource.PLAYERS, 0.8F, 0.95F + hero.player().getRandom().nextFloat() * 0.1F);
        show(hero);
        hero.sync();
    }

    static void buy(Hero hero, String what, int units) {
        if (!at(hero, "market") || units < 1 || units > 99) {
            return;
        }
        Campaign c = hero.campaign();
        c.goods().stream().filter(g -> g.id().path().equals(what)).findFirst().ifPresent(g -> {
            Counter.Deal deal = Counter.buy(c.settlement(hero.desk().town), g, units);
            if (deal.units() == 0 || deal.pence() > hero.sheet().purse()) {
                return;
            }
            int each = Campaign.rules().goods().get(what);
            int room = hero.saga().capacity() - hero.saga().weight(Campaign.rules());
            if (each * deal.units() > room) {
                hero.notice("lost", Line.of("dynasty.notice.heavy"), Line.of("dynasty.notice.heavy.text", each, Math.max(0, room)));
                return;
            }
            if (c.sim().apply(new StrategicCommand.Buy(hero.desk().town, g.id(), deal.units(), deal.pence())).accepted()) {
                hero.sheet().pay(-deal.pence());
                List<Contract> open = hero.saga().contracts().stream().filter(w -> lacking(hero, w) > 0 && good(w).equals(what)).toList();
                hero.saga().load(what, deal.units());
                ring(hero);
                open.stream().filter(w -> lacking(hero, w) == 0).forEach(w -> hero.notice("work", title(hero, w), Line.of("dynasty.work.loaded",
                        payer(hero, w), hero.name(new SettlementId(w.to())))));
            }
        });
    }

    static void sell(Hero hero, String what, int units) {
        if (!at(hero, "market") || units < 1) {
            return;
        }
        Campaign c = hero.campaign();
        int have = hero.saga().pack().getOrDefault(what, 0);
        c.goods().stream().filter(g -> g.id().path().equals(what)).findFirst().ifPresent(g -> {
            Counter.Deal deal = Counter.sell(c.settlement(hero.desk().town), g, Math.min(have, units));
            if (deal.units() > 0 && c.sim().apply(new StrategicCommand.Sell(hero.desk().town, g.id(), deal.units(), deal.pence())).accepted()) {
                hero.saga().load(what, -deal.units());
                hero.sheet().pay(deal.pence());
                ring(hero);
            }
        });
    }

    /** What kinds of horses are sold where the player stands. */
    private static List<Ware> kinds(Hero hero) {
        return Campaign.rules().shops().get(hero.desk().shop).stream().filter(w -> !w.horse().isEmpty()).toList();
    }

    /** The horses that stand here, without the player's own: it left its stall when it was bought. */
    private static List<Stalls.Offer> stalls(Hero hero) {
        List<Ware> kinds = kinds(hero);
        if (kinds.isEmpty()) {
            return List.of();
        }
        var random = new RandomStreams(hero.campaign().sim().map().settings().seed()).stream("stalls/" + hero.desk().town.value(), hero.campaign().day() / Stalls.STAY);
        return Stalls.offers(random, kinds, Campaign.rules().horses(), Warhorse.COATS).stream()
                .filter(o -> hero.saga().horse().filter(o.horse()::is).isEmpty() && hero.saga().stabled().stream().noneMatch(o.horse()::is)).toList();
    }

    /** How a horse for sale is told from the others, and what the player's game draws it from. */
    private static String stall(Mount m) {
        return "horse:" + m.kind() + ":" + m.coat() + ":" + m.breed().packed();
    }

    /** A horse is paid for with coin and the horse one has. */
    private static long traded(Hero hero, Stalls.Offer o) {
        return Math.max(100, charmed(hero, o.price()) - hero.saga().horse().map(m -> Stalls.worth(m, kinds(hero))).orElse(0L) / 2);
    }

    private static void horse(Hero hero, String what) {
        List<Mount> own = hero.saga().stabled();
        for (int i = 0; i < own.size(); i++) {
            if ((stall(own.get(i)) + ":" + i).equals(what)) {
                hero.stable().fetch(i);
                show(hero);
                hero.sync();
                return;
            }
        }
        stalls(hero).stream().filter(o -> stall(o.horse()).equals(what)).findFirst().ifPresent(o -> {
            long price = traded(hero, o);
            if (hero.sheet().pay(-price)) {
                hero.campaign().sim().apply(new StrategicCommand.Spend(hero.desk().town, price));
                hero.stable().keep(o.horse());
                ring(hero);
            }
        });
    }

    static void ware(Hero hero, String what) {
        if (!at(hero, "shop")) {
            return;
        }
        if (what.startsWith("horse:")) {
            horse(hero, what);
            return;
        }
        for (Ware w : Campaign.rules().shops().get(hero.desk().shop)) {
            if (!w.horse().isEmpty() || !sold(hero, w)) {
                continue;
            }
            boolean spell = !w.spell().isEmpty();
            if (!(spell ? "spell:" + w.spell() : w.item()).equals(what) || spell && (hero.sheet().spells().contains(w.spell()) || !Campaign.rules().spells().get(w.spell()).isWithin(hero.sheet()))) {
                continue;
            }
            long price = charmed(hero, w.price());
            if (hero.sheet().pay(-price)) {
                hero.campaign().sim().apply(new StrategicCommand.Spend(hero.desk().town, price));
                if (spell) {
                    Deeds.teach(hero, w.spell());
                } else {
                    hero.give(w.item());
                }
                ring(hero);
            }
            return;
        }
    }

    static void better(Hero hero, String what) {
        if (at(hero, "crownforge")) {
            if (Forge.crown(hero, what)) {
                show(hero);
                hero.sync();
            }
            return;
        }
        boolean forge = at(hero, "forge");
        if (!forge && !at(hero, "enchant")) {
            return;
        }
        SettlementId town = hero.desk().town;
        if (what.startsWith(Crafts.TOIL)) {
            if (Crafts.toil(hero, what.substring(Crafts.TOIL.length()), forge ? Skill.SMITHING : Skill.ENCHANTING, town)) {
                show(hero);
                hero.sync();
            }
        } else if (forge ? Forge.better(hero, what, town) : what.startsWith(Crafts.LAY) && Crafts.lay(hero, what.substring(Crafts.LAY.length()), town)) {
            if (forge) {
                hero.hear("forge:fine");
            }
            show(hero);
            hero.sync();
        }
    }

    static void recruit(Hero hero, String what) {
        Troop t = Campaign.rules().troops().get(what);
        if (!at(hero, "hire") || t == null) {
            return;
        }
        Campaign c = hero.campaign();
        Settlement s = c.settlement(hero.desk().town);
        if (!refusal(hero, s, t).isEmpty() || troops(hero.desk(), s).stream().noneMatch(x -> x.id().equals(what))) {
            return;
        }
        var random = hero.player().getRandom();
        // Nearly never the same person twice; every other look is a woman's.
        int look = random.nextInt(1 << 16);
        var pool = c.sim().content().culture(s.culture()).names();
        List<String> all = look % 2 == 1 ? pool.folkFemale() : pool.folkMale();
        // Nobody answers to a name that is already called in the company.
        List<String> free = all.stream().filter(n -> hero.saga().company().people().stream().noneMatch(f -> f.name().equals(n))).toList();
        List<String> names = free.isEmpty() ? all : free;
        long price = charmed(hero, t.bounty());
        hero.saga().company().hire(t, names.get(random.nextInt(names.size())), look, price, hero.sheet(), hero.saga().rank().soldiers()).ifPresent(f -> {
            c.sim().apply(new StrategicCommand.Spend(hero.desk().town, price));
            hero.notice("company", Line.of("dynasty.notice.hired", f.name()), Line.of("dynasty.troop." + t.id()));
            ring(hero);
        });
    }

    static void promote(Hero hero, int id, String to) {
        hero.saga().company().find(id).ifPresent(f -> {
            if (hero.saga().company().promote(f, to, Campaign.rules().troops(), hero.sheet())) {
                hero.notice("company", Line.of("dynasty.notice.promoted", f.name()), Line.of("dynasty.troop." + f.kind()));
            }
        });
    }

    // ---- work

    private static List<Contract> offers(Hero hero, SettlementId at) {
        return Board.offers(hero.campaign().sim(), at, hero.campaign().goods(), hero.campaign().told(), Campaign.rules().tales(), hero.saga().rank());
    }

    static void accept(Hero hero, String id) {
        if (at(hero, "board")) {
            offers(hero, hero.desk().town).stream().filter(w -> w.id().equals(id)).findFirst().ifPresent(w -> {
                if (hero.saga().accept(w)) {
                    hero.notice("work", title(hero, w), step(hero, w));
                    show(hero);
                }
            });
        }
    }

    static void abandon(Hero hero, String id) {
        hero.saga().contracts().stream().filter(w -> w.id().equals(id)).findFirst().ifPresent(w -> {
            hero.saga().close(w);
            Court.dropped(hero, w);
        });
    }

    static Line title(Hero hero, Contract w) {
        Optional<Tale> tale = Campaign.rules().tales().of(w);
        if (tale.isPresent()) {
            return Line.fill(tale.get().key(), tale.get().title(), names(hero, w));
        }
        return switch (w.kind()) {
            case CLEAR -> Line.of("dynasty.work.clear", hideout(hero, w).name());
            case DELIVER -> w.patron() >= 0 ? Line.of("dynasty.work.fetch", w.units(), "@dynasty.good." + good(w), Townsfolk.styled(hero.campaign(), patron(hero, w)))
                    : Line.of("dynasty.work.deliver", w.units(), "@dynasty.good." + good(w), hero.name(new SettlementId(w.to())));
            case ESCORT -> Line.of("dynasty.work.escort", w.who(), hero.name(new SettlementId(w.to())));
            // Notices of these kinds have always had a tale; it can only be missing if somebody took it out of the files.
            default -> Line.of("dynasty.work.other", hero.name(new SettlementId(w.from())));
        };
    }

    /** @return what the names in a notice stand for */
    static Map<String, String> names(Hero hero, Contract w) {
        Map<String, String> m = new HashMap<>();
        m.put("who", w.kind() == Contract.Kind.LETTER ? addressee(hero, w).name() : w.who());
        m.put("from", hero.name(new SettlementId(w.from())));
        m.put("to", w.kind() == Contract.Kind.CLEAR ? "" : hero.name(new SettlementId(w.to())));
        m.put("place", w.kind() == Contract.Kind.CLEAR ? hideout(hero, w).name() : "");
        m.put("good", w.good().isEmpty() ? "" : "@dynasty.good." + good(w));
        return m;
    }

    private static Townsfolk.Addressee addressee(Hero hero, Contract w) {
        return Townsfolk.addressee(hero.campaign(), new SettlementId(w.to()), w.id().hashCode());
    }

    /**
     * @param hero who speaks up
     * @param who to whom
     * @return the work that person waits for, if it is not simply paid at the board: a letter for them, or a night's watch
     */
    static Optional<Contract> meant(Hero hero, HumanoidNpc who) {
        if (!(who.purpose() instanceof Townsfolk.Neighbour n)) {
            return Optional.empty();
        }
        int home = n.home().info().site().id().value();
        return hero.saga().contracts().stream().filter(w -> !w.isReady()).filter(w -> switch (w.kind()) {
            case LETTER -> w.to() == home && addressee(hero, w).slot() == n.who().slot();
            // Whoever owes the player money pays it first.
            case WATCH -> w.from() == home && due(hero, null).isEmpty() && paymaster(hero, w).role().equals(n.who().role()) && !Worksites.isRaided(hero, w);
            default -> false;
        }).findFirst();
    }

    private static String good(Contract w) {
        return DynastyId.parse(w.good()).path();
    }

    /** @return how many loads somebody still has to buy before they can deliver what they promised; 0 if there is nothing to deliver */
    static int lacking(Hero hero, Contract w) {
        SitePlan here = hero.here();
        return hero.saga().lacking(w, here == null ? -1 : here.info().site().id().value());
    }

    /** @return goods to deliver that are still to be bought, as people say it */
    static Line goods(Hero hero, Contract w) {
        return Line.of(lacking(hero, w) == 1 ? "dynasty.work.goods.one" : "dynasty.work.goods", lacking(hero, w), "@dynasty.good." + good(w));
    }

    private static Counter.Deal ask(Hero hero, SitePlan where, Contract w) {
        Campaign c = hero.campaign();
        return c.goods().stream().filter(g -> g.id().toString().equals(w.good())).findFirst()
                .map(g -> Counter.buy(c.settlement(where.info().site().id()), g, lacking(hero, w))).orElse(new Counter.Deal(0, 0));
    }

    /**
     * Where to buy what is still to be delivered: right here if possible, else where the notice hung, else as near as can be.
     *
     * @param hero who promised it
     * @param w a delivery
     * @return a place with a merchant who has enough of it; empty if there is none just now
     */
    static Optional<SitePlan> source(Hero hero, Contract w) {
        Campaign c = hero.campaign();
        SitePlan here = hero.here();
        SitePlan from = c.plan(new SettlementId(w.from()));
        Vec3 at = hero.player().position();
        Stream<SitePlan> near = c.land().plans().stream().sorted(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x() - at.x, p.info().site().z() - at.z)));
        return Stream.concat(Stream.of(Optional.ofNullable(here), Optional.of(from)).flatMap(Optional::stream), near)
                .filter(p -> !p.info().ruined() && ask(hero, p, w).units() >= lacking(hero, w) && Townsfolk.merchant(c, p).isPresent()).findFirst();
    }

    /** What to do about goods that are not in the pack yet, and what comes after. */
    private static Line errand(Hero hero, Contract w, long days) {
        String whom = payer(hero, w);
        String to = hero.name(new SettlementId(w.to()));
        return source(hero, w).map(p -> Line.of("dynasty.work.buy.text", goods(hero, w).nested(), p.info().name(), Gossip.money(ask(hero, p, w).pence()), whom, to, days, Gossip.money(w.pay())))
                .orElseGet(() -> Line.of("dynasty.work.buy.none", goods(hero, w).nested(), whom, to, days, Gossip.money(w.pay())));
    }

    /** Everything a notice on the board says: what it is about, what one would have to do, and what for. */
    private static Line notice(Hero hero, Contract w) {
        Line about = about(hero, w);
        // The errand of a delivery already says what it pays.
        String rest = lacking(hero, w) > 0 ? step(hero, w).nested() : Line.of("dynasty.work.notice.step", step(hero, w).nested(), terms(hero, w).nested()).nested();
        return Line.of("dynasty.work.notice", about.nested(), rest);
    }

    private static Line about(Hero hero, Contract w) {
        Tale t = Campaign.rules().tales().of(w).orElseThrow();
        Map<String, String> names = names(hero, w);
        if (!w.good().isEmpty()) {
            names.put("good", "@dynasty.good." + good(w) + ".plain");
        }
        return Line.fill(t.key() + ".text", t.text(), names);
    }

    /** What it pays and until when. */
    private static Line terms(Hero hero, Contract w) {
        long today = hero.campaign().sim().state().day();
        long days = Math.max(0, w.due() - today);
        if (w.isQuick(today)) {
            return Line.of("dynasty.work.terms.letter", Gossip.money(w.pay(today)), Gossip.money(w.pay()), days);
        }
        Line pay = Line.of("dynasty.work.terms", Gossip.money(w.pay()), days, payer(hero, w));
        return w.band() > 0 && !w.hasGuest() || w.kind() == Contract.Kind.ESCORT && w.left() > 0 && w.band() > 0
                ? Line.of("dynasty.work.terms.danger", pay.nested(), w.band() + (w.kind() == Contract.Kind.BOUNTY ? 1 : 0)) : pay;
    }

    /** What the journal says about work: what it is about, and what it pays. What to do is the step's to say. */
    static Line text(Hero hero, Contract w) {
        if (Campaign.rules().tales().of(w).isEmpty()) {
            return simply(hero, w);
        }
        return lacking(hero, w) > 0 || w.isReady() ? about(hero, w) : Line.of("dynasty.work.notice", about(hero, w).nested(), terms(hero, w).nested());
    }

    /** @return what to do next, and how much of it is left */
    static Line step(Hero hero, Contract w) {
        if (w.isReady()) {
            return pay(hero, w);
        }
        if (w.patron() >= 0 || lacking(hero, w) > 0) {
            return simply(hero, w);
        }
        String from = hero.name(new SettlementId(w.from()));
        String to = w.kind() == Contract.Kind.CLEAR ? "" : hero.name(new SettlementId(w.to()));
        String thing = Campaign.rules().tales().of(w).map(t -> Line.fill(t.key() + ".name", t.name(), Map.of()).nested()).orElse("");
        return switch (w.kind()) {
            case CLEAR -> Line.of("dynasty.work.step.clear", hideout(hero, w).name(), w.left());
            case DELIVER -> Line.of("dynasty.work.step.deliver", paymaster(hero, w).name(), to);
            case ESCORT -> Line.of("dynasty.work.step.escort", w.who(), to);
            case BOUNTY -> Line.of("dynasty.work.step.bounty", w.who(), from);
            case HUNT -> Line.of("dynasty.work.step.hunt", from, w.left());
            case SEARCH -> Line.of(w.band() > 0 ? "dynasty.work.step.search.band" : "dynasty.work.step.search", thing, from);
            case LETTER -> {
                Townsfolk.Addressee a = addressee(hero, w);
                yield Line.of("dynasty.work.step.letter", a.name(), "@dynasty.role." + a.role(), to);
            }
            case FORAGE -> Line.of("dynasty.work.step.forage", thing, from, w.left());
            case RESCUE -> Line.of(w.hasGuest() ? "dynasty.work.step.home" : "dynasty.work.step.rescue", w.who(), from);
            case WATCH -> Worksites.isRaided(hero, w) ? Line.of("dynasty.work.step.raid", w.left())
                    : Line.of(hero.campaign().isNight() ? "dynasty.work.step.watch.night" : "dynasty.work.step.watch", from, paymaster(hero, w).name());
        };
    }

    /**
     * @return where work that is neither a delivery nor a hideout is to be done; empty if the compass has to find the place, or
     * whoever pays, in some other way
     */
    static Optional<Vec3> where(Hero hero, Contract w) {
        if (w.isReady() || w.patron() >= 0) {
            return Optional.empty();
        }
        return switch (w.kind()) {
            case BOUNTY, HUNT, SEARCH, FORAGE, WATCH -> Optional.of(Worksites.mark(hero, w));
            case RESCUE -> w.hasGuest() ? Optional.empty() : Optional.of(Worksites.mark(hero, w));
            case LETTER -> {
                Campaign c = hero.campaign();
                var s = c.sim().map().site(new SettlementId(w.to()));
                Vec3 at = hero.player().position();
                if (Math.hypot(s.x() - at.x, s.z() - at.z) > c.plan(s.id()).reach() + 30) {
                    yield Optional.of(new Vec3(s.x(), at.y, s.z()));
                }
                var spot = addressee(hero, w).at();
                HumanoidNpc npc = Townsfolk.find(s.id(), addressee(hero, w).slot());
                yield Optional.of(npc != null ? npc.position() : new Vec3(spot.x() + 0.5, spot.y(), spot.z() + 0.5));
            }
            default -> Optional.empty();
        };
    }

    /** What lords' errands say, and work that was taken before notices had a tale. */
    private static Line simply(Hero hero, Contract w) {
        long days = Math.max(0, w.due() - hero.campaign().sim().state().day());
        if (lacking(hero, w) > 0) {
            return errand(hero, w, days);
        }
        if (w.patron() >= 0 && w.kind() == Contract.Kind.DELIVER) {
            return Line.of("dynasty.work.fetch.text", Townsfolk.styled(hero.campaign(), patron(hero, w)), hero.name(new SettlementId(w.to())), days, Gossip.money(w.pay()));
        }
        return switch (w.kind()) {
            case CLEAR -> w.isReady() ? pay(hero, w) : Line.of("dynasty.work.clear.text", w.left(), hero.name(new SettlementId(w.from())), days, Gossip.money(w.pay()), payer(hero, w));
            case DELIVER -> Line.of("dynasty.work.deliver.text", paymaster(hero, w).name(), hero.name(new SettlementId(w.to())), days, Gossip.money(w.pay()));
            case ESCORT -> w.isReady() ? pay(hero, w) : Line.of("dynasty.work.escort.text", w.who(), hero.name(new SettlementId(w.to())), days, Gossip.money(w.pay()), payer(hero, w));
            default -> step(hero, w);
        };
    }

    /** @return the lord who asked for it */
    static Lord patron(Hero hero, Contract w) {
        var state = hero.campaign().sim().state();
        return state.lords().get(state.clans().get(new ClanId(w.patron())).head());
    }

    static Townsfolk.Paymaster paymaster(Hero hero, Contract w) {
        return Townsfolk.paymaster(hero.campaign(), new SettlementId(w.payer()));
    }

    /** @return name of whoever pays for it */
    private static String payer(Hero hero, Contract w) {
        return w.patron() >= 0 ? Townsfolk.styled(hero.campaign(), patron(hero, w)) : paymaster(hero, w).name();
    }

    /** Where the pay waits, and with whom. */
    private static Line pay(Hero hero, Contract w) {
        if (w.patron() >= 0) {
            return Line.of("dynasty.work.pay_lord", Townsfolk.styled(hero.campaign(), patron(hero, w)), Gossip.money(w.pay()));
        }
        Townsfolk.Paymaster p = paymaster(hero, w);
        return Line.of("dynasty.work.pay", p.name(), "@dynasty.role." + p.role(), hero.name(new SettlementId(w.payer())), Gossip.money(w.pay()));
    }

    static PointOfInterest hideout(Hero hero, Contract w) {
        return hero.campaign().sim().map().pointsOfInterest().get(w.to());
    }

    /**
     * Work whose pay waits here. Goods have arrived when they are in the pack of somebody who has.
     *
     * @param hero who did it
     * @param patron house whose head one speaks to; null to ask for work from the board of the place one is in
     */
    static List<Contract> due(Hero hero, Clan patron) {
        SitePlan here = hero.here();
        List<Contract> theirs = hero.saga().contracts().stream().filter(w -> patron != null ? w.patron() == patron.id().value()
                : w.patron() < 0 && here != null && w.payer() == here.info().site().id().value()).toList();
        return hero.saga().payable(theirs);
    }

    /** @return goods somebody here is waiting for and the player does not have yet; empty if there are none */
    static Optional<Contract> awaited(Hero hero) {
        SitePlan here = hero.here();
        return hero.saga().contracts().stream().filter(w -> w.patron() < 0 && here != null && w.payer() == here.info().site().id().value() && lacking(hero, w) > 0).findFirst();
    }

    static void collect(Hero hero, Clan patron) {
        for (Contract w : due(hero, patron)) {
            if (w.kind() == Contract.Kind.DELIVER) {
                hero.saga().load(DynastyId.parse(w.good()).path(), -w.units());
            }
            settle(hero, w);
        }
    }

    /** Work is done and paid for. */
    private static void settle(Hero hero, Contract w) {
        long pay = w.pay(hero.campaign().sim().state().day());
        hero.saga().close(w);
        hero.saga().chronicle().did(Chronicle.Feat.WORK);
        // A village that is broke pays all the same: people dig up what they buried.
        hero.campaign().sim().apply(new StrategicCommand.Reward(new SettlementId(w.payer()), pay));
        hero.coin(pay);
        hero.notice("done", title(hero, w), Line.NONE);
        hero.renown(w.renown());
        hero.accomplish(Hero.WORK);
        Court.paid(hero, w);
        hero.hear("work:done");
    }

    /** One more of whatever the work is about is done. */
    static void advance(Hero hero, Contract w) {
        if (hero.saga().contracts().contains(w)) {
            if (w.fallen()) {
                hero.notice("work", title(hero, w), pay(hero, w));
            }
            hero.presence().refresh();
        }
    }

    /** What was asked for has been done in a conversation. Whoever gets a letter pays for it on the spot. */
    static void fulfil(Hero hero, Contract w) {
        if (!hero.saga().contracts().contains(w) || w.isReady()) {
            return;
        }
        if (w.kind() == Contract.Kind.LETTER) {
            settle(hero, w);
        } else {
            w.done();
            hero.notice("work", title(hero, w), pay(hero, w));
        }
        hero.presence().refresh();
    }

    /** A prisoner is cut loose, and walks home with the player. */
    static void free(Hero hero, Contract w) {
        if (!hero.saga().contracts().contains(w) || w.isReady() || w.hasGuest()) {
            return;
        }
        HumanoidNpc held = Worksites.person(hero, w);
        w.halfway();
        hero.company().guest(w, held);
        hero.notice("work", title(hero, w), step(hero, w));
        hero.presence().refresh();
    }

    /** Looks after deadlines and arrivals. */
    static void daily(Hero hero) {
        long today = hero.campaign().sim().state().day();
        Court.look(hero);
        for (Contract w : List.copyOf(hero.saga().contracts())) {
            if (!w.isReady() && w.due() < today) {
                hero.saga().close(w);
                hero.notice("lost", Line.of("dynasty.notice.work_late"), title(hero, w));
                Court.dropped(hero, w);
            }
        }
        SitePlan here = hero.here();
        if (here != null) {
            for (Contract w : hero.saga().contracts()) {
                if (w.hasGuest() && w.payer() == here.info().site().id().value()) {
                    w.done();
                    hero.notice("work", Line.of("dynasty.notice.arrived", w.who()), pay(hero, w));
                }
            }
        }
        if (hero.isMade() && hero.saga().payday(today)) {
            Court.daily(hero);
            hero.warpath().daily();
            var troops = Campaign.rules().troops();
            long wages = hero.saga().company().wages(troops);
            List<Follower> gone = hero.saga().company().payday(troops, hero.sheet());
            if (wages > 0) {
                hero.notice("coin", Line.of("dynasty.notice.wages", Gossip.money(wages)), Line.NONE);
            }
            gone.forEach(f -> hero.notice("lost", Line.of("dynasty.notice.deserted", f.name()), Line.of("dynasty.notice.deserted.text")));
        }
    }

    /** Work for the captain: a band lost one of its people. */
    static void struck(Hero hero, int band, boolean last) {
        for (Contract w : hero.saga().contracts()) {
            if (w.kind() != Contract.Kind.CLEAR || w.to() != band || w.isReady()) {
                continue;
            }
            boolean done = w.fallen();
            if (last) {
                w.done();
            }
            if (done || last) {
                hero.notice("work", title(hero, w), pay(hero, w));
            }
        }
    }
}
