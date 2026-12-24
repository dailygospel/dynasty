package dev.dynasty.mod.client.holding;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.mod.client.fx.Glow;
import dev.dynasty.mod.client.hud.Keys;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Finds a place for a building: a blueprint of light that follows the player's eyes until they are content with it, or two
 * corners marked around something they built themselves. Whether it can stand there is for the server to say.
 */
public final class Siting {
    private static final double REACH = 72;
    /** Ticks between two questions while the player looks around. */
    private static final int ASK = 3;
    /** Ticks after which the same question is asked again, because somebody may have built there in the meantime. */
    private static final int AGAIN = 30;
    private static final int GOOD = 0x9FD6FF;
    private static final int BAD = 0xFF5A46;
    private static final int UNSURE = 0xC8C8C8;
    /** How high the walls around marked corners are drawn. */
    private static final int WALL = 5;

    /** What the player is about to do. */
    private enum Mode {
        OFF,
        PLAN,
        MARK
    }

    private record Key(String plan, int turns) {
    }

    /** The faces of a blueprint that can be seen from one side. */
    private record Mesh(Topics.Draft draft, Map<Direction, List<Integer>> faces) {
    }

    private static final Map<Key, Mesh> MESHES = new HashMap<>();
    private static final Set<Key> ASKED = new HashSet<>();
    private static final Glow.Batch BATCH = new Glow.Batch();

    private static Mode mode = Mode.OFF;
    private static int holding;
    private static String function = "";
    private static String plan = "";
    private static int crew;
    private static int turns;
    private static BlockPos aim;
    private static BlockPos corner;
    private static Vec3 shown;
    private static Topics.Verdict verdict;
    private static int since;
    private static int askedX;
    private static int askedZ;
    private static int askedTurns = -1;

    private Siting() {
    }

    /** Registers what listens and what is drawn. Must come before whatever fights with the same buttons. */
    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(Siting::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(Siting::submit);
    }

    /** @return whether the player is choosing a plot */
    public static boolean isOn() {
        return mode != Mode.OFF;
    }

    /** Puts everything away. */
    public static void clear() {
        mode = Mode.OFF;
        MESHES.clear();
        ASKED.clear();
        verdict = null;
    }

    /**
     * Holds a blueprint before the player's eyes.
     *
     * @param at holding
     * @param what kind of building
     * @param blueprint blueprint
     * @param hands builders
     */
    static void plan(int at, String what, String blueprint, int hands) {
        mode = Mode.PLAN;
        holding = at;
        function = what;
        plan = blueprint;
        crew = hands;
        // Its door towards whoever is looking.
        turns = Math.floorMod(Minecraft.getInstance().player.getDirection().get2DDataValue() + 2, 4);
        begin();
    }

    /**
     * Lets the player mark the corners of something they built.
     *
     * @param at holding
     * @param what kind of building it is meant to be
     */
    static void mark(int at, String what) {
        mode = Mode.MARK;
        holding = at;
        function = what;
        begin();
    }

    private static void begin() {
        aim = null;
        corner = null;
        shown = null;
        verdict = null;
        askedTurns = -1;
        since = 0;
        Minecraft.getInstance().gui.setScreen(null);
    }

    /** @param draft a blueprint, as the server drew it */
    public static void hear(Topics.Draft draft) {
        Set<Integer> cells = new HashSet<>(draft.cells());
        Map<Direction, List<Integer>> faces = new HashMap<>();
        for (Direction side : Direction.values()) {
            int step = side.getStepX() + (side.getStepY() << 8) + (side.getStepZ() << 16);
            faces.put(side, java.util.stream.IntStream.range(0, draft.cells().size()).filter(i -> !cells.contains(draft.cells().get(i) + step)).boxed().toList());
        }
        MESHES.put(new Key(draft.plan(), draft.turns()), new Mesh(draft, faces));
    }

    /** @param now what the server says about a plot */
    public static void hear(Topics.Verdict now) {
        verdict = now;
    }

    // ---- the player's hands

    private static void tick(Minecraft client) {
        if (mode == Mode.OFF) {
            return;
        }
        if (client.player == null || !client.player.isAlive()) {
            clear();
            return;
        }
        if (client.gui.screen() != null) {
            // Whoever opens a page has changed their mind.
            mode = Mode.OFF;
            return;
        }
        aim = look(client);
        boolean chosen = pressed(client.options.keyUse);
        boolean dropped = pressed(client.options.keyAttack);
        if (dropped) {
            mode = Mode.OFF;
            Chimes.tick();
        } else if (mode == Mode.PLAN) {
            planning(chosen);
        } else if (chosen && aim != null) {
            if (corner == null) {
                corner = aim;
                Chimes.click();
            } else {
                Known.wish(Wish.Kind.RULE, "enter " + holding + " " + function + " " + words(corner) + " " + words(aim), 0);
                mode = Mode.OFF;
                Chimes.click();
            }
        }
    }

