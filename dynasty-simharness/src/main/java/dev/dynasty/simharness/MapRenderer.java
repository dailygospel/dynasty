package dev.dynasty.simharness;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.Territory;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.MapGrid;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.Region;
import dev.dynasty.strategy.worldgen.River;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;

/** Draws a review map: shaded terrain, realms, roads, settlements and names. */
final class MapRenderer {
    private static final int[] TERRAIN = {0x7d9aa3, 0x86a9b3, 0xe0d2a4, 0xc3c98a, 0x8fa570, 0xb5a97e, 0xb9ad9b, 0xd3c48c,
        0x9aae8c, 0xdfe0d6, 0xe2c48b, 0x8fb8a4, 0x8c7884};
    private static final int[] SPARE = {0x2f8f8a, 0xc06a9a, 0x6b5b3e, 0x34507a, 0x9aa03a, 0x8a3b52, 0x5f6f6f, 0xd08a70};
    private static final int INK = 0x3a2a1c;
    private static final int PIXELS = 2048;

    private final ContinentMap map;
    private final StateView state;
    private final double scale;
    private final BufferedImage image = new BufferedImage(PIXELS, PIXELS, BufferedImage.TYPE_INT_RGB);
    private final Graphics2D g = image.createGraphics();
    private final List<Rectangle2D> labels = new ArrayList<>();
    private final Map<KingdomId, Color> colours = new TreeMap<>();
    private final KingdomId[] control;

    private MapRenderer(ContinentMap map, StateView state, GameContent content) {
        this.map = map;
        this.state = state;
        this.scale = (double) PIXELS / map.settings().size();
        List<Integer> used = new ArrayList<>();
        for (Kingdom k : state.standingKingdoms()) {
            int c = content.culture(k.culture()).colour();
            // A second realm of the same culture gets a banner colour of its own so borders stay readable.
            for (int i = 0; used.contains(c); i++) {
                c = SPARE[i];
            }
            used.add(c);
            colours.put(k.id(), new Color(c));
        }
        this.control = new KingdomId[map.regions().size()];
        for (Region r : map.regions()) {
            control[r.id().value()] = Territory.controller(map, state, r);
        }
    }

    static BufferedImage render(ContinentMap map, StateView state, GameContent content) {
        MapRenderer r = new MapRenderer(map, state, content);
        r.draw();
        return r.image;
    }

    static void write(BufferedImage image, Path file) throws IOException {
        ImageIO.write(image, "png", file.toFile());
    }

    private void draw() {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        ground();
        map.rivers().forEach(this::river);
        roads();
        for (SettlementSite s : map.sites()) {
            double r = radius(s.type()) + 3;
            labels.add(new Rectangle2D.Double(px(s.x()) - r, px(s.z()) - r, 2 * r, 2 * r));
        }
        realmNames();
        for (SettlementType t : SettlementType.values()) {
            map.sites().stream().filter(s -> s.type() == t).forEach(this::settlement);
        }
        map.pointsOfInterest().forEach(this::place);
        g.dispose();
    }

    private double px(int block) {
        return (block + map.settings().size() / 2.0) * scale;
    }

    private int block(int pixel) {
        return (int) (pixel / scale) - map.settings().size() / 2;
    }

    private KingdomId realmAt(int x, int z) {
        return map.regionAt(x, z).map(r -> control[r.id().value()]).orElse(null);
    }

    private void ground() {
        int step = (int) Math.max(1, Math.round(1 / scale));
        for (int py = 0; py < PIXELS; py++) {
            for (int p = 0; p < PIXELS; p++) {
                int x = block(p);
                int z = block(py);
                Terrain t = map.terrainAt(x, z);
                int c = TERRAIN[t.ordinal()];
                double h = map.heightAt(x, z);
                double light = 1;
                if (t.isWater()) {
                    light = t == Terrain.OCEAN ? 0.82 + 0.18 * Math.clamp((h - 22) / 40, 0.0, 1.0) : 1;
                } else {
                    double dx = map.heightAt(x + 12, z) - map.heightAt(x - 12, z);
                    double dz = map.heightAt(x, z + 12) - map.heightAt(x, z - 12);
                    light = Math.clamp(1 - (dx + dz) * 0.018, 0.55, 1.28);
                }
                KingdomId k = t.isWater() ? null : realmAt(x, z);
                if (k != null) {
                    Color own = colours.get(k);
                    boolean edge = false;
                    boolean near = false;
                    for (int d = 0; d < 4; d++) {
                        int ox = d == 0 ? 1 : d == 1 ? -1 : 0;
                        int oz = d == 2 ? 1 : d == 3 ? -1 : 0;
                        KingdomId a = realmAt(x + ox * step * 3, z + oz * step * 3);
                        KingdomId b = realmAt(x + ox * step * 11, z + oz * step * 11);
                        edge |= a != null && !a.equals(k);
                        near |= b != null && !b.equals(k);
                    }
                    c = mix(c, own.getRGB(), edge ? 0.85 : near ? 0.45 : 0.17);
                }
                image.setRGB(p, py, shade(c, light));
            }
        }
        coastline();
    }

