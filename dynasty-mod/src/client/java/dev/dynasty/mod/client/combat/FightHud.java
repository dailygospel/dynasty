package dev.dynasty.mod.client.combat;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.fx.Halos;
import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.AuraState;
import dev.dynasty.mod.net.Topics;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

/** Health and breath of the player, health and balance of enemies, and an aim that closes as the bow is drawn. */
public final class FightHud {
    private static final int WIDTH = 88;
    private static final int HEIGHT = 11;
    private static final int INNER = 82;
    private static final double FAR = 18;
    /** Blocks within which everybody's health is of interest in a battle, and ticks for which a blow is. */
    private static final double PRESS = 5;
    /** Cosine of the angle around the crosshair in which somebody counts as looked at. */
    private static final double LOOKED_AT = 0.955;
    private static final float FRESH = 30;
    private static final int LOSS = 0xFFE9D9B8;
    private static final int ENEMY = 0xFFB4302A;
    private static final int BALANCE = 0xFFD9B25F;

    /** A bar whose losses stay visible for a moment. */
    private static final class Bar {
        private float shown = 1;
        private float ghost = 1;
        private float last = -1;
        private float wait = -100;

        void move(float now, float ticks) {
            if (last < 0) {
                shown = now;
                ghost = now;
            }
            if (now < last - 0.002F) {
                wait = 10;
            }
            last = now;
            shown = Mth.lerp(Math.clamp(ticks * 0.5F, 0, 1), shown, now);
            wait -= ticks;
            if (wait <= 0) {
                ghost = Math.max(shown, ghost - ticks * 0.03F);
            }
            ghost = Math.max(ghost, shown);
        }
    }

    /** Emblems of what can lie on the player, in the order in which they are shown. */
    private static final Map<AuraState.Mark, String> MARKS = new EnumMap<>(Map.of(AuraState.Mark.STONE, "stoneflesh", AuraState.Mark.MIRROR, "mirror", AuraState.Mark.FLEET, "leap",
            AuraState.Mark.GLOW, "mend", AuraState.Mark.BLEEDING, "bleeding", AuraState.Mark.BARE, "bare"));

    private static final Bar HEALTH = new Bar();
    private static final Bar BREATH = new Bar();
    private static Bar horse = new Bar();
    private static LivingEntity ridden;
    private static final Map<LivingEntity, Bar> ENEMIES = new WeakHashMap<>();
    private static float clock;

    private FightHud() {
    }

