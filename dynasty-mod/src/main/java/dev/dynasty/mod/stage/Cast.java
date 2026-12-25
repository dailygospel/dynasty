package dev.dynasty.mod.stage;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.RoutineGoal;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.vault.Crown;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Sundered;
import dev.dynasty.terrain.people.Stop.Rest;
import dev.dynasty.terrain.people.Stop;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** People and things that are only there while a story needs them. */
public final class Cast {
    private static final int CHECK = 20;
    private static final double COME = 64;
    private static final double GO = 110;
    private static final String VESPER = "Ismere Vesper";

    /**
     * One part in a story.
     *
     * @param name for finding it again
     * @param due whether the story needs it just now
     * @param where the place it belongs to
     * @param enter puts it there
     */
    record Part(String name, Predicate<Campaign> due, Function<Campaign, Vec3> where, Function<Campaign, Entity> enter) {
    }

    private static final Map<String, Entity> HERE = new HashMap<>();
    /** Whose seat, bench or counter is whose as long as they are there. */
    private static final Map<HumanoidNpc, Spot> PLACES = new HashMap<>();
    private static List<Part> all;
    private static final List<Part> PARTS = List.of(
            new Part("journal", c -> any(h -> h.value("quest:bell") == 1), c -> Marks.where(c, "chapel"),
                    c -> thing(c, Marks.where(c, "chapel"), "journal", "journal")),
            new Part("seal", c -> c.marks().contains("rook_dead") && any(h -> h.value("quest:bell") == 4), c -> Marks.where(c, "rook"), c -> {
                Vec3 at = Marks.where(c, "rook");
                BlockPos g = Footing.ground(c.level(), (int) Math.floor(at.x) + 2, (int) Math.floor(at.z));
                return thing(c, Vec3.atBottomCenterOf(g), "seal_half", "seal");
            }),
            new Part("hob", c -> true, c -> Vec3.atBottomCenterOf(Grounds.green(c)), Cast::hob),
            new Part("grain", c -> any(h -> h.value("quest:arrival") == 5), c -> Marks.where(c, "thieves"), c -> {
                BlockPos fire = Grounds.thieves(c);
                Vec3 by = Vec3.atBottomCenterOf(Footing.ground(c.level(), fire.getX() + 1, fire.getZ() + 3));
                return Keepsake.lay(c.level(), by, null, new ItemStack(Items.BUNDLE), "grain");
            }),
            new Part("roll", c -> any(h -> h.value("quest:names") == 2 && h.value("quest:bell") != 1), c -> Marks.where(c, "chapel"),
                    c -> thing(c, Marks.where(c, "chapel"), "journal", "roll")),
            companion("isolde", "town", "town/inn", "seat", "sit", Rest.SIT),
            companion("brannoc", "village", "village/barn", "bench", "work_counter", Rest.STAND),
            companion("esmeray", "town", "town/guild_hall", "bench", "work_counter", Rest.STAND),
            companion("evander", "town", "town/church", "seat", "sit", Rest.SIT),
            new Part("cael", c -> any(h -> h.value("quest:unpaid") == 2 || h.value("flag:cael_comes") > 0 && h.value("done:unpaid") == 0), c -> Marks.where(c, "cael"),
                    c -> person(c, "commoner", "Cael", "cael", Marks.spot(c.plan(c.homeland().home()), "longhouse", "floor").orElseThrow(), "work_sweep", Rest.STAND)),
            shard("shard_vault", "twelve", 1, Sundered.IMPERIAL),
            shard("shard_barrow", "twelve", 3, Sundered.BARROW),
            shard("shard_well", "heads", 2, Sundered.WELL),
            new Part("shard_lord", c -> any(h -> h.value("quest:heads") == 1 && h.holds(c.homeland().castle())), Cast::highChair,
                    c -> thing(c, highChair(c), "crown_shard", "shard_lord")),
            new Part("vesper", c -> any(h -> h.value("quest:twelve") == 4), c -> Marks.point(Crown.step(c, Sundered.BARROW)),
                    c -> person(c, "vesper", VESPER, "vesper", Crown.beside(Crown.step(c, Sundered.BARROW), 2, 1), "", Rest.STAND)),
            new Part("vesper_archive", c -> Crown.isWon(c, Sundered.ARCHIVE) && any(h -> h.value("quest:heads") == 4), c -> Marks.point(Crown.end(c, Sundered.ARCHIVE)), Cast::archivist),
            new Part("vesper_door", c -> any(h -> h.value("flag:vesper_ally") > 0 && (h.value("quest:thirteenth") == 3 || h.value("quest:thirteenth") == 4)), c -> Marks.point(Crown.step(c, Sundered.HEART)),
                    c -> person(c, "vesper", VESPER, "vesper", Crown.beside(Crown.step(c, Sundered.HEART), 3, 1), "", Rest.STAND)),
            new Part("vesper_well", c -> any(h -> h.value("flag:crown_vesper") > 0 || h.value("flag:vesper_ally") > 0 && h.value("quest:thirteenth") == 5), c -> Marks.point(Crown.end(c, Sundered.HEART)),
                    c -> person(c, "vesper", VESPER, "vesper", Crown.beside(Crown.end(c, Sundered.HEART), 3, 2), "sit", Rest.SIT)),
            new Part("heart_crown", c -> Crown.isWon(c, Sundered.HEART) && any(h -> h.value("quest:thirteenth") == 5), c -> Marks.point(Crown.end(c, Sundered.HEART)),
                    c -> thing(c, Marks.point(Crown.end(c, Sundered.HEART)), "crown_of_ley", "crown")),
            new Part("odo", c -> any(h -> h.value("flag:found_odo") > 0 && (h.value("quest:bell") == 10 || h.value("done:bell") > 0)),
                    c -> Marks.where(c, "chapel"), c -> person(c, "odo", "Odo", "odo",
                    Marks.spot(c.plan(c.homeland().home()), "chapel", "seat").orElseThrow(), "sit", Rest.SIT)));