    private void coastline() {
        g.setColor(new Color(INK));
        for (int py = 1; py < PIXELS - 1; py++) {
            for (int p = 1; p < PIXELS - 1; p++) {
                boolean here = map.terrainAt(block(p), block(py)).isWater();
                if (!here && (map.terrainAt(block(p + 1), block(py)).isWater() || map.terrainAt(block(p - 1), block(py)).isWater()
                        || map.terrainAt(block(p), block(py + 1)).isWater() || map.terrainAt(block(p), block(py - 1)).isWater())) {
                    image.setRGB(p, py, INK);
                }
            }
        }
    }

    private static int mix(int a, int b, double t) {
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int gr = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | gr << 8 | bl;
    }

    private static int shade(int c, double l) {
        int r = (int) Math.min(255, (c >> 16 & 255) * l);
        int gr = (int) Math.min(255, (c >> 8 & 255) * l);
        int b = (int) Math.min(255, (c & 255) * l);
        return r << 16 | gr << 8 | b;
    }

    private void river(River r) {
        g.setColor(new Color(0x5b8597));
        List<River.Point> p = r.points();
        for (int i = 1; i < p.size(); i++) {
            g.setStroke(new BasicStroke((float) Math.max(1.3, p.get(i).width() * scale * 0.8), BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            g.draw(new java.awt.geom.Line2D.Double(px(p.get(i - 1).x()), px(p.get(i - 1).z()), px(p.get(i).x()), px(p.get(i).z())));
        }
    }

    private void roads() {
        for (Road.Kind kind : new Road.Kind[] {Road.Kind.TRACK, Road.Kind.ROAD, Road.Kind.HIGHWAY}) {
            float w = kind == Road.Kind.HIGHWAY ? 2.6f : kind == Road.Kind.ROAD ? 1.8f : 1.2f;
            for (Road r : map.roads()) {
                if (r.kind() == kind) {
                    Path2D path = new Path2D.Double();
                    path.moveTo(px(r.points().get(0).x()), px(r.points().get(0).z()));
                    r.points().forEach(q -> path.lineTo(px(q.x()), px(q.z())));
                    g.setColor(new Color(0x6b4a2e));
                    g.setStroke(new BasicStroke(w, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1,
                            kind == Road.Kind.TRACK ? new float[] {5, 4} : null, 0));
                    g.draw(path);
                }
            }
        }
    }

    private static double radius(SettlementType t) {
        return t == SettlementType.TOWN ? 9 : t == SettlementType.CASTLE ? 7 : 4;
    }

    private void settlement(SettlementSite site) {
        Settlement s = state.settlements().get(site.id());
        if (s.ruined()) {
            return;
        }
        double x = px(site.x());
        double y = px(site.z());
        double r = radius(site.type());
        Color fill = colours.get(state.kingdomOf(s));
        g.setStroke(new BasicStroke(2));
        java.awt.Shape shape = switch (site.type()) {
            case TOWN -> new Rectangle2D.Double(x - r, y - r, 2 * r, 2 * r);
            case CASTLE -> {
                Path2D p = new Path2D.Double();
                p.moveTo(x, y - r * 1.3);
                p.lineTo(x + r * 1.2, y + r);
                p.lineTo(x - r * 1.2, y + r);
                p.closePath();
                yield p;
            }
            case VILLAGE -> new java.awt.geom.Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r);
        };
        g.setColor(site.type() == SettlementType.VILLAGE ? new Color(0xf3e8c8) : fill);
        g.fill(shape);
        g.setColor(new Color(INK));
        g.draw(shape);
        boolean capital = state.kingdoms().get(state.kingdomOf(s)).capital().equals(s.id());
        if (capital) {
            g.setColor(new Color(0xffe08a));
            g.fill(new java.awt.geom.Ellipse2D.Double(x - 4, y - 4, 8, 8));
        }
        int size = site.type() == SettlementType.TOWN ? 20 : site.type() == SettlementType.CASTLE ? 15 : 13;
        label(s.name(), x, y, r + 5, new Font(Font.SERIF, site.type() == SettlementType.TOWN ? Font.BOLD : Font.PLAIN, size),
                INK, true);
    }

    private void place(PointOfInterest p) {
        double x = px(p.x());
        double y = px(p.z());
        g.setColor(p.kind() == PointOfInterest.Kind.LEY_WELL ? new Color(0x2f7f8f) : new Color(0x7a2f2a));
        g.setStroke(new BasicStroke(1.8f));
        if (p.kind() == PointOfInterest.Kind.LEY_WELL) {
            g.draw(new java.awt.geom.Ellipse2D.Double(x - 3.5, y - 3.5, 7, 7));
        } else {
            g.draw(new java.awt.geom.Line2D.Double(x - 3.5, y - 3.5, x + 3.5, y + 3.5));
            g.draw(new java.awt.geom.Line2D.Double(x - 3.5, y + 3.5, x + 3.5, y - 3.5));
        }
        label(p.name(), x, y, 7, new Font(Font.SERIF, Font.ITALIC, 11), 0x5a2f2a, false);
    }

    private void realmNames() {
        for (Kingdom k : state.standingKingdoms()) {
            double x = 0;
            double y = 0;
            double w = 0;
            for (Region r : map.regions()) {
                if (k.id().equals(control[r.id().value()])) {
                    x += px(r.x()) * r.cells();
                    y += px(r.z()) * r.cells();
                    w += r.cells();
                }
            }
            if (w > 0) {
                Color c = colours.get(k.id()).darker().darker();
                int size = (int) Math.clamp(16 + Math.sqrt(w * MapGrid.CELL * MapGrid.CELL) * scale / 26, 22.0, 40.0);
                realmName(k, new Font(Font.SERIF, Font.BOLD, size), x / w, y / w, c.getRGB());
            }
        }
    }

    /** Writes a realm's name where it covers the most of its own land and the least of anything already on the map. */
    private void realmName(Kingdom k, Font font, double cx, double cy, int colour) {
        String text = k.name().toUpperCase(java.util.Locale.ROOT);
        FontMetrics m = g.getFontMetrics(font);
        double w = m.stringWidth(text);
        double h = m.getAscent();
        double best = Double.POSITIVE_INFINITY;
        double bx = cx;
        double by = cy;
        for (double y = 20 + h; y < PIXELS - 20; y += 12) {
            for (double x = 20 + w / 2; x < PIXELS - 20 - w / 2; x += 12) {
                double outside = 0;
                for (int i = 0; i <= 8; i++) {
                    outside += k.id().equals(realmAt(block((int) (x + w * (i / 8.0 - 0.5))), block((int) y))) ? 0 : 1 / 9.0;
                }
                double cost = 3 * outside + Math.hypot(x - cx, y - cy) / 400;
                if (cost >= best) {
                    continue;
                }
                Rectangle2D box = new Rectangle2D.Double(x - w / 2 - 4, y - h / 2 - 4, w + 8, h + 8);
                for (Rectangle2D other : labels) {
                    // Another name is never written over. A settlement symbol may be, at a price.
                    if (box.intersects(other)) {
                        cost += other.getWidth() > 40 ? 100 : 1;
                    }
                }
                if (cost < best) {
                    best = cost;
                    bx = x;
                    by = y;
                }
            }
        }
        write(text, font, bx - w / 2, by + h * 0.35, w, h, colour);
    }

    /** Tries positions around the anchor and leaves out an optional label if all of them would overlap. */
    private void label(String text, double x, double y, double gap, Font font, int colour, boolean required) {
        FontMetrics m = g.getFontMetrics(font);
        double w = m.stringWidth(text);
        double h = m.getAscent();
        double[][] at = new double[][] {{gap, h / 3}, {-gap - w, h / 3}, {-w / 2, gap + h * 0.8}, {-w / 2, -gap}, {gap, gap + h / 2},
                    {gap, -gap}, {-gap - w, gap + h / 2}, {-gap - w, -gap}};
        int choice = -1;
        for (int i = 0; i < at.length && choice < 0; i++) {
            Rectangle2D box = new Rectangle2D.Double(x + at[i][0], y + at[i][1] - h * 0.85, w, h);
            if (box.getMinX() > 4 && box.getMaxX() < PIXELS - 4 && labels.stream().noneMatch(box::intersects)) {
                choice = i;
            }
        }
        if (choice < 0) {
            if (!required) {
                return;
            }
            choice = 0;
        }
        write(text, font, x + at[choice][0], y + at[choice][1], w, h, colour);
    }

    private void write(String text, Font font, double x, double y, double w, double h, int colour) {
        float lx = (float) x;
        float ly = (float) y;
        labels.add(new Rectangle2D.Double(lx, ly - h * 0.85, w, h));
        g.setColor(new Color(0xd8f4ead0, true));
        java.awt.Shape outline = font.createGlyphVector(g.getFontRenderContext(), text).getOutline(lx, ly);
        g.setStroke(new BasicStroke(font.getSize() / 5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(outline);
        g.setColor(new Color(colour));
        g.fill(outline);
    }
}