    static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.HEALTH_BAR, old -> FightHud::health);
        // Nobody starves in DYNASTY; breath is what runs out.
        HudElementRegistry.replaceElement(VanillaHudElements.FOOD_BAR, old -> FightHud::breath);
        // A rider fights as well, so their breath stays in sight, and the horse's health stands above it.
        HudElementRegistry.replaceElement(VanillaHudElements.MOUNT_HEALTH, old -> FightHud::mount);
        Larder.register();
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, DynastyMod.id("enemies"), FightHud::enemies);
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, DynastyMod.id("aim"), FightHud::aim);
    }

    private static float elapsed() {
        return Math.min(3, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks());
    }

    private static void health(GuiGraphicsExtractor g) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null) {
            return;
        }
        float share = me.getHealth() / me.getMaxHealth();
        HEALTH.move(share, elapsed());
        int x = g.guiWidth() / 2 - 91;
        int y = g.guiHeight() - 41;
        clock += elapsed();
        boolean low = share < 0.3F && share > 0;
        int tint = low ? ARGB.color(255, 255, 200 + (int) (55 * Mth.sin(clock * 0.35F)), 200 + (int) (55 * Mth.sin(clock * 0.35F))) : -1;
        bar(g, x, y, HEALTH, "hud/health", "hud/heart", tint);
        label(g, x, y, Math.max(share > 0 ? 1 : 0, Math.round(me.getHealth() * (float) Combat.POINTS)));
        float ward = Halos.ward(me);
        if (ward > 0) {
            // A ward lies around the health like a second frame that wears away.
            int w = Math.max(1, Math.round(WIDTH * ward));
            g.fill(x, y - 1, x + w, y, 0xFFB8F6FF);
            g.fill(x, y + HEIGHT, x + w, y + HEIGHT + 1, 0xFF3FA6C4);
            g.fill(x - 1, y, x, y + HEIGHT, 0xFF7FE0F0);
            if (ward >= 0.99F) {
                g.fill(x + WIDTH, y, x + WIDTH + 1, y + HEIGHT, 0xFF7FE0F0);
            }
        }
        marks(g, me, x, y - 14);
    }

    /** What lies on the player for a while, as a row of small emblems above their health. */
    private static void marks(GuiGraphicsExtractor g, LocalPlayer me, int x, int y) {
        int at = x;
        for (AuraState.Mark mark : MARKS.keySet()) {
            if (Halos.has(me, mark)) {
                Skin.emblem(g, MARKS.get(mark), at, y, 12);
                at += 14;
            }
        }
    }

    private static void breath(GuiGraphicsExtractor g) {
        Fighter f = OwnFight.fighter();
        if (f == null) {
            return;
        }
        BREATH.move((float) (f.stamina() / f.most()), elapsed());
        int x = g.guiWidth() / 2 + 91 - WIDTH;
        int y = g.guiHeight() - 41;
        bar(g, x, y, BREATH, f.isExhausted() ? "hud/spent" : "hud/stamina", "hud/breath", -1);
        if (f.isExhausted() && Mth.sin(clock * 0.6F) > 0) {
            g.outline(x, y, WIDTH, HEIGHT, 0xFFD8B070);
        }
    }

    private static void mount(GuiGraphicsExtractor g) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null || !(me.getVehicle() instanceof LivingEntity mount)) {
            ridden = null;
            return;
        }
        if (mount != ridden) {
            ridden = mount;
            horse = new Bar();
        }
        breath(g);
        horse.move(mount.getHealth() / mount.getMaxHealth(), elapsed());
        int x = g.guiWidth() / 2 + 91 - WIDTH;
        int y = g.guiHeight() - 41 - HEIGHT - 2;
        bar(g, x, y, horse, "hud/health", "emblem/horse", -1);
        label(g, x, y, Math.max(mount.isAlive() ? 1 : 0, Math.round(mount.getHealth() * (float) Combat.POINTS)));
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, Bar bar, String fill, String emblem, int tint) {
        g.blitSprite(GuiPipeline.TEXTURED, DynastyMod.id("hud/bar"), x, y, WIDTH, HEIGHT);
        int lost = Math.round(INNER * bar.ghost);
        int now = Math.round(INNER * bar.shown);
        if (lost > now) {
            g.fill(x + 3 + now, y + 3, x + 3 + lost, y + 9, LOSS);
        }
        if (now > 0) {
            Identifier id = DynastyMod.id(fill);
            g.enableScissor(x + 3, y + 3, x + 3 + now, y + 9);
            g.blitSprite(GuiPipeline.TEXTURED, id, x + 3, y + 3, INNER, 6, tint);
            g.disableScissor();
        }
        g.blitSprite(GuiPipeline.TEXTURED, DynastyMod.id(emblem), x - 4, y + 1, 9, 9);
    }

    private static void label(GuiGraphicsExtractor g, int x, int y, int value) {
        var font = Minecraft.getInstance().font;
        String text = Integer.toString(value);
        g.text(font, text, x + WIDTH - 5 - font.width(text), y + 2, Skin.PARCHMENT, true);
    }

    private static void enemies(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer me = client.player;
        if (me == null || client.level == null || TalkScreen.partner(client) != null) {
            return;
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var camera = client.gameRenderer.mainCamera();
        Matrix4f view = camera.getViewRotationProjectionMatrix(new Matrix4f());
        for (Onlooker o : Onlookers.all()) {
            if (!(o.body() instanceof HumanoidNpc npc) || npc.isInvisible() || Overlay.GREAT.contains(npc.role().id()) && npc.isAggressive() || npc.distanceTo(me) > FAR
                    || !npc.isAggressive() && npc.getHealth() >= npc.getMaxHealth() && !npc.isDeadOrDying()) {
                continue;
            }
            Bar bar = ENEMIES.computeIfAbsent(npc, n -> new Bar());
            bar.move(npc.getHealth() / npc.getMaxHealth(), elapsed());
            if (npc.isDeadOrDying() && bar.ghost < 0.01F || npc.ranks() > 0 && isOneOfMany(npc, bar, me, camera.forwardVector()) || !me.hasLineOfSight(npc)) {
                continue;
            }
            Vec3 at = npc.getPosition(partial).add(0, npc.getBbHeight() + 0.42, 0).subtract(camera.position());
            Vector4f p = view.transform(new Vector4f((float) at.x, (float) at.y, (float) at.z, 1));
            if (p.w <= 0.1F) {
                continue;
            }
            int x = Math.round((p.x / p.w * 0.5F + 0.5F) * g.guiWidth());
            int y = Math.round((0.5F - p.y / p.w * 0.5F) * g.guiHeight());
            int half = Math.round(Mth.lerp((float) Math.clamp(npc.distanceTo(me) / FAR, 0, 1), 24, 11));
            y = Math.max(6, y);
            if (!Overlay.isTaken(g, x - half - 1, y - 1, x + half + 1, y + 5)) {
                enemy(g, x, y, half, bar, o.poise() / 100F);
            }
        }
    }

    /** Among many nobody could see the enemy for bars: whoever is near and looked at is enough, and outside of battles also those who were struck just now. */
    private static boolean isOneOfMany(HumanoidNpc npc, Bar bar, LocalPlayer me, Vector3fc ahead) {
        Topics.Battle b = Known.battle();
        if (b.stage().isEmpty()) {
            return npc.distanceTo(me) > PRESS && bar.wait < -FRESH;
        }
        Vec3 way = npc.getEyePosition().subtract(me.getEyePosition());
        double off = (way.x * ahead.x() + way.y * ahead.y() + way.z * ahead.z()) / Math.max(0.01, way.length());
        return npc.ranks() == b.side() + 1 || npc.distanceTo(me) > PRESS || off < LOOKED_AT;
    }

    private static void enemy(GuiGraphicsExtractor g, int x, int y, int half, Bar bar, float poise) {
        g.fill(x - half - 1, y - 1, x + half + 1, y + 5, 0xE0181211);
        g.fill(x - half, y, x + half, y + 3, 0xFF2A1A17);
        int w = 2 * half;
        g.fill(x - half, y, x - half + Math.round(w * bar.ghost), y + 3, LOSS);
        int now = x - half + Math.round(w * bar.shown);
        g.fill(x - half, y, now, y + 3, ENEMY);
        g.fill(x - half, y, now, y + 1, 0xFFD85A4A);
        g.fill(x - half, y + 3, x - half + Math.round(w * poise), y + 4, BALANCE);
    }

    private static void aim(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        Fighter f = OwnFight.fighter();
        if (f == null || client.player == null || !client.options.getCameraType().isFirstPerson() || f.act() != Act.DRAW
                || !(client.player.getMainHandItem().getItem() instanceof WeaponItem w) || w.weapon().type() != WeaponClass.BOW) {
            return;
        }
        int x = g.guiWidth() / 2;
        int y = g.guiHeight() / 2;
        int gap = 5 + (int) Math.round(f.spread() * 2.4);
        int c = f.drawn() >= 1 ? 0xE0F0DFA8 : 0xA0E8DCC0;
        g.fill(x - gap - 5, y - 1, x - gap, y, c);
        g.fill(x + gap, y - 1, x + gap + 5, y, c);
        g.fill(x - 1, y + gap, x, y + gap + 5, c);
    }
}
