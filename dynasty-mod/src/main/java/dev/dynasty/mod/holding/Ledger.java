package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.holding.Boons;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.BuildingType;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.holding.Garrison;
import dev.dynasty.strategy.holding.Governor;
import dev.dynasty.strategy.holding.HoldingRules;
import dev.dynasty.strategy.holding.Matter;
import dev.dynasty.strategy.holding.MatterKind;
import dev.dynasty.strategy.holding.Policy;
import dev.dynasty.strategy.holding.Quote;
import dev.dynasty.strategy.holding.Stewardship;
import dev.dynasty.strategy.holding.Tidings;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.Skills;
import dev.dynasty.strategy.economy.TaxPolicy;
import dev.dynasty.strategy.sim.CommandResult;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;

/** The books of a player's holdings: what is written in them, and what the player orders with them open. */
public final class Ledger {
    /** Ticks after which an open book is brought up to date. */
    private static final int FRESH = 40;
    private static final int PEOPLE = 20;
    /** What a lord has to think of the player before they would look after a place for them. */
    private static final int TRUSTED = 40;
    private static final int CANDIDATES = 8;
    private static final int DAYS_KEPT = 7;
    /** Pence a soldier costs a day, half of which the crown bears in a town. */
    private static final int WAGE = 150;
    private static final String NOBODY = "none";
    private static final String LORD = "lord:";

    private static final Map<UUID, SettlementId> OPEN = new HashMap<>();
    private static final Map<UUID, Topics.Holding> TOLD = new HashMap<>();
    /** How much of its news each holding's lord has heard. */
    private static final Map<SettlementId, Integer> HEARD = new HashMap<>();

