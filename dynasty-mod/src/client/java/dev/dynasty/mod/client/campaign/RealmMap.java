package dev.dynasty.mod.client.campaign;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.Territory;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Genesis;
import dev.dynasty.strategy.worldgen.Region;
import dev.dynasty.strategy.worldgen.River;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A continent drawn as a small painted map: shaded land, realms in their colours, roads and settlements.
 *
 * @param settings what the map was drawn for
 * @param pixels {@value #SIZE} by {@value #SIZE} opaque ARGB pixels, row by row
 * @param owners for each pixel the index of its realm in {@code realms}, or -1
 * @param realms the standing kingdoms, largest first
 */
record RealmMap(CampaignSettings settings, int[] pixels, byte[] owners, List<Realm> realms) {
    /** Edge length in pixels. */
    static final int SIZE = 512;

    private static final int[] LAND = {0x6f909b, 0x7ba0ab, 0xdccb99, 0xbcc281, 0x88a069, 0xb0a477, 0xb3a795, 0xcfbf85,
        0x91a784, 0xdedfd6, 0xdfbd83, 0x86b09c, 0x86727e};
    private static final int[] SPARE = {0x2f8f8a, 0xc06a9a, 0x6b5b3e, 0x34507a, 0x9aa03a, 0x8a3b52, 0x5f6f6f, 0xd08a70};
    private static final int INK = 0x3a2a1c;
    private static final int ROAD = 0x6b4a2e;
    private static final int RIVER = 0x55808f;

    /**
     * A kingdom on the map.
     *
     * @param name name
     * @param colour RGB banner colour
     * @param holdings settlements it holds
     */
    record Realm(String name, int colour, int holdings) {
    }

    /** Founds the whole continent and draws it. Takes seconds, so never call it from the render thread. */
    static RealmMap paint(CampaignSettings settings, GameContent content) {
        Genesis genesis = Genesis.create(settings, content);
        return new Painter(genesis.map(), genesis.state(), content).paint();
    }

    private static final class Painter {
        private final ContinentMap map;
        private final StateView state;
        private final int[] out = new int[SIZE * SIZE];
        private final double blocks;
        private final Map<KingdomId, Integer> colours = new TreeMap<>();
        private final KingdomId[] control;

        Painter(ContinentMap map, StateView state, GameContent content) {
            this.map = map;
            this.state = state;
            this.blocks = map.settings().size() / (double) SIZE;
            for (Kingdom k : state.standingKingdoms()) {
                int c = content.culture(k.culture()).colour();
                // A second realm of one culture gets a colour of its own so that borders stay readable.
                for (int i = 0; colours.containsValue(c); i++) {
                    c = SPARE[i];
                }
                colours.put(k.id(), c);
            }
            this.control = new KingdomId[map.regions().size()];
            for (Region r : map.regions()) {
                control[r.id().value()] = Territory.controller(map, state, r);
            }
        }

        RealmMap paint() {
            KingdomId[] realm = new KingdomId[SIZE * SIZE];
            boolean[] wet = new boolean[SIZE * SIZE];
            for (int i = 0; i < out.length; i++) {
                int x = block(i % SIZE);
                int z = block(i / SIZE);
                wet[i] = map.terrainAt(x, z).isWater();
                realm[i] = wet[i] ? null : map.regionAt(x, z).map(r -> control[r.id().value()]).orElse(null);
            }
            for (int i = 0; i < out.length; i++) {
                out[i] = ground(i, realm, wet);
            }
            for (River r : map.rivers()) {
                List<River.Point> p = r.points();
                for (int i = 1; i < p.size(); i++) {
                    line(p.get(i - 1).x(), p.get(i - 1).z(), p.get(i).x(), p.get(i).z(), RIVER, p.get(i).width() > 14 ? 2 : 1, false);
                }
            }
            for (Road r : map.roads()) {
                for (int i = 1; i < r.points().size(); i++) {
                    line(r.points().get(i - 1).x(), r.points().get(i - 1).z(), r.points().get(i).x(), r.points().get(i).z(), ROAD, 1,
                            r.kind() == Road.Kind.TRACK);
                }
            }
            Map<KingdomId, Integer> holdings = new TreeMap<>();
            for (SettlementSite site : map.sites()) {
                Settlement s = state.settlements().get(site.id());
                if (!s.ruined()) {
                    holdings.merge(state.kingdomOf(s), 1, Integer::sum);
                    settlement(site, colours.get(state.kingdomOf(s)));
                }
            }
            List<Kingdom> standing = new ArrayList<>(state.standingKingdoms());
            standing.sort(Comparator.comparingInt(k -> -holdings.getOrDefault(k.id(), 0)));
            List<KingdomId> order = standing.stream().map(Kingdom::id).toList();
            byte[] owners = new byte[out.length];
            for (int i = 0; i < out.length; i++) {
                out[i] |= 0xFF000000;
                owners[i] = (byte) (realm[i] == null ? -1 : order.indexOf(realm[i]));
            }
            return new RealmMap(map.settings(), out, owners, standing.stream()
                    .map(k -> new Realm(k.name(), colours.get(k.id()), holdings.getOrDefault(k.id(), 0))).toList());
        }

        private int block(int pixel) {
            return (int) ((pixel + 0.5 - SIZE / 2.0) * blocks);
        }

        private int pixel(double block) {
            return (int) Math.floor(block / blocks + SIZE / 2.0);
        }

        private int ground(int i, KingdomId[] realm, boolean[] wet) {
            int px = i % SIZE;
            int py = i / SIZE;
            int x = block(px);
            int z = block(py);
            Terrain t = map.terrainAt(x, z);
            int c = LAND[t.ordinal()];
            if (wet[i]) {
                return t == Terrain.OCEAN ? shade(c, 0.78 + 0.22 * Math.clamp((map.heightAt(x, z) - 22) / 40, 0.0, 1.0)) : c;
            }
            boolean coast = false;
            boolean border = false;
            boolean near = false;
            for (int d = 1; d <= 4; d++) {
                for (int side = 0; side < 4; side++) {
                    int nx = px + (side == 0 ? d : side == 1 ? -d : 0);
                    int ny = py + (side == 2 ? d : side == 3 ? -d : 0);
                    if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) {
                        continue;
                    }
                    int j = ny * SIZE + nx;
                    coast |= d == 1 && wet[j];
                    if (realm[j] != null && !realm[j].equals(realm[i])) {
                        border |= d == 1;
                        near = true;
                    }
                }
            }
            if (coast) {
                return INK;
            }
            Integer own = realm[i] == null ? null : colours.get(realm[i]);
            if (own != null) {
                c = mix(c, own, border ? 0.9 : near ? 0.5 : 0.2);
            }
            int reach = (int) Math.max(12, blocks);
            double fall = map.heightAt(x + reach, z) - map.heightAt(x - reach, z) + map.heightAt(x, z + reach) - map.heightAt(x, z - reach);
            return shade(c, Math.clamp(1 - fall * 0.018, 0.6, 1.25));
        }

        private void line(double x0, double z0, double x1, double z1, int colour, int width, boolean dotted) {
            double ax = x0 / blocks;
            double ay = z0 / blocks;
            double dx = x1 / blocks - ax;
            double dy = z1 / blocks - ay;
            int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
            for (int s = 0; s <= steps; s++) {
                double t = steps == 0 ? 0 : s / (double) steps;
                int px = pixel((ax + dx * t) * blocks);
                int py = pixel((ay + dy * t) * blocks);
                if (!dotted || (px + py) % 4 < 2) {
                    box(px, py, px + width - 1, py + width - 1, colour);
                }
            }
        }

        private void settlement(SettlementSite site, int colour) {
            int x = pixel(site.x());
            int y = pixel(site.z());
            int r = site.type() == SettlementType.TOWN ? 3 : site.type() == SettlementType.CASTLE ? 2 : 1;
            box(x - r - 1, y - r - 1, x + r + 1, y + r + 1, INK);
            box(x - r, y - r, x + r, y + r, site.type() == SettlementType.VILLAGE ? 0xf3e8c8 : colour);
            if (site.type() == SettlementType.TOWN) {
                box(x - 1, y - 1, x + 1, y + 1, 0xffe08a);
            }
        }

        private void box(int x0, int y0, int x1, int y1, int colour) {
            for (int y = Math.max(0, y0); y <= Math.min(SIZE - 1, y1); y++) {
                for (int x = Math.max(0, x0); x <= Math.min(SIZE - 1, x1); x++) {
                    out[y * SIZE + x] = colour;
                }
            }
        }

        private static int mix(int a, int b, double t) {
            int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
            int g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
            int u = (int) ((a & 255) * (1 - t) + (b & 255) * t);
            return r << 16 | g << 8 | u;
        }

        private static int shade(int c, double l) {
            int r = (int) Math.min(255, (c >> 16 & 255) * l);
            int g = (int) Math.min(255, (c >> 8 & 255) * l);
            int u = (int) Math.min(255, (c & 255) * l);
            return r << 16 | g << 8 | u;
        }
    }
}
