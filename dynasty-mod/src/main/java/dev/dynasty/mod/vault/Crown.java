package dev.dynasty.mod.vault;

import dev.dynasty.combat.Role;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Sundered;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Where the story of the broken crown takes place, and what the world remembers of it. */
public final class Crown {
    private static final String PLACE = "crown/";
    private static final String OPEN = "crown/heart_open";

    private static Campaign known;
    private static Map<Sundered, Delve> cast = Map.of();

    private Crown() {
    }

    /**
     * Places are given out once and kept with the campaign. Only one that somebody has made their home in is given up again.
     *
     * @param c campaign
     * @param part a part of the story
     * @return where it takes place; null if the land has no room for it
     */
    public static Delve place(Campaign c, Sundered part) {
        if (known != c || cast.values().stream().anyMatch(d -> DelveDirector.isForsaken(c, d.place()))) {
            known = c;
            cast = choose(c);
        }
        return cast.get(part);
    }

    private static Map<Sundered, Delve> choose(Campaign c) {
        Map<Sundered, Integer> before = new EnumMap<>(Sundered.class);
        for (Sundered part : Sundered.values()) {
            String start = PLACE + part.key() + "/";
            c.marks().stream().filter(m -> m.startsWith(start)).map(m -> Integer.parseInt(m.substring(start.length()))).filter(p -> !DelveDirector.isForsaken(c, p))
                    .findFirst().ifPresent(p -> before.put(part, p));
        }
        List<Delve> all = c.land().delves().stream().filter(d -> !DelveDirector.isForsaken(c, d.place())).toList();
        SettlementSite home = c.sim().map().site(c.homeland().home());
        // Whoever has looked around before the story began still finds something new in it.
        Map<Sundered, Delve> out = Sundered.cast(all.stream().filter(d -> before.containsValue(d.place()) || !DelveDirector.isCleared(c, d.place())).toList(), before, home.x(), home.z());
        if (out.size() < Sundered.values().length) {
            Map<Sundered, Integer> so = new EnumMap<>(before);
            out.forEach((part, d) -> so.put(part, d.place()));
            out = Sundered.cast(all, so, home.x(), home.z());
        }
        c.marks().removeIf(m -> m.startsWith(PLACE) && m.matches("crown/[a-z]+/\\d+"));
        out.forEach((part, d) -> {
            c.marks().add(PLACE + part.key() + "/" + d.place());
            if (part == Sundered.HEART && !before.containsKey(part)) {
                DelveDirector.forget(c, d.place());
            }
        });
        return out;
    }

    /**
     * @param c campaign
     * @param d a place under the land
     * @return whether it is the one where all wells meet
     */
    public static boolean isHeart(Campaign c, Delve d) {
        Delve heart = place(c, Sundered.HEART);
        return heart != null && heart.place() == d.place();
    }

    /**
     * @param c campaign
     * @return whether the door there has opened
     */
    public static boolean isOpen(Campaign c) {
        return c.marks().contains(OPEN);
    }

    static void open(Campaign c) {
        c.marks().add(OPEN);
    }

    /**
     * @param c campaign
     * @param part a part of the story
     * @return whether nobody guards it any more
     */
    public static boolean isWon(Campaign c, Sundered part) {
        Delve d = place(c, part);
        return d != null && DelveDirector.isCleared(c, d.place());
    }

    /**
     * @param c campaign
     * @param part a part of the story
     * @return the ground before its door
     */
    public static Spot step(Campaign c, Sundered part) {
        return place(c, part).step();
    }

    /**
     * @param c campaign
     * @param part a part of the story
     * @return the middle of its last hall
     */
    public static Spot end(Campaign c, Sundered part) {
        return place(c, part).last().spots("lord").getFirst();
    }

    /**
     * @param s a place
     * @param right blocks to the right of it, seen the way one looks there
     * @param back blocks behind it
     * @return a place beside it that looks the same way
     */
    public static Spot beside(Spot s, int right, int back) {
        int dx = s.side() == 1 ? -1 : s.side() == 3 ? 1 : 0;
        int dz = s.side() == 0 ? 1 : s.side() == 2 ? -1 : 0;
        return new Spot(s.x() - dz * right - dx * back, s.y(), s.z() + dx * right - dz * back, s.side());
    }

    /** The last Chancellor among her papers. She talks as long as she is let, and has never been any good at the other part. */
    public static final class Archivist implements Purpose {
        private boolean war;

        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return war ? "" : "vesper";
        }

        @Override
        public Role.Side side(HumanoidNpc who) {
            return war ? Role.Side.OUTLAW : Role.Side.CROWN;
        }

        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            return !war;
        }

        @Override
        public boolean hostile(HumanoidNpc who, LivingEntity other) {
            return war && other instanceof Player;
        }

        @Override
        public void provoked(HumanoidNpc who, LivingEntity by) {
            Hero h = by instanceof ServerPlayer p ? Heroes.of(p) : null;
            // Whatever they have to settle is settled once.
            if (war || h == null || !h.isMade() || h.value("quest:heads") != 4 || h.value("flag:vesper_beaten") > 0) {
                return;
            }
            war = true;
            who.setOpen(false);
            who.setPermanentlyInvulnerable(false);
            who.pose("", Rest.STAND);
            who.setTarget(by);
            Magic.show((net.minecraft.server.level.ServerLevel) who.level(), new SpellFx(SpellFx.Kind.WRAP, "star", who.getId(), who.position(), 1));
            Magic.sound((net.minecraft.server.level.ServerLevel) who.level(), who.position(), DynastySounds.WARD, 1);
        }

        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            Hero h = Heroes.victor(who, by);
            if (h == null) {
                who.setHealth(who.getMaxHealth() * 0.3F);
                return true;
            }
            war = false;
            who.setHealth(1);
            who.setPermanentlyInvulnerable(true);
            who.setTarget(null);
            who.setOpen(true);
            who.pose("yield", Rest.STAND);
            who.give(this, new Goal() {
                {
                    setFlags(EnumSet.of(Flag.MOVE));
                }

                @Override
                public boolean canUse() {
                    return true;
                }
            });
            h.saga().flags().add("vesper_beaten");
            return true;
        }
    }

    /**
     * @param c campaign
     * @param s a place
     * @return the middle of it, on the ground
     */
    public static Vec3 on(Campaign c, Spot s) {
        return new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5);
    }
}