    private Ledger() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Ledger::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            if (CampaignManager.campaign() instanceof Campaign c && c.server() == s) {
                Builders.finish(c.level());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            OPEN.clear();
            TOLD.clear();
            HEARD.clear();
            Builders.clear();
            Inspector.clear();
            Keepers.clear();
            Beacons.clear();
            Draft.forget();
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> touched(pos));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || p.isSpectator()) {
                return InteractionResult.PASS;
            }
            touched(hit.getBlockPos());
            touched(hit.getBlockPos().relative(hit.getDirection()));
            if (hand == InteractionHand.MAIN_HAND && !p.isSecondaryUseActive() && world.getBlockState(hit.getBlockPos()).getBlock() instanceof AnvilBlock
                    && Heroes.of(p) instanceof Hero h && h.isMade() && inOwnSmithy(h, hit.getBlockPos())) {
                h.forge();
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    private static void touched(BlockPos at) {
        Campaign c = CampaignManager.campaign();
        if (c != null) {
            Inspector.touched(c, at);
        }
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || !server.tickRateManager().runsNormally()) {
            return;
        }
        int now = server.getTickCount();
        Builders.tick(c, c.level(), now);
        Inspector.tick(c, c.level(), now);
        if (now % PEOPLE == 0) {
            Keepers.tick(c);
            Beacons.tick(c, now);
            for (Hero h : Heroes.all()) {
                if (h.isMade()) {
                    news(h);
                }
            }
        }
        if (now % FRESH == 0) {
            for (Map.Entry<UUID, SettlementId> e : List.copyOf(OPEN.entrySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null || !(Heroes.of(p) instanceof Hero h) || !h.holds(e.getValue())) {
                    close(e.getKey());
                } else {
                    show(h, e.getValue(), false);
                }
            }
        }
    }

    private static void close(UUID player) {
        OPEN.remove(player);
        TOLD.remove(player);
    }

    // ---- what a smithy of one's own is good for

    /**
     * @param hero a player
     * @param at a settlement
     * @return whether they had a smithy put up there, or put one up themselves, and it is in order
     */
    public static boolean hasSmithy(Hero hero, SettlementId at) {
        Estate e = hero.campaign().sim().state().estates().get(at);
        return e != null && hero.holds(at) && e.has("smithy");
    }

    /**
     * @param hero who
     * @param at a settlement
     * @return whether they had a mage tower put up there, and it is in order
     */
    public static boolean hasTower(Hero hero, SettlementId at) {
        Estate e = hero.campaign().sim().state().estates().get(at);
        return e != null && hero.holds(at) && e.has("mage_tower");
    }

    private static boolean inOwnSmithy(Hero hero, BlockPos at) {
        return hero.campaign().sim().state().estates().values().stream().filter(e -> hero.holds(e.settlement()))
                .flatMap(e -> e.buildings().stream()).anyMatch(b -> b.stands() && b.function().equals("smithy") && b.box().has(at.getX(), at.getY(), at.getZ()));
    }

    // ---- governors

    /**
     * @param c campaign
     * @param companion name of a companion
     * @return the holding they govern; empty if none
     */
    public static Optional<SettlementId> governs(Campaign c, String companion) {
        return c.sim().state().estates().values().stream().map(Estate::settlement).filter(s -> Keepers.governs(c, s, companion)).findFirst();
    }

    /**
     * Has a companion come along again.
     *
     * @param hero whose
     * @param companion name
     */
    public static void recall(Hero hero, String companion) {
        Campaign c = hero.campaign();
        governs(c, companion).filter(hero::holds).ifPresent(at -> {
            c.sim().apply(new HoldingCommand.Appoint(at, Optional.empty()));
            back(hero, companion);
        });
    }

    private static void back(Hero hero, String companion) {
        CompanionProfile p = Campaign.rules().companions().get(companion);
        hero.saga().company().join(companion, p.name(), 0);
        hero.notice("company", Line.of("dynasty.notice.joined", p.name()), Line.of("dynasty.holding.recalled", p.name()));
        if (Keepers.governor(companion) != null) {
            hero.company().adopt(Keepers.governor(companion));
        }
    }

    private static void appoint(Hero hero, SettlementId at, String who) {
        Campaign c = hero.campaign();
        Optional<Governor> before = Optional.ofNullable(c.sim().state().estates().get(at)).flatMap(Estate::governor);
        if (before.map(Governor::who).orElse(NOBODY).equals(who)) {
            return;
        }
        Optional<Governor> next = candidates(hero, at).stream().filter(g -> g.who().equals(who)).findFirst();
        if (next.isEmpty() && !who.equals(NOBODY)) {
            return;
        }
        if (!c.sim().apply(new HoldingCommand.Appoint(at, next)).accepted()) {
            return;
        }
        before.filter(g -> !g.who().startsWith(LORD)).ifPresent(g -> back(hero, g.who()));
        next.ifPresent(g -> {
            // Whoever sits over the books of a castle does not walk behind its lord.
            List.copyOf(hero.saga().company().people()).stream().filter(f -> f.isCompanion() && f.kind().equals(who)).forEach(f -> hero.saga().company().leave(f.id()));
            hero.notice("crown", Line.of("dynasty.holding.appointed", g.name(), hero.name(at)), Line.of("dynasty.holding.appointed.text"));
        });
    }

    /** Companions who walk along, and lords of the same crown who think well enough of the player. */
    private static List<Governor> candidates(Hero hero, SettlementId at) {
        StateView world = hero.campaign().sim().state();
        List<Governor> out = new ArrayList<>();
        for (Follower f : hero.saga().company().people()) {
            if (f.isCompanion()) {
                CompanionProfile p = Campaign.rules().companions().get(f.kind());
                out.add(new Governor(p.id(), p.name(), new Skills(p.talents().getOrDefault("martial", 0), p.talents().getOrDefault("stewardship", 0),
                        p.talents().getOrDefault("diplomacy", 0), p.talents().getOrDefault("learning", 0))));
            }
        }
        Clan own = hero.clan();
        Set<String> busy = new HashSet<>();
        world.estates().values().stream().filter(e -> !e.settlement().equals(at)).forEach(e -> e.governor().ifPresent(g -> busy.add(g.who())));
        hero.saga().standing().acquaintances().keySet().stream().map(id -> world.lords().get(new LordId(id)))
                .filter(l -> l != null && l.alive() && own != null && !l.clan().equals(own.id()) && world.clans().get(l.clan()).kingdom().equals(own.kingdom()))
                .filter(l -> !world.kingdoms().get(own.kingdom()).ruler().equals(l.id()) && !busy.contains(LORD + l.id().value()) && hero.opinion(l.id()) >= TRUSTED)
                .sorted(Comparator.comparingInt((Lord l) -> hero.opinion(l.id())).reversed()).limit(CANDIDATES)
                .forEach(l -> out.add(new Governor(LORD + l.id().value(), l.name(), l.skills())));
        return out;
    }

    // ---- news from home

    private static void news(Hero hero) {
        for (Estate e : hero.campaign().sim().state().estates().values()) {
            if (!hero.holds(e.settlement())) {
                continue;
            }
            Integer heard = HEARD.put(e.settlement(), e.told());
            if (heard != null && heard < e.told()) {
                int fresh = Math.min(e.told() - heard, e.tidings().size());
                for (Tidings t : e.tidings().subList(e.tidings().size() - fresh, e.tidings().size())) {
                    Line text = tidings(t);
                    String icon = switch (t.kind()) {
                        case BUILT, MENDED -> "done";
                        case BROKEN, UNREST, UNPAID -> "lost";
                        case ASKED -> "quest";
                        case SETTLED -> "place";
                    };
                    hero.notice(icon, Line.of("dynasty.holding.news." + t.kind().key(), hero.name(e.settlement())), text);
                }
            }
        }
    }

    private static Line tidings(Tidings t) {
        return switch (t.kind()) {
            case BUILT, BROKEN, MENDED -> Line.of("dynasty.holding.tidings." + t.kind().key(), "@dynasty.building." + t.args().get(0));
            case ASKED -> Line.of("dynasty.matter." + t.args().get(0));
            case SETTLED -> Line.of("dynasty.matter." + t.args().get(0) + "." + t.args().get(1) + "." + t.args().get(2));
            case UNREST, UNPAID -> Line.of("dynasty.holding.tidings." + t.kind().key());
        };
    }

    // ---- what the player wishes

    /**
     * Opens the books.
     *
     * @param hero whose
     * @param at of which holding; null for the one they are in, or the first they have
     */
    public static void open(Hero hero, SettlementId at) {
        List<Settlement> land = hero.land();
        if (land.isEmpty()) {
            hero.notice("hint", Line.of("dynasty.holding.none"), Line.of("dynasty.holding.none.text"));
            return;
        }
        SitePlan here = hero.here();
        SettlementId which = at != null && hero.holds(at) ? at : here != null && hero.holds(here.info().site().id()) ? here.info().site().id()
                : land.stream().max(Comparator.comparingInt((Settlement s) -> s.type().weight())).orElseThrow().id();
        OPEN.put(hero.player().getUUID(), which);
        show(hero, which, true);
    }

    private static void show(Hero hero, SettlementId at, boolean open) {
        Topics.Holding page = page(hero, at, open);
        if (open || !page.equals(TOLD.get(hero.player().getUUID()))) {
            Topics.tell(hero.player(), page);
        }
        TOLD.put(hero.player().getUUID(), page(hero, at, false));
    }

    /**
     * Does what a player ordered from the books. Nothing of it is taken on trust.
     *
     * @param hero who
     * @param order a verb and what it is about, separated by blanks
     */
    public static void order(Hero hero, String order) {
        String[] w = order.split(" ");
        try {
            switch (w[0]) {
                case "open" -> open(hero, w.length > 1 ? new SettlementId(Integer.parseInt(w[1])) : null);
                case "close" -> close(hero.player().getUUID());
                case "draft" -> draft(hero, w[1], Integer.parseInt(w[2]));
                default -> {
                    SettlementId at = new SettlementId(Integer.parseInt(w[1]));
                    if (hero.holds(at)) {
                        rule(hero, at, w);
                    }
                }
            }
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            // Only a client that is not ours writes orders nobody can read.
            dev.dynasty.mod.DynastyMod.LOG.debug("Unreadable order '{}'", order, e);
        }
    }

    private static void rule(Hero hero, SettlementId at, String[] w) {
        Campaign c = hero.campaign();
        SitePlan here = hero.here();
        boolean there = here != null && here.info().site().id().equals(at);
        Estate e = c.sim().state().estates().get(at);
        // A governor reads letters. Without one, somebody has to come and say it.
        if (!there && (e == null || e.governor().isEmpty())) {
            refuse(hero, "away");
            return;
        }
        switch (w[0]) {
            case "tax" -> c.sim().apply(new StrategicCommand.SetTaxPolicy(at, TaxPolicy.valueOf(upper(w[2]))));
            case "garrison" -> c.sim().apply(new HoldingCommand.Man(at, Garrison.valueOf(upper(w[2]))));
            case "policy" -> c.sim().apply(new HoldingCommand.Order(at, Policy.valueOf(upper(w[2])), w[3].equals("on")));
            case "decide" -> done(hero, c.sim().apply(new HoldingCommand.Decide(at, Integer.parseInt(w[2]))));
            case "govern" -> appoint(hero, at, w[2]);
            default -> {
                if (!there) {
                    refuse(hero, "away");
                } else {
                    onSite(hero, at, here, w);
                }
            }
        }
        if (OPEN.containsKey(hero.player().getUUID())) {
            show(hero, at, false);
        }
    }

    private static String upper(String s) {
        return s.toUpperCase(Locale.ROOT);
    }

    private static void onSite(Hero hero, SettlementId at, SitePlan here, String[] w) {
        Campaign c = hero.campaign();
        switch (w[0]) {
            case "fill" -> fill(hero, Math.min(Long.parseLong(w[2]), hero.sheet().purse()));
            case "draw" -> hero.tithe();
            case "store" -> {
                int units = Stockpile.store(hero, at, w[2]);
                if (units > 0) {
                    hero.sync();
                    hero.notice("done", Line.of("dynasty.holding.stored", units, "@dynasty.good." + w[2]), Line.NONE);
                }
            }
            case "strike" -> {
                Building b = c.sim().state().estates().get(at).building(Integer.parseInt(w[2])).orElse(null);
                if (b != null && done(hero, c.sim().apply(new HoldingCommand.Strike(at, b.id()))) && !b.byHand()) {
                    Builders.wreck(c, at, b);
                }
            }
            case "site" -> site(hero, here, w);
            case "raise" -> raise(hero, at, here, w);
            case "enter" -> enter(hero, at, here, w);
            default -> throw new IllegalArgumentException(w[0]);
        }
    }

    private static boolean fill(Hero hero, long pence) {
        if (pence <= 0 || !hero.sheet().pay(-pence)) {
            return false;
        }
        hero.campaign().sim().apply(new StrategicCommand.FillChest(hero.clan().id(), pence));
        hero.sync();
        return true;
    }

    private static boolean done(Hero hero, CommandResult r) {
        if (r instanceof CommandResult.Rejected no) {
            refuse(hero, no.reason());
        }
        return r.accepted();
    }

    private static void refuse(Hero hero, String no) {
        hero.notice("lost", Line.of("dynasty.holding.no"), Line.of("dynasty.holding.no." + no));
    }

    // ---- building

    private static void draft(Hero hero, String plan, int turns) {
        SitePlan here = hero.here();
        if (here == null || rules(hero).buildings().values().stream().noneMatch(t -> t.plans(here.info().site().type()).containsKey(plan))) {
            return;
        }
        Draft d = Draft.of(hero.campaign().server(), plan, turns, here.look());
        Set<BlockPos> full = new HashSet<>();
        d.blocks().stream().filter(l -> Block.isShapeFullBlock(l.state().getOcclusionShape())).forEach(l -> full.add(l.at()));
        List<Integer> cells = new ArrayList<>();
        List<Integer> colours = new ArrayList<>();
        for (Draft.Laid l : d.blocks()) {
            boolean seen = false;
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                seen |= !full.contains(l.at().relative(side));
            }
            if (seen) {
                cells.add(l.at().getX() | l.at().getY() << 8 | l.at().getZ() << 16);
                colours.add(l.state().getMapColor(hero.campaign().level(), BlockPos.ZERO).col);
            }
        }
        Topics.tell(hero.player(), new Topics.Draft(plan, d.turns(), d.plan().sizeX(d.turns()), d.plan().height(), d.plan().sizeZ(d.turns()), d.plan().sink(), cells, colours));
    }

    /** {@code site <holding> <function> <plan> <x> <z> <turns>}: is there room? */
    private static void site(Hero hero, SitePlan here, String[] w) {
        int x = Integer.parseInt(w[4]);
        int z = Integer.parseInt(w[5]);
        int turns = Integer.parseInt(w[6]) & 3;
        BuildingType type = planned(hero, here, w[2], w[3]);
        Plots.Verdict v = look(hero, here, type, w[3], turns, x, z);
        Topics.tell(hero.player(), new Topics.Verdict(w[3], x, z, turns, v.box().y0(), v.no()));
    }

    private static BuildingType planned(Hero hero, SitePlan here, String function, String plan) {
        return rules(hero).building(function).filter(t -> t.plans(here.info().site().type()).containsKey(plan)).orElseThrow(() -> new IllegalArgumentException(plan));
    }

    private static Plots.Verdict look(Hero hero, SitePlan here, BuildingType type, String plan, int turns, int x, int z) {
        Draft d = Draft.of(hero.campaign().server(), plan, turns, here.look());
        // Nobody plans what they cannot see, and looking further would load the land there.
        if (Math.hypot(x - hero.player().getX(), z - hero.player().getZ()) > 96) {
            return new Plots.Verdict("far", d.box(x, hero.player().getBlockY(), z));
        }
        return Plots.look(hero.campaign(), hero.campaign().level(), here, type.id(), d, x, z);
    }

    /** {@code raise <holding> <function> <plan> <x> <z> <turns> <crew>} */
    private static void raise(Hero hero, SettlementId at, SitePlan here, String[] w) {
        Campaign c = hero.campaign();
        int turns = Integer.parseInt(w[6]) & 3;
        int crew = Integer.parseInt(w[7]);
        BuildingType type = planned(hero, here, w[2], w[3]);
        Plots.Verdict v = look(hero, here, type, w[3], turns, Integer.parseInt(w[4]), Integer.parseInt(w[5]));
        if (!v.no().isEmpty()) {
            refuse(hero, v.no());
            return;
        }
        if (!Stewardship.CREWS.contains(crew)) {
            return;
        }
        // What the chest cannot pay comes out of the lord's own purse, if there is enough in both.
        long total = c.sim().stewardship().quote(c.sim().state(), at, type, w[3], crew).total();
        long lack = total - hero.clan().treasury();
        HoldingCommand.Raise order = new HoldingCommand.Raise(at, type.id(), w[3], v.box(), turns, crew);
        if (lack > 0 && lack > hero.sheet().purse()) {
            refuse(hero, "coin");
            return;
        }
        // As long as the purse allows it, the chest keeps what wages and upkeep will need.
        long share = Math.min(Math.min(total, hero.sheet().purse()), lack + reserve(hero));
        if (share > 0) {
            fill(hero, share);
        }
        if (done(hero, c.sim().apply(order))) {
            hero.notice("place", Line.of("dynasty.holding.begun", "@dynasty.building." + type.id()), Line.of("dynasty.holding.begun.text"));
            c.level().playSound(null, hero.player(), DynastySounds.UI_PLACE, SoundSource.PLAYERS, 1, 1);
        }
    }

    /** {@code enter <holding> <function> <x> <y> <z> <x> <y> <z>}: a building the player put up themselves. */
    private static void enter(Hero hero, SettlementId at, SitePlan here, String[] w) {
        Campaign c = hero.campaign();
        BuildingType type = rules(hero).building(w[2]).orElseThrow(() -> new IllegalArgumentException(w[2]));
        BlockPos a = new BlockPos(Integer.parseInt(w[3]), Integer.parseInt(w[4]), Integer.parseInt(w[5]));
        BlockPos b = new BlockPos(Integer.parseInt(w[6]), Integer.parseInt(w[7]), Integer.parseInt(w[8]));
        if (!a.closerToCenterThan(hero.player().position(), 96) || !b.closerToCenterThan(hero.player().position(), 96)) {
            refuse(hero, "far");
            return;
        }
        register(hero, at, here, type, a, b);
    }

    /**
     * Enters a building that somebody put up themselves, if it is one.
     *
     * @param hero whose
     * @param at holding
     * @param here its plan
     * @param type what it is meant to be
     * @param a one corner
     * @param b the corner across from it
     * @return whether it was entered
     */
    static boolean register(Hero hero, SettlementId at, SitePlan here, BuildingType type, BlockPos a, BlockPos b) {
        Campaign c = hero.campaign();
        Plots.Verdict v = Plots.mark(c, c.level(), here, type.id(), a, b);
        if (!v.no().isEmpty()) {
            refuse(hero, v.no());
            return false;
        }
        Map<String, Integer> lacks = dev.dynasty.strategy.holding.Survey.of(v.box(), Fittings.of(c.level())).missing(type);
        if (!lacks.isEmpty()) {
            hero.notice("lost", Line.of("dynasty.holding.unfinished", "@dynasty.building." + type.id()), lacks(lacks));
            return false;
        }
        return done(hero, c.sim().apply(new HoldingCommand.Register(at, type.id(), v.box())));
    }

    /** The first few things that are missing, as a sentence. */
    private static Line lacks(Map<String, Integer> lacks) {
        List<String> parts = lacks.entrySet().stream().limit(3).map(e -> Line.of("dynasty.fitting.count", e.getValue(), "@dynasty.fitting." + e.getKey()).nested()).toList();
        return Line.of("dynasty.holding.lacks." + parts.size(), parts.toArray());
    }

    // ---- the page

    private static HoldingRules rules(Hero hero) {
        return hero.campaign().sim().stewardship().rules();
    }

    private static Map<String, Double> effects(Boons b) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (var boon : dev.dynasty.strategy.holding.Boon.values()) {
            double v = b.get(boon);
            if (v != 0) {
                out.put(boon.key(), Math.round(v * 1000) / 1000.0);
            }
        }
        return out;
    }

    private static Topics.Holding page(Hero hero, SettlementId at, boolean open) {
        Campaign c = hero.campaign();
        StateView world = c.sim().state();
        Stewardship rule = c.sim().stewardship();
        Settlement s = world.settlements().get(at);
        Estate e = world.estates().get(at);
        SitePlan here = hero.here();
        boolean there = here != null && here.info().site().id().equals(at);
        long food = c.sim().content().goods().stream().filter(g -> g.isFood()).mapToLong(g -> (long) (s.market().stock().get(g) * g.nutrition())).sum() / dev.dynasty.strategy.economy.Market.UNIT;
        Boons sum = rule.boons(world, at);
        List<Topics.Place> places = hero.land().stream().map(x -> new Topics.Place(x.id().value(), x.name(), Townsfolk.zone(c.plan(x.id())))).toList();
        List<Topics.Order> policies = new ArrayList<>();
        rules(hero).policies().forEach((p, t) -> policies.add(new Topics.Order(p.key(), e != null && e.policies().contains(p), t.price() * s.population() / 100, effects(t.boons()))));
        List<Topics.Official> can = candidates(hero, at).stream().map(g -> official(hero, g)).toList();
        return new Topics.Holding(open, at.value(), s.name(), Townsfolk.zone(c.plan(at)), places, there,
                (int) Math.round(s.prosperity()), (int) Math.round(s.loyalty()), (int) Math.round(s.security()), s.population(),
                (int) (c.sim().map().site(at).capacity() + sum.get(dev.dynasty.strategy.holding.Boon.ROOM)), s.garrison(), Stewardship.garrison(world, s, sum),
                (int) (food / Math.max(1, s.population() + s.garrison())), hero.clan().treasury(), hero.sheet().purse(), rule.upkeep(world, at),
                effects(sum), s.tax().name().toLowerCase(Locale.ROOT), (e == null ? Garrison.FULL : e.garrison()).name().toLowerCase(Locale.ROOT), policies,
                e == null ? null : e.governor().map(g -> official(hero, g)).orElse(null), can,
                e == null ? List.of() : e.buildings().stream().map(b -> building(c, at, b)).toList(), Stewardship.SITES,
                rules(hero).buildings().values().stream().filter(t -> t.most(s.type()) > 0).map(t -> project(c, s, e, t)).toList(),
                Stockpile.rows(hero, e), e == null ? null : e.matter().map(m -> matter(c, e, m)).orElse(null),
                e == null ? List.of() : e.tidings().reversed().stream().map(t -> new Topics.Told(t.day(), t.kind().key(), tidings(t))).toList());
    }

    private static Topics.Official official(Hero hero, Governor g) {
        boolean lord = g.who().startsWith(LORD);
        return new Topics.Official(g.who(), g.name(), lord ? Line.of("dynasty.holding.lord", hero.opinion(new LordId(Integer.parseInt(g.who().substring(LORD.length()))))) : Line.of("dynasty.holding.companion"),
                Map.of("martial", g.skills().martial(), "stewardship", g.skills().stewardship(), "diplomacy", g.skills().diplomacy(), "learning", g.skills().learning()), effects(g.boons()));
    }

    private static Topics.House building(Campaign c, SettlementId at, Building b) {
        Box x = b.box();
        double now = Builders.hour(c);
        return new Topics.House(b.id(), b.function(), b.state().name().toLowerCase(Locale.ROOT), b.byHand(), (int) Math.round(100 * b.progress(now)),
                (int) Math.ceil(Math.max(0, b.begun() + b.hours() - now)), (x.x0() + x.x1()) / 2, (x.z0() + x.z1()) / 2,
                b.state() == Building.State.BROKEN ? new TreeMap<>(Inspector.lacking(new Builders.Key(at, b.id()))) : Map.of());
    }

    private static Topics.Project project(Campaign c, Settlement s, Estate e, BuildingType t) {
        List<Topics.Plan> plans = t.plans(s.type()).keySet().stream().map(p -> {
            List<Topics.Crew> crews = new ArrayList<>();
            Quote usual = null;
            for (int crew : Stewardship.CREWS) {
                Quote q = c.sim().stewardship().quote(c.sim().state(), s.id(), t, p, crew);
                crews.add(new Topics.Crew(crew, q.wages(), q.hours()));
                usual = q;
            }
            return new Topics.Plan(p, usual.goods(), usual.fromStores(), usual.lacking(), usual.materials(), crews);
        }).toList();
        return new Topics.Project(t.id(), e == null ? 0 : e.count(t.id()), t.most(s.type()), t.upkeep(), effects(t.boons()), t.needs(), plans);
    }

    private static Topics.Matter matter(Campaign c, Estate e, Matter m) {
        MatterKind kind = rules(c).matters().get(m.kind());
        Stewardship rule = c.sim().stewardship();
        List<Topics.Option> options = kind.choices().stream().map(o -> {
            List<Double> odds = rule.odds(c.sim().state(), e, o);
            double well = 0;
            boolean risky = o.outcomes().size() > 1;
            for (int i = 0; i < odds.size(); i++) {
                well += o.outcomes().get(i).good() ? odds.get(i) : 0;
            }
            return new Topics.Option(o.id(), o.coin(), o.goods(), o.skill(), risky ? (int) Math.round(100 * well) : -1, rule.refusal(c.sim().state(), e, o));
        }).toList();
        return new Topics.Matter(m.kind(), (int) Math.max(0, Matter.PATIENCE - (c.sim().state().day() - m.day())), options);
    }

    private static HoldingRules rules(Campaign c) {
        return c.sim().stewardship().rules();
    }

    /**
     * @param hero whose
     * @return pence that have to stay in the chest, so that soldiers and buildings are paid for a week
     */
    public static long reserve(Hero hero) {
        var world = hero.campaign().sim().state();
        return hero.land().stream().mapToLong(s -> DAYS_KEPT * (s.garrison() * WAGE / 2L + hero.campaign().sim().stewardship().upkeep(world, s.id()))).sum();
    }
}