    private Cast() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Cast::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            HERE.clear();
            PLACES.clear();
        });
    }

    /**
     * @param name one of the parts
     * @return who or what plays it just now; null if it is not on
     */
    static Entity here(String name) {
        Entity e = HERE.get(name);
        return e == null || e.isRemoved() ? null : e;
    }

    /**
     * @param at a place somebody would like to be in
     * @return whether somebody a story needs is there already
     */
    public static boolean isTaken(Spot at) {
        PLACES.keySet().removeIf(Entity::isRemoved);
        return PLACES.values().stream().anyMatch(s -> s.x() == at.x() && s.y() == at.y() && s.z() == at.z());
    }

    /**
     * @param test a question
     * @return whether the answer is yes for anybody who plays
     */
    static boolean any(Predicate<Hero> test) {
        for (Hero h : Heroes.all()) {
            if (h.isMade() && test.test(h)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Somebody takes what lies there. It will not lie there a second time.
     *
     * @param player who
     * @param what what
     */
    public static void took(ServerPlayer player, Keepsake what) {
        Hero h = Heroes.of(player);
        if (h != null) {
            HERE.entrySet().stream().filter(e -> e.getValue() == what).map(e -> Campaign.rules().scenes().parts().get(e.getKey())).filter(Objects::nonNull)
                    .forEach(p -> h.saga().flags().add(p.taken()));
        }
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0) {
            return;
        }
        ServerLevel level = c.level();
        if (all == null) {
            all = new ArrayList<>(PARTS);
            all.addAll(Scenery.parts());
        }
        for (Part p : all) {
            Entity e = HERE.get(p.name);
            if (e != null && e.isRemoved()) {
                HERE.remove(p.name);
                e = null;
            }
            boolean due = p.due.test(c);
            if (e == null && due) {
                Vec3 at = p.where.apply(c);
                if (at != null && Footing.near(level, at, COME) && level.isPositionEntityTicking(BlockPos.containing(at))) {
                    HERE.put(p.name, p.enter.apply(c));
                }
            } else if (e != null && !(e instanceof HumanoidNpc npc && npc.partner() != null)
                    && (!due && (e instanceof Keepsake || Footing.unseen(level, e.position())) || !Footing.near(level, e.position(), GO))) {
                e.discard();
                HERE.remove(p.name);
            }
        }
    }

    /** Somebody who waits in a place of their own until a player asks them along. */
    private static Part companion(String id, String town, String building, String kind, String clip, Rest rest) {
        Function<Campaign, Spot> spot = c -> Marks.spot(c.plan(town.equals("town") ? c.homeland().town() : c.homeland().home()), building, kind).orElseThrow();
        return new Part(id, c -> !any(h -> h.value("companion:" + id) > 0 || h.value("governs:" + id) > 0), c -> Marks.point(spot.apply(c)),
                c -> person(c, id, Campaign.rules().companions().get(id).name(), id, spot.apply(c), clip, rest));
    }

    /** A shard lies where whoever kept it fell. */
    private static Part shard(String name, String quest, int stage, Sundered where) {
        return new Part(name, c -> Crown.isWon(c, where) && any(h -> h.value("quest:" + quest) == stage), c -> Marks.point(Crown.end(c, where)),
                c -> thing(c, Marks.point(Crown.end(c, where)), "crown_shard", name));
    }

    /** Where whoever holds the first castle sits; anywhere in its keep if there is no such thing. */
    private static Vec3 highChair(Campaign c) {
        SitePlan plan = c.plan(c.homeland().castle());
        return Marks.spot(plan, "keep", "throne").or(() -> Marks.spot(plan, "great_hall", "throne")).or(() -> Marks.spot(plan, "great_hall", "seat")).map(Marks::point).orElseGet(() -> Marks.where(c, "keep"));
    }

    /** Her papers are safe, and so is she, until somebody thinks otherwise. */
    private static HumanoidNpc archivist(Campaign c) {
        Spot at = Crown.beside(Crown.end(c, Sundered.ARCHIVE), 0, 2);
        HumanoidNpc npc = stand(c, "vesper", VESPER, Footing.on(c.level(), at), at.yaw());
        npc.setOpen(true);
        npc.setPermanentlyInvulnerable(true);
        npc.give(new Duellist("vesper", null, "vesper_beaten", h -> h.value("quest:heads") == 4), null);
        npc.setHomeTo(new BlockPos(at.x(), at.y(), at.z()), 12);
        c.level().addFreshEntity(npc);
        return npc;
    }

    static Keepsake thing(Campaign c, Vec3 at, String item, String topic) {
        return Keepsake.lay(c.level(), at, null, prop(item), topic);
    }

    /**
     * @param item name of an item; without a namespace it is one of ours, be it a weapon or a block
     * @return one of it; empty if there is no such thing
     */
    static ItemStack prop(String item) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(item.contains(":") ? Identifier.parse(item) : DynastyMod.id(item)));
    }

    private static HumanoidNpc hob(Campaign c) {
        BlockPos at = Footing.ground(c.level(), Grounds.green(c).getX(), Grounds.green(c).getZ());
        return person(c, "hob", "Hob", new Sparring(), new Spot(at.getX(), at.getY(), at.getZ(), 0), "", Rest.STAND);
    }

    private static HumanoidNpc person(Campaign c, String role, String name, String dialogue, Spot at, String clip, Rest rest) {
        return person(c, role, name, new Purpose() {
            @Override
            public String talk(HumanoidNpc who, ServerPlayer player) {
                return dialogue;
            }
        }, at, clip, rest);
    }

    static HumanoidNpc person(Campaign c, String role, String name, Purpose why, Spot at, String clip, Rest rest) {
        Stop stop = new Stop(at, Optional.empty(), clip, rest);
        HumanoidNpc npc = stand(c, role, name, Footing.on(c.level(), at), at.yaw());
        npc.pose(clip, rest);
        npc.setOpen(true);
        npc.setPermanentlyInvulnerable(true);
        npc.give(why, new RoutineGoal(npc, () -> stop));
        c.level().addFreshEntity(npc);
        PLACES.put(npc, at);
        return npc;
    }

    /**
     * @param c campaign
     * @param role who they are
     * @param name what they are called; may be empty
     * @param at where
     * @param yaw which way they look
     * @return the person, not yet in the world
     */
    public static HumanoidNpc stand(Campaign c, String role, String name, Vec3 at, float yaw) {
        HumanoidNpc npc = DynastyEntities.person(role).create(c.level(), EntitySpawnReason.EVENT);
        npc.setName(name);
        npc.snapTo(at.x, at.y, at.z, yaw, 0);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
        return npc;
    }
}
