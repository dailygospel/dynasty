package dev.dynasty.mod.client.sound;

import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Chooses the music and the air of a place by what is happening to the player, and lets one flow into the next. */
public final class Score {
    /** Quiet between two pieces on the road, in ticks. */
    private static final int LEAST_REST = 20 * 40;
    private static final int MOST_REST = 20 * 110;
    /** A fight is over when nobody has threatened the player for this long. */
    private static final int CALM = 20 * 7;
    private static final double THREAT = 22;

    /** What the music has to say. */
    private enum Mood {
        TITLE(true, 40, List.of("title")), DAY(false, 100, List.of("road", "fields")), HEARTH(false, 80, List.of("hearth", "fields")), NIGHT(false, 100, List.of("night")),
        VAULT(true, 80, List.of("vault")), FIGHT(true, 24, List.of("battle")), PRELATE(true, 30, List.of("prelate"));

        private final boolean loops;
        private final int fade;
        private final List<String> pieces;

        Mood(boolean loops, int fade, List<String> pieces) {
            this.loops = loops;
            this.fade = fade;
            this.pieces = pieces;
        }
    }

    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<Mood, Integer> TURNS = new EnumMap<>(Mood.class);

    private static Mood mood;
    private static Track music;
    private static Track air;
    private static String breath = "";
    private static int rest;
    private static int calm;
    private static boolean fighting;
    private static boolean great;

    private Score() {
    }

    /** Starts listening. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(Score::tick);
    }

    /** @return name of the piece that is playing, or "" */
    public static String playing() {
        return music == null ? "" : music.name();
    }

    private static void tick(Minecraft client) {
        if (client.gui.overlay() != null) {
            return;
        }
        watch(client.player);
        play(client, moodOf(client.player));
        breathe(client, client.player);
    }

    /** @return whether somebody is out for the player's blood, or was a moment ago */
    public static boolean isFighting() {
        return fighting;
    }

    private static void watch(LocalPlayer me) {
        if (me == null || !me.isAlive()) {
            fighting = false;
            great = false;
            return;
        }
        if (me.tickCount % 10 == 0) {
            List<HumanoidNpc> threats = me.level().getEntitiesOfClass(HumanoidNpc.class, me.getBoundingBox().inflate(THREAT), n -> n.isAggressive() && n.isAlive());
            Predicate<HumanoidNpc> isGreat = n -> Overlay.GREAT.contains(n.role().id());
            if (!threats.isEmpty()) {
                fighting = true;
                great |= threats.stream().anyMatch(isGreat);
                calm = CALM;
            }
        }
        if (fighting && --calm <= 0) {
            fighting = false;
            great = false;
        }
    }

    private static Mood moodOf(LocalPlayer me) {
        if (me == null || Known.isUnmade()) {
            return Mood.TITLE;
        }
        String zone = Known.world().zone();
        if (fighting) {
            return great && isBelow(zone) ? Mood.PRELATE : Mood.FIGHT;
        }
        if (isBelow(zone)) {
            return Mood.VAULT;
        }
        boolean home = zone.equals("town") || zone.equals("village") || zone.equals("castle");
        return isNight() ? Mood.NIGHT : home ? Mood.HEARTH : Mood.DAY;
    }

    private static boolean isBelow(String zone) {
        return zone.equals("vault") || zone.equals("delve");
    }

    private static boolean isNight() {
        int minute = Known.world().minute();
        return minute < 5 * 60 || minute >= 20 * 60;
    }

    private static void play(Minecraft client, Mood now) {
        if (now != mood) {
            // Music on the road outlasts the edge of a village; everything urgent cuts in at once.
            boolean gentle = mood != null && !mood.loops && !now.loops && music != null && !music.isStopped();
            if (!gentle) {
                if (music != null) {
                    music.fade(mood == null ? now.fade : Math.min(mood.fade, now.fade));
                    music = null;
                }
                rest = now.loops ? 0 : 60;
            }
            mood = now;
        }
        if (music != null && !client.getSoundManager().isActive(music) && music.age() > 20) {
            music = null;
            rest = now.loops ? 0 : RANDOM.nextIntBetweenInclusive(LEAST_REST, MOST_REST);
        }
        if (music == null && --rest <= 0) {
            int turn = TURNS.merge(now, 1, Integer::sum);
            String piece = now.pieces.get(turn % now.pieces.size());
            music = new Track("music." + piece, SoundSource.MUSIC, now.loops, now.fade, 1);
            client.getSoundManager().play(music);
        }
    }

    private static void breathe(Minecraft client, LocalPlayer me) {
        String now = "";
        if (me != null && !Known.isUnmade()) {
            now = switch (Known.world().zone()) {
                case "vault", "delve" -> "vault";
                case "town" -> isNight() ? "night" : "town";
                default -> isNight() ? "night" : "day";
            };
        }
        boolean lost = air != null && air.age() > 20 && !client.getSoundManager().isActive(air);
        if (!now.equals(breath) || lost) {
            if (air != null) {
                air.fade(60);
                air = null;
            }
            breath = now;
            if (!now.isEmpty()) {
                air = new Track("air." + now, SoundSource.AMBIENT, true, 60, 0.8F);
                client.getSoundManager().play(air);
            }
        }
        if (air != null && me != null) {
            // Walls and roofs keep the birds out.
            boolean outside = breath.equals("vault") || me.level().canSeeSky(me.blockPosition().above());
            air.lean(outside ? 1 : 0.35F);
        }
    }
}
