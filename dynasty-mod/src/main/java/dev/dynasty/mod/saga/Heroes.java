package dev.dynasty.mod.saga;

import com.google.gson.JsonParseException;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Casting;
import dev.dynasty.combat.Outcome;
import dev.dynasty.combat.Role;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.Combatant;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.News;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.FieldBattle;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Retinue.Comrade;
import dev.dynasty.mod.stage.Sparring;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Perk;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.magic.Spell;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.SitePlan;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Everybody who plays, and what they wish for. */
public final class Heroes {
    private static final Map<UUID, Hero> HERE = new HashMap<>();
    /** Share of the purse that is gone when one wakes up after a defeat. */
    private static final double ROBBED = 0.1;

    private Heroes() {
    }

    /** Registers payloads and hooks into the server. */
    public static void register() {
        PayloadTypeRegistry.clientboundPlay().registerLarge(News.TYPE, News.CODEC, 1 << 21);
        PayloadTypeRegistry.clientboundPlay().register(ManaState.TYPE, ManaState.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Wish.TYPE, Wish.CODEC);
        Meals.register();
        Beds.register();
        ServerPlayNetworking.registerGlobalReceiver(Wish.TYPE, (wish, context) -> {
            Hero h = of(context.player());
            if (h != null) {
                grant(h, wish);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (CampaignManager.campaign() != null && server.tickRateManager().runsNormally()) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    of(p).tick();
                }
            }
        });
        ServerPlayerEvents.JOIN.register(p -> {
            Hero h = of(p);
            if (h != null) {
                h.harden(false);
                Meals.settle(h);
                h.presence().reset();
                if (!h.isMade()) {
                    arrive(h);
                    Topics.tell(p, new Topics.Scene("creation"));
                } else {
                    if (h.saga().horse().isEmpty()) {
                        // Campaigns from before everybody set out with a horse.
                        h.stable().first();
                    }
                    if (CampaignManager.tellRecovered()) {
                        h.notice("hint", Line.of("dynasty.notice.recovered"), Line.of("dynasty.notice.recovered.text"));
                    }
                }
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, now, alive) -> {
            if (!alive && of(now) instanceof Hero h) {
                wake(h);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Hero h = HERE.remove(handler.player.getUUID());
            if (h != null) {
                h.talk(null);
                h.belongings().close();
                h.company().disband();
                h.stable().away();
            }
            Law.forget(handler.player);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> HERE.clear());
    }

    /**
     * @param player a player
     * @return what the campaign knows about them; null outside a campaign
     */
    public static Hero of(ServerPlayer player) {
        Campaign c = CampaignManager.campaign();
        if (c == null) {
            return null;
        }
        Hero h = HERE.get(player.getUUID());
        if (h == null || h.player() != player || h.campaign() != c) {
            if (h != null) {
                h.belongings().close();
                h.company().disband();
            }
            h = new Hero(c, player);
            HERE.put(player.getUUID(), h);
        }
        return h;
    }

    /** @return everybody who is in the campaign just now */
    public static Iterable<Hero> all() {
        return java.util.List.copyOf(HERE.values());
    }

    /** The story opens on the road, with the village that is about to need somebody in sight. */
    private static void arrive(Hero h) {
        Campaign c = h.campaign();
        SettlementSite home = c.plan(c.homeland().home()).info().site();
        double best = Double.MAX_VALUE;
        BlockPos at = null;
        for (int i = 0; i < 360; i += 3) {
            for (int far = 44; far <= 76; far += 4) {
                int x = home.x() + (int) (Math.cos(Math.toRadians(i)) * far);
                int z = home.z() + (int) (Math.sin(Math.toRadians(i)) * far);
                boolean road = LiveLand.chunk(x >> 4, z >> 4).cover(LiveLand.column(x, z)).isRoad();
                double cost = Math.abs(far - 58) + (road ? 0 : 1000);
                if (cost < best) {
                    best = cost;
                    at = new BlockPos(x, 0, z);
                }
            }
        }
        BlockPos on = Footing.ground(c.level(), at.getX(), at.getZ());
        float yaw = (float) Math.toDegrees(Math.atan2(-(home.x() - on.getX()), home.z() - on.getZ()));
        h.player().teleportTo(c.level(), on.getX() + 0.5, on.getY(), on.getZ() + 0.5, java.util.Set.of(), yaw, 2, true);
    }

    /** A beaten wanderer wakes up in the nearest village, poorer but alive. */
    private static void wake(Hero h) {
        Meals.forget(h);
        h.harden(true);
        if (!h.isMade()) {
            return;
        }
        if (Law.captured(h)) {
            h.saga().mana(h.sheet().maxMana());
            return;
        }
        Campaign c = h.campaign();
        ServerPlayer p = h.player();
        SitePlan near = c.land().plans().stream().filter(s -> !s.info().ruined())
                .min(Comparator.comparingDouble(s -> Math.hypot(s.info().site().x() - p.getLastDeathLocation().map(g -> g.pos().getX()).orElse(0),
                        s.info().site().z() - p.getLastDeathLocation().map(g -> g.pos().getZ()).orElse(0)))).orElseThrow();
        SettlementSite s = near.info().site();
        BlockPos at = Footing.ground(c.level(), s.x() + 3, s.z() + 3);
        p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        long lost = (long) (h.sheet().purse() * ROBBED);
        h.sheet().pay(-lost);
        h.saga().mana(h.sheet().maxMana());
        h.company().rest();
        Topics.tell(p, new Topics.Scene("wake"));
        h.notice("lost", Line.of("dynasty.notice.woke", near.info().name()), Line.of("dynasty.notice.woke.text", Gossip.money(lost)));
    }

    // ---- wishes

    private static void grant(Hero h, Wish w) {
        if (w.kind() == Wish.Kind.BEGIN) {
            try {
                Creation c = Topics.GSON.fromJson(w.what(), Creation.class);
                if (c != null) {
                    if (!h.begin(c) && !h.isMade()) {
                        Topics.tell(h.player(), new Topics.Scene("creation"));
                    }
                }
            } catch (JsonParseException | NullPointerException e) {
                h.notice("lost", Line.of("dynasty.notice.creation"), Line.NONE);
            }
            return;
        }
        if (!h.isMade() || !h.player().isAlive()) {
            return;
        }
        Sheet sheet = h.sheet();
        switch (w.kind()) {
            case ANSWER -> {
                if (h.talk() != null) {
                    h.talk().answer(w.count());
                }
            }
            case CAST -> cast(h, w.count());
            case PICK -> sheet.pick(w.what());
            case ARRANGE -> {
                if (w.count() >= 0 && w.count() < Sheet.WHEEL && (w.what().isEmpty() || sheet.spells().contains(w.what()))) {
                    sheet.arrange(w.count(), w.what());
                }
            }
            case RAISE -> {
                for (Attribute a : Attribute.values()) {
                    if (a.key().equals(w.what()) && sheet.raise(a)) {
                        h.harden(false);
                    }
                }
            }
            case PERK -> {
                Perk p = Campaign.rules().perks().get(w.what());
                if (p != null) {
                    sheet.take(p);
                }
            }
            case FOLLOW -> {
                h.saga().quests().follow(w.what());
                h.presence().refresh();
            }
            case SEEK -> {
                h.saga().chronicle().seek(w.what());
                h.presence().refresh();
            }
            case ORDER -> {
                if (w.count() >= 0 && w.count() < Company.Order.values().length) {
                    Company.Order o = Company.Order.values()[w.count()];
                    h.saga().company().order(o);
                    h.notice("order", Line.of("dynasty.order." + o.name().toLowerCase(Locale.ROOT)), Line.NONE);
                }
            }
            case COMMAND -> {
                FieldBattle b = Battles.of(h.player());
                int colon = w.what().indexOf(':');
                if (b != null && colon > 0) {
                    b.order(h.player(), w.what().substring(0, colon), w.what().substring(colon + 1));
                }
            }
            case WHISTLE -> h.stable().whistle();
            case DISMISS -> h.saga().company().leave(w.count());
            case PROMOTE -> Counters.promote(h, w.count(), w.what());
            case BUY -> Counters.buy(h, w.what(), w.count());
            case SELL -> Counters.sell(h, w.what(), w.count());
            case SHOP -> Counters.ware(h, w.what());
            case FORGE -> Counters.better(h, w.what());
            case HIRE -> Counters.recruit(h, w.what());
            case ACCEPT -> Counters.accept(h, w.what());
            case ABANDON -> Counters.abandon(h, w.what());
            case DONE -> h.desk(null);
            case COUNSEL -> {
                Council.speak(h, w.what(), w.count());
                h.presence().answer();
            }
            case THRONE -> {
                Throne.order(h, w.what());
                h.presence().answer();
            }
            case RULE -> {
                Ledger.order(h, w.what());
                // Most orders are questions about a plot, and change nothing about the player.
                return;
            }
            default -> {
            }
        }
        h.sync();
    }

    private static void cast(Hero h, int slot) {
        if (slot < 0 || slot >= h.sheet().wheel().size() || h.player().isSpectator() || h.player().isPassenger()) {
            return;
        }
        Spell s = Campaign.rules().spells().get(h.sheet().wheel().get(slot));
        if (s == null || h.saga().mana() < h.gifts().cost(s)) {
            return;
        }
        Casting c = Magic.casting(s.id());
        Combat.of(h.player()).fighter().cast(c);
    }

    // ---- what fighting teaches

    /**
     * A blow was struck.
     *
     * @param attacker by whom; may be null
     * @param victim at whom
     * @param blow the blow
     * @param o what came of it
     * @param school discipline of the spell it was; null for a weapon
     */
    public static void struck(LivingEntity attacker, LivingEntity victim, Blow blow, Outcome o, Skill school) {
        if (CampaignManager.campaign() == null) {
            return;
        }
        Sparring.struck(attacker, victim, o);
        if (attacker instanceof ServerPlayer p && of(p).isMade() && victim instanceof LivingEntity && !(victim instanceof ServerPlayer)
                && o.result() == Outcome.Result.HIT && o.health() > 0) {
            WeaponClass type = Combat.of(p).fighter().loadout().weapon().type();
            if (school == null && (type != WeaponClass.BOW) != blow.missile()) {
                of(p).practise(Hero.skill(type), blow.heavy() ? 1.5 : 1);
            }
        }
        if (victim instanceof ServerPlayer p && of(p).isMade() && attacker != null) {
            Combatant c = Combat.of(p);
            if (c.fighter().loadout().shield().isPresent() || o.result() == Outcome.Result.PERFECT_BLOCK) {
                double worth = o.result() == Outcome.Result.PERFECT_BLOCK ? 1.6 : o.result() == Outcome.Result.BLOCKED ? 0.7 : 0;
                if (worth > 0) {
                    of(p).practise(Skill.SHIELD, worth);
                }
            }
        }
    }

    /**
     * Somebody fell by the hand of a player, one of their company or one of their spells.
     *
     * @param who who fell
     * @param by who did it; may be null
     * @return the player who can claim it; null if none can
     */
    public static Hero victor(HumanoidNpc who, LivingEntity by) {
        if (CampaignManager.campaign() == null) {
            return null;
        }
        if (by instanceof ServerPlayer p) {
            return of(p);
        }
        return by instanceof HumanoidNpc npc && npc.purpose() instanceof Comrade c ? c.hero() : who.getLastHurtByPlayer() instanceof ServerPlayer p ? of(p) : null;
    }

    /**
     * An enemy fell.
     *
     * @param who who fell
     * @param by who did it; may be null
     */
    public static void slain(HumanoidNpc who, LivingEntity by) {
        Hero h = victor(who, by);
        if (h == null || !h.isMade() || !who.mayBeStruck(h.player())) {
            return;
        }
        h.company().learn();
        h.saga().chronicle().did(Chronicle.Feat.FOES);
        if (who.role().side() != Role.Side.CROWN || who.service() != null) {
            // Nobody grows by cutting down a town's guards.
            h.beat(who.role().health(), by == h.player());
        }
        if (who.isOutlaw()) {
            h.coin(15 + (long) (who.role().health() * 0.5) + who.getRandom().nextInt(40));
        }
    }
}