    private static String words(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    /** Takes a button away from everything else that listens to it. */
    private static boolean pressed(KeyMapping key) {
        boolean any = false;
        while (key.consumeClick()) {
            any = true;
        }
        key.setDown(false);
        return any;
    }

    private static void planning(boolean chosen) {
        while (Keys.turned()) {
            turns = (turns + 1) % 4;
            Chimes.tick();
        }
        Key key = new Key(plan, turns);
        if (ASKED.add(key)) {
            Known.wish(Wish.Kind.RULE, "draft " + plan + " " + turns, 0);
        }
        Mesh m = MESHES.get(key);
        if (m == null || aim == null) {
            return;
        }
        int x = aim.getX() - m.draft.x() / 2;
        int z = aim.getZ() - m.draft.z() / 2;
        since++;
        boolean moved = x != askedX || z != askedZ || turns != askedTurns;
        if (moved && since >= ASK || since >= AGAIN) {
            since = 0;
            askedX = x;
            askedZ = z;
            askedTurns = turns;
            Known.wish(Wish.Kind.RULE, "site " + holding + " " + function + " " + plan + " " + x + " " + z + " " + turns, 0);
        }
        if (chosen) {
            Topics.Verdict v = judged(x, z);
            if (v != null && v.no().isEmpty()) {
                Known.wish(Wish.Kind.RULE, "raise " + holding + " " + function + " " + plan + " " + x + " " + z + " " + turns + " " + crew, 0);
                mode = Mode.OFF;
                Chimes.click();
            } else {
                Chimes.tick();
            }
        }
    }

    /** What was said about exactly this plot; null while nobody has looked at it. */
    private static Topics.Verdict judged(int x, int z) {
        return verdict != null && verdict.x() == x && verdict.z() == z && verdict.turns() == turns && verdict.plan().equals(plan) ? verdict : null;
    }

    private static BlockPos look(Minecraft client) {
        Vec3 eye = client.player.getEyePosition();
        BlockHitResult hit = client.level.clip(new ClipContext(eye, eye.add(client.player.getLookAngle().scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.MISS ? aim : hit.getBlockPos();
    }

    // ---- what is seen

    private static void submit(LevelSubmitContext context) {
        if (mode == Mode.OFF || aim == null) {
            return;
        }
        Vec3 eye = context.levelState().cameraRenderState.pos;
        if (mode == Mode.PLAN) {
            Mesh m = MESHES.get(new Key(plan, turns));
            if (m != null) {
                outline(m, eye);
            }
        } else {
            BlockPos a = corner == null ? aim : corner;
            int low = Math.min(a.getY(), aim.getY());
            walls(eye, Math.min(a.getX(), aim.getX()), low, Math.min(a.getZ(), aim.getZ()), Math.max(a.getX(), aim.getX()) + 1, low + (corner == null ? 1 : WALL),
                    Math.max(a.getZ(), aim.getZ()) + 1);
        }
        PoseStack stack = context.poseStack();
        BATCH.submit(Glow.PLAN, stack, context.submitNodeCollector());
    }

    private static void outline(Mesh m, Vec3 eye) {
        int x = aim.getX() - m.draft.x() / 2;
        int z = aim.getZ() - m.draft.z() / 2;
        Topics.Verdict v = judged(x, z);
        double y = v != null ? v.y() : verdict != null && shown != null ? shown.y : aim.getY() + 1 - m.draft.sink();
        Vec3 to = new Vec3(x, y, z);
        // It glides from plot to plot rather than jumping.
        shown = shown == null || shown.distanceTo(to) > 24 ? to : shown.lerp(to, 0.25);
        int tone = v == null ? UNSURE : v.no().isEmpty() ? GOOD : BAD;
        double pulse = 0.5 + 0.5 * Math.sin(System.nanoTime() / 4e8);
        int alpha = (int) (128 + 34 * pulse) << 24;
        for (Direction side : Direction.values()) {
            for (int i : m.faces.get(side)) {
                int c = m.draft.cells().get(i);
                double cx = shown.x + (c & 255) + 0.5 - eye.x;
                double cy = shown.y + (c >> 8 & 255) + 0.5 - eye.y;
                double cz = shown.z + (c >> 16 & 255) + 0.5 - eye.z;
                // Only what faces the player.
                if (cx * side.getStepX() + cy * side.getStepY() + cz * side.getStepZ() < -0.5) {
                    face(side, cx, cy, cz, 0.5F, alpha | mix(m.draft.colours().get(i), tone));
                }
            }
        }
    }

    private static void walls(Vec3 eye, int x0, int y0, int z0, int x1, int y1, int z1) {
        int colour = 0x70000000 | GOOD;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                face(Direction.NORTH, x + 0.5 - eye.x, y + 0.5 - eye.y, z0 + 0.5 - eye.z, 0.505F, colour);
                face(Direction.SOUTH, x + 0.5 - eye.x, y + 0.5 - eye.y, z1 - 0.5 - eye.z, 0.505F, colour);
            }
            for (int z = z0; z < z1; z++) {
                face(Direction.WEST, x0 + 0.5 - eye.x, y + 0.5 - eye.y, z + 0.5 - eye.z, 0.505F, colour);
                face(Direction.EAST, x1 - 0.5 - eye.x, y + 0.5 - eye.y, z + 0.5 - eye.z, 0.505F, colour);
            }
        }
    }

    private static void face(Direction side, double x, double y, double z, float half, int argb) {
        Vector3f c = new Vector3f((float) (x + side.getStepX() * half), (float) (y + side.getStepY() * half), (float) (z + side.getStepZ() * half));
        Vector3f right = side.getAxis() == Direction.Axis.X ? new Vector3f(0, 0, 0.5F) : new Vector3f(0.5F, 0, 0);
        Vector3f up = side.getAxis() == Direction.Axis.Y ? new Vector3f(0, 0, 0.5F) : new Vector3f(0, 0.5F, 0);
        BATCH.whole(c, right, up, argb);
    }

    /** Half the colour of the thing itself, half what is to be said about it. */
    private static int mix(int own, int tone) {
        int out = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            out |= ((own >> shift & 255) * 2 + (tone >> shift & 255) * 3) / 5 << shift;
        }
        return out;
    }

    /**
     * Says what the buttons do and what stands in the way.
     *
     * @param g canvas
     */
    public static void draw(GuiGraphicsExtractor g) {
        if (mode == Mode.OFF) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        Component name = Component.translatable("dynasty.building." + function);
        Component state;
        int ink = Skin.PARCHMENT;
        if (mode == Mode.MARK) {
            state = Component.translatable(corner == null ? "dynasty.siting.first" : "dynasty.siting.second");
        } else {
            Mesh m = MESHES.get(new Key(plan, turns));
            Topics.Verdict v = m == null || aim == null ? null : judged(aim.getX() - m.draft.x() / 2, aim.getZ() - m.draft.z() / 2);
            state = v == null ? Component.translatable("dynasty.siting.look") : Component.translatable(v.no().isEmpty() ? "dynasty.siting.good" : "dynasty.holding.no." + v.no());
            ink = v == null ? Skin.DIM : v.no().isEmpty() ? 0xFFB9E08C : 0xFFFF9A84;
        }
        int wide = Math.min(300, g.guiWidth() - 20);
        int left = (g.guiWidth() - wide) / 2;
        var lines = Skin.lines(state, Lettering.BODY, wide - 24);
        int tall = 38 + lines.size() * Lettering.BODY.line();
        int y = g.guiHeight() - 48 - tall;
        Skin.board(g, left, y, wide, tall);
        Skin.centred(g, Lettering.CAPTION.of(name), left + wide / 2, y + 7, Skin.GOLD, true);
        int at = y + 19;
        for (var line : lines) {
            g.text(client.font, line, left + (wide - client.font.width(line)) / 2, at, ink, true);
            at += Lettering.BODY.line();
        }
        int x = left + 14;
        x = button(g, client.options.keyUse.getTranslatedKeyMessage(), "dynasty.siting." + (mode == Mode.PLAN ? "build" : "corner"), x, at + 1);
        if (mode == Mode.PLAN) {
            x = button(g, Keys.cast(), "dynasty.siting.turn", x, at + 1);
        }
        button(g, client.options.keyAttack.getTranslatedKeyMessage(), "dynasty.siting.stop", x, at + 1);
    }

    private static int button(GuiGraphicsExtractor g, Component key, String text, int x, int y) {
        int w = Keys.cap(g, key, x, y);
        Component words = Lettering.SMALL.key(text);
        Skin.text(g, words, x + w + 4, y + 3, Skin.PARCHMENT);
        return x + w + Skin.width(words) + 14;
    }
}
