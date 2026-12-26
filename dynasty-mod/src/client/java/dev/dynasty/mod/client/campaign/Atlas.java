package dev.dynasty.mod.client.campaign;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.chronicle.Stash;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The map of the campaign being played: painted once, then marked with where one is, what one is after, and which lords are
 * on the road. The land itself never changes, so it is read from the very model the world is built from.
 */
public final class Atlas {
    private static final int FULL = RealmMap.SIZE;
    private static final double[] ZOOMS = {1, 1.5, 2.25, 3.4, 5};

    private static final double WEAK = 0.1;
    private static final double STRONG = 0.45;
    private static final int KNOB = 20;

    private static @Nullable MapPreview map;
    /** The ley over it; null while nobody wants to see it. */
    private static @Nullable LeyLayer ley;
    private static int zoom = 2;
    /** What is in the middle, in pixels of the painting. */
    private static double midX;
    private static double midY;
    private static int x;
    private static int y;
    private static int w;
    private static int h;

    private Atlas() {
    }

    /** Registers clean-up. */
    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (map != null) {
                map.close();
                map = null;
            }
            hideLey();
        }));
    }

    /** Opens the map with the player in the middle. */
    public static void open(Minecraft client) {
        if (!LiveLand.isBound()) {
            return;
        }
        if (map == null) {
            map = new MapPreview(client);
        }
        CampaignSettings settings = LiveLand.model().map().settings();
        map.want(settings);
        LocalPlayer me = client.player;
        midX = pixel(settings, me.getX());
        midY = pixel(settings, me.getZ());
    }

    private static void hideLey() {
        if (ley != null) {
            ley.close();
            ley = null;
        }
    }

    /**
     * What shows the ley or hides it.
     *
     * @param right right edge of the map
     * @param top upper edge of the map
     * @return a crystal in the corner of the map
     */
    public static Area crystal(int right, int top) {
        Area a = new Area(right - KNOB - 6, top + 6, KNOB, KNOB, Component.translatable("dynasty.map.ley"), (g, area, lit) -> {
            Skin.well(g, area.getX(), area.getY(), KNOB, KNOB, ley != null, lit);
            Skin.emblem(g, "aether", area.getX() + 2, area.getY() + 2, 16);
        }, () -> {
            if (ley != null) {
                hideLey();
            } else if (LiveLand.isBound()) {
                ley = new LeyLayer(Minecraft.getInstance(), LiveLand.model().map());
            }
        });
        a.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.map.ley")));
        return a;
    }

    private static double pixel(CampaignSettings s, double block) {
        return block * FULL / s.size() + FULL / 2.0;
    }

    /** Pixels of the screen for each pixel of the painting. */
    private static double scale() {
        return Math.max(w, h) / (double) FULL * ZOOMS[zoom];
    }

    private static double sx(double pixel) {
        return x + w / 2.0 + (pixel - midX) * scale();
    }

    private static double sy(double pixel) {
        return y + h / 2.0 + (pixel - midY) * scale();
    }

    /** Looks closer or further. */
    public static boolean zoom(double mouseX, double mouseY, double turns) {
        double px = midX + (mouseX - x - w / 2.0) / scale();
        double py = midY + (mouseY - y - h / 2.0) / scale();
        zoom = Math.clamp(zoom + (int) Math.signum(turns), 0, ZOOMS.length - 1);
        midX = px - (mouseX - x - w / 2.0) / scale();
        midY = py - (mouseY - y - h / 2.0) / scale();
        return true;
    }

    /** Moves the map under the hand. */
    public static boolean drag(double dx, double dy) {
        midX -= dx / scale();
        midY -= dy / scale();
        return true;
    }

    private static void hold() {
        double halfW = Math.min(FULL / 2.0, w / 2.0 / scale());
        double halfH = Math.min(FULL / 2.0, h / 2.0 / scale());
        midX = Math.clamp(midX, halfW, FULL - halfW);
        midY = Math.clamp(midY, halfH, FULL - halfH);
    }

    /** Draws the map into a frame. */
    public static void draw(GuiGraphicsExtractor g, int left, int top, int width, int height) {
        x = left;
        y = top;
        w = width;
        h = height;
        g.fill(x, y, x + w, y + h, 0xFF56707C);
        MapPreview m = map;
        if (m == null || !LiveLand.isBound()) {
            Skin.centred(g, Lettering.ITALIC.key("dynasty.map.none"), x + w / 2, y + h / 2, Skin.PARCHMENT, true);
            Skin.frame(g, x - 2, y - 2, w + 4, h + 4);
            return;
        }
        m.tick();
        hold();
        g.enableScissor(x, y, x + w, y + h);
        if (m.shown() == null) {
            Skin.centred(g, Lettering.ITALIC.key("dynasty.new_campaign.drawing"), x + w / 2, y + h / 2, Skin.PARCHMENT, true);
        } else {
            int side = (int) Math.round(FULL * scale());
            g.blit(GuiPipeline.TEXTURED, m.texture(), (int) Math.round(sx(0)), (int) Math.round(sy(0)), 0, 0, side, side, FULL, FULL, FULL, FULL, -1);
            if (ley != null) {
                g.blit(GuiPipeline.TEXTURED, LeyLayer.TEXTURE, (int) Math.round(sx(0)), (int) Math.round(sy(0)), 0, 0, side, side, FULL, FULL, FULL, FULL, -1);
            }
            places(g);
        }
        Skin.sprite(g, "panel/vignette", x, y, w, h, 0xA0FFFFFF);
        g.disableScissor();
        Skin.frame(g, x - 2, y - 2, w + 4, h + 4);
        Skin.text(g, Lettering.SMALL.key("dynasty.map.day", Known.world().day() + 1), x + 8, y + h - 14, Skin.PARCHMENT);
        Skin.right(g, Lettering.SMALL.key("dynasty.map.help"), x + w - 8, y + h - 14, Skin.PARCHMENT, true);
    }

    private static void places(GuiGraphicsExtractor g) {
        CampaignSettings s = LiveLand.model().map().settings();
        List<Component> tip = new ArrayList<>();
        for (SitePlan p : LiveLand.model().plans()) {
            SettlementSite site = p.info().site();
            int px = (int) Math.round(sx(pixel(s, site.x())));
            int py = (int) Math.round(sy(pixel(s, site.z())));
            if (p.info().ruined() || px < x - 20 || py < y - 20 || px > x + w + 20 || py > y + h + 20) {
                continue;
            }
            boolean big = site.type() != SettlementType.VILLAGE;
            boolean been = Known.saga().chronicle().knows(Chronicle.settlement(site.id().value()));
            int size = zoom < 2 ? big ? 9 : 0 : big ? 15 : 12;
            if (size > 0) {
                Skin.emblem(g, site.type().name().toLowerCase(java.util.Locale.ROOT), px - size / 2, py - size / 2, size);
                if (been) {
                    Skin.emblem(g, "done", px + size / 2 - 5, py - size / 2 - 5, 12);
                }
            }
            if (zoom >= (big ? 2 : 3)) {
                Component name = (big ? Lettering.BOLD : Lettering.SMALL).plain(p.info().name());
                label(g, name, px, py + size / 2 + 1, big ? 0xFF2A1A10 : 0xFF4A3420);
            }
            if (size > 0 && Math.hypot(g.mouseX() - px, g.mouseY() - py) < size / 2.0 + 2) {
                tip.add(Lettering.BOLD.plain(p.info().name()).withColor(Skin.GOLD));
                String owner = Known.realm().owners().get(site.id().value());
                tip.add(Lettering.SMALL.key("dynasty.zone." + site.type().name().toLowerCase(java.util.Locale.ROOT)).append(owner == null ? "" : ", " + owner));
                if (ley != null) {
                    double under = LiveLand.model().map().leyAt(site.x(), site.z());
                    tip.add(Lettering.SMALL.key("dynasty.map.ley." + (under > STRONG ? "strong" : under > WEAK ? "faint" : "none")).withColor(under > WEAK ? 0xFF8FD0F4 : Skin.DIM));
                }
                if (!been) {
                    tip.add(Lettering.SMALL.key("dynasty.map.unseen").withColor(Skin.DIM));
                }
            }
        }
        for (Delve d : LiveLand.model().delves()) {
            Chronicle road = Known.saga().chronicle();
            int px = (int) Math.round(sx(pixel(s, d.x())));
            int py = (int) Math.round(sy(pixel(s, d.z())));
            // Nobody draws a door on a map that they have not stood before.
            if (!road.knows(Chronicle.wild(d.place()))) {
                continue;
            }
            Skin.emblem(g, "delve", px - 6, py - 6, 13);
            boolean cleared = road.knows("delve/" + d.place());
            if (cleared) {
                Skin.emblem(g, "done", px + 1, py - 11, 12);
            }
            if (Math.hypot(g.mouseX() - px, g.mouseY() - py) < 8) {
                tip.add(Lettering.BOLD.plain(LiveLand.model().map().pointsOfInterest().get(d.place()).name()).withColor(Skin.GOLD));
                tip.add(Lettering.SMALL.key("dynasty.zone." + d.kind()));
                tip.add(Lettering.SMALL.key(cleared ? "dynasty.map.cleared" : "dynasty.map.danger." + d.tier()).withColor(cleared ? Skin.fair() : Skin.foul()));
            }
        }
        for (Topics.Rider r : Known.realm().parties()) {
            int px = (int) Math.round(sx(pixel(s, r.x())));
            int py = (int) Math.round(sy(pixel(s, r.z())));
            Skin.emblem(g, "rider", px - 5, py - 9, 11);
            if (Math.hypot(g.mouseX() - px, g.mouseY() - py + 4) < 7) {
                tip.add(Lettering.BOLD.plain(r.name()).withColor(Skin.GOLD));
                tip.add(Lettering.SMALL.key("dynasty.map.riders", r.soldiers()));
            }
        }
        for (Topics.Army a : Known.realm().armies()) {
            int px = (int) Math.round(sx(pixel(s, a.x())));
            int py = (int) Math.round(sy(pixel(s, a.z())));
            if (a.stage().equals("gathering") || a.stage().equals("waiting")) {
                // Outside the walls, not on top of the town.
                px += 13;
                py += 4;
            }
            boolean fights = a.stage().equals("facing");
            Skin.emblem(g, fights ? a.side() == 0 ? "battle_foe" : "battle" : "crest_" + a.arms(), px - 8, py - 8, 16);
            if (Math.hypot(g.mouseX() - px, g.mouseY() - py) < 9) {
                tip.add(Lettering.BOLD.key("dynasty.map.host", a.crown()).withColor(a.side() > 0 ? Skin.fair() : a.side() < 0 ? Skin.foul() : Skin.GOLD));
                tip.add(Lettering.SMALL.key("dynasty.map.host.led", a.marshal(), a.soldiers()));
                tip.add(Lettering.SMALL.key("dynasty.map.host." + a.stage(), a.against()));
                if (a.hours() >= 0) {
                    tip.add(Lettering.SMALL.key("dynasty.map.host.hours", a.hours()));
                }
            }
        }
        for (Stash t : Known.saga().chronicle().stashes()) {
            int px = (int) Math.round(sx(pixel(s, t.x())));
            int py = (int) Math.round(sy(pixel(s, t.z())));
            Skin.emblem(g, "stash", px - 6, py - 6, 12);
            if (Math.hypot(g.mouseX() - px, g.mouseY() - py) < 7) {
                tip.add(Lettering.BOLD.key("dynasty.belongings.stash").withColor(Skin.GOLD));
                tip.add(Lettering.SMALL.key("dynasty.belongings.things", t.count()));
            }
        }
        for (Topics.Mark m : Known.world().marks()) {
            if (!m.kind().equals("quest") && !m.kind().equals("side") && !m.kind().equals("work") && !m.kind().equals("horse") && !m.kind().equals("rift")) {
                continue;
            }
            int px = (int) Math.round(sx(pixel(s, m.x())));
            int py = (int) Math.round(sy(pixel(s, m.z())));
            Skin.emblem(g, m.kind(), px - 7, py - 15, 15);
            if (Math.hypot(g.mouseX() - px, g.mouseY() - py + 7) < 9) {
                tip.add(Lettering.BODY.of(m.label().show()));
            }
        }
        LocalPlayer me = Minecraft.getInstance().player;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) sx(pixel(s, me.getX())), (float) sy(pixel(s, me.getZ())));
        pose.rotate((float) Math.toRadians(me.getYRot() + 180));
        Skin.emblem(g, "you", -7, -7, 14);
        pose.popMatrix();
        if (!tip.isEmpty()) {
            g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tip, g.mouseX(), g.mouseY());
        }
    }

    /** Dark letters with a light edge, readable on any ground. */
    private static void label(GuiGraphicsExtractor g, Component text, int px, int py, int colour) {
        int left = px - Skin.width(text) / 2;
        for (int[] d : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
            Skin.ink(g, text, left + d[0], py + d[1], 0xB0F0E4C4);
        }
        Skin.ink(g, text, left, py, colour);
    }
}
