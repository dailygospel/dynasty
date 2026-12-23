package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.dynasty.combat.anim.Bone;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.ARGB;

/**
 * Somebody seen across a battlefield, where a whole person is no taller than a thumbnail. Every limb becomes a block, and what was
 * modelled on it is painted on the sides of that block: a person of a thousand faces does with fifty, and nobody can tell from there.
 */
final class Afar {
    /** Bones that a block follows; whatever hangs on a bone that is not named here goes with the one before it. */
    private static final int[] BLOCKS = blocks();
    /** Width of the picture. */
    static final int WIDE = 64;
    /** A side of which less than this share is covered is no side. */
    private static final double BARE = 0.12;
    /** The same for a weapon, much of whose outline is air. */
    private static final double BARE_GEAR = 0.03;

    /** Texels by which every face is taken for larger than it is, so that the edge of a blade does not fall between two of them. */
    private final float slack;
    private final int tall;
    private final double bare;
    private final PersonMesh mesh;
    /** For every texel of the picture the place in the big picture that it shows, as shares of its size; negative for none. */
    private final float[] from;
    private final int high;

    /** One side of a block: a raster of what is seen when one looks straight at it. */
    private static final class Side {
        final int bone;
        final int axis;
        final int sign;
        final int u0;
        final int v0;
        final int wide;
        final int high;
        final float[] depth;
        final float[] from;
        int x;
        int y;

        Side(int bone, int axis, int sign, int u0, int v0, int wide, int high) {
            this.bone = bone;
            this.axis = axis;
            this.sign = sign;
            this.u0 = u0;
            this.v0 = v0;
            this.wide = wide;
            this.high = high;
            depth = new float[wide * high];
            Arrays.fill(depth, Float.NEGATIVE_INFINITY);
            from = new float[wide * high * 2];
            Arrays.fill(from, -1);
        }

        /** Where the side lies: as far out as most of what it shows. */
        float plane(double bare) {
            float sum = 0;
            int n = 0;
            for (float d : depth) {
                if (d != Float.NEGATIVE_INFINITY) {
                    sum += d;
                    n++;
                }
            }
            return n < 2 || n < bare * depth.length ? Float.NaN : sign * sum / n;
        }
    }

    private static int[] blocks() {
        int[] out = new int[Skeleton.BONES];
        for (Bone b : Bone.values()) {
            Bone with = switch (b) {
                case ROOT, HIPS -> Bone.TORSO;
                case NECK -> Bone.CHEST;
                case HAND_R -> Bone.FOREARM_R;
                case HAND_L -> Bone.FOREARM_L;
                case FOOT_R -> Bone.SHIN_R;
                case FOOT_L -> Bone.SHIN_L;
                default -> b;
            };
            out[b.ordinal()] = with.ordinal();
        }
        for (int i = Skeleton.CAPE; i < out.length; i++) {
            out[i] = i < Skeleton.TAIL ? Skeleton.CAPE + 1 : Bone.HEAD.ordinal();
        }
        return out;
    }

    /** @param whole the person as they look from nearby */
    Afar(PersonMesh whole) {
        this(whole, WIDE, BARE, 0);
    }

    private Afar(PersonMesh whole, int tall, double bare, float slack) {
        this.tall = tall;
        this.bare = bare;
        this.slack = slack;
        List<List<Integer>> on = new ArrayList<>();
        for (int i = 0; i < Skeleton.BONES; i++) {
            on.add(new ArrayList<>());
        }
        for (int f = 0; f < whole.faces; f++) {
            if ((whole.part[f] & PersonMesh.ALWAYS) != 0) {
                on.get(block(whole, f)).add(f);
            }
        }
        List<Side> sides = new ArrayList<>();
        for (int b = 0; b < on.size(); b++) {
            for (int axis = 0; axis < 3 && !on.get(b).isEmpty(); axis++) {
                for (int sign = -1; sign <= 1; sign += 2) {
                    Side s = look(whole, on.get(b), b, axis, sign);
                    if (s != null && !Float.isNaN(s.plane(bare))) {
                        sides.add(s);
                    }
                }
            }
        }
        high = arrange(sides);
        from = new float[WIDE * high * 2];
        Arrays.fill(from, -1);
        mesh = build(sides);
    }

    /**
     * @param whole a weapon or shield, one texel of whose picture is as large as one unit
     * @param tall how many texels it may be high
     * @return the same as a few pictures of its sides
     */
    static Afar gear(PersonMesh whole, int tall) {
        return new Afar(whole, tall, BARE_GEAR, 0.5F);
    }

    PersonMesh mesh() {
        return mesh;
    }

    /** @return rows of the small picture */
    int high() {
        return high;
    }

    /**
     * Paints the sides of all blocks.
     *
     * @param big the picture of the whole person
     * @return the small picture
     */
    NativeImage paint(NativeImage big) {
        NativeImage out = new NativeImage(WIDE, high, true);
        for (int i = 0; i < WIDE * high; i++) {
            if (from[2 * i] >= 0) {
                int x = Math.clamp((int) (from[2 * i] * big.getWidth()), 0, big.getWidth() - 1);
                int y = Math.clamp((int) (from[2 * i + 1] * big.getHeight()), 0, big.getHeight() - 1);
                int c = big.getPixel(x, y);
                out.setPixel(i % WIDE, i / WIDE, ARGB.alpha(c) < 26 ? 0 : c);
            }
        }
        return out;
    }

    // ---- blocks

    /** The bone that has most to say about a face. */
    private static int block(PersonMesh m, int face) {
        float[] w = new float[Skeleton.BONES];
        for (int k = 0; k < 4; k++) {
            int c = m.face[face * 4 + k] * 3;
            for (int i = 0; i < 3; i++) {
                w[BLOCKS[m.bones[c + i]]] += m.weights[c + i];
            }
        }
        int best = 0;
        for (int i = 1; i < w.length; i++) {
            best = w[i] > w[best] ? i : best;
        }
        return best;
    }

    /** Looks at a block along an axis: 0 from the side, 1 from above or below, 2 from the front or back. */
    private Side look(PersonMesh m, List<Integer> faces, int bone, int axis, int sign) {
        int a = axis == 0 ? 2 : 0;
        int b = axis == 1 ? 2 : 1;
        float[] low = {Float.MAX_VALUE, Float.MAX_VALUE};
        float[] top = {-Float.MAX_VALUE, -Float.MAX_VALUE};
        List<Integer> seen = new ArrayList<>();
        for (int f : faces) {
            if (normal(m, f, axis) * sign > 0.35F) {
                seen.add(f);
                for (int k = 0; k < 4; k++) {
                    int c = m.face[f * 4 + k] * 3;
                    low[0] = Math.min(low[0], m.at[c + a]);
                    low[1] = Math.min(low[1], m.at[c + b]);
                    top[0] = Math.max(top[0], m.at[c + a]);
                    top[1] = Math.max(top[1], m.at[c + b]);
                }
            }
        }
        if (seen.isEmpty()) {
            return null;
        }
        int u0 = (int) Math.floor(low[0] + 0.25F);
        int v0 = (int) Math.floor(low[1] + 0.25F);
        int wide = Math.clamp((int) Math.ceil(top[0] - 0.25F) - u0, 1, WIDE);
        int high = Math.clamp((int) Math.ceil(top[1] - 0.25F) - v0, 1, tall);
        Side s = new Side(bone, axis, sign, u0, v0, wide, high);
        for (int f : seen) {
            half(m, f, 0, 1, 2, a, b, s);
            half(m, f, 0, 2, 3, a, b, s);
        }
        return s;
    }

    private static float normal(PersonMesh m, int f, int axis) {
        int[] c = new int[4];
        for (int k = 0; k < 4; k++) {
            c[k] = m.face[f * 4 + k] * 3;
        }
        float[] p = new float[3];
        float[] q = new float[3];
        for (int i = 0; i < 3; i++) {
            p[i] = m.at[c[2] + i] - m.at[c[0] + i];
            q[i] = m.at[c[1] + i] - m.at[c[3] + i];
        }
        float x = p[1] * q[2] - p[2] * q[1];
        float y = p[2] * q[0] - p[0] * q[2];
        float z = p[0] * q[1] - p[1] * q[0];
        float n = (float) Math.sqrt(x * x + y * y + z * z);
        return n < 1e-9F ? 0 : (axis == 0 ? x : axis == 1 ? y : z) / n;
    }

    /** One of the two triangles of a face, seen by a side. */
    private void half(PersonMesh m, int f, int i, int j, int k, int a, int b, Side s) {
        int ci = m.face[f * 4 + i] * 3;
        int cj = m.face[f * 4 + j] * 3;
        int ck = m.face[f * 4 + k] * 3;
        float x0 = m.at[ci + a];
        float y0 = m.at[ci + b];
        float x1 = m.at[cj + a] - x0;
        float y1 = m.at[cj + b] - y0;
        float x2 = m.at[ck + a] - x0;
        float y2 = m.at[ck + b] - y0;
        float area = x1 * y2 - x2 * y1;
        if (Math.abs(area) < 1e-6F) {
            return;
        }
        int left = Math.max(0, (int) Math.floor(x0 + Math.min(0, Math.min(x1, x2)) - 0.5F) - s.u0);
        int right = Math.min(s.wide - 1, (int) Math.ceil(x0 + Math.max(0, Math.max(x1, x2)) - 0.5F) - s.u0);
        int low = Math.max(0, (int) Math.floor(y0 + Math.min(0, Math.min(y1, y2)) - 0.5F) - s.v0);
        int top = Math.min(s.high - 1, (int) Math.ceil(y0 + Math.max(0, Math.max(y1, y2)) - 0.5F) - s.v0);
        float far = slack / Math.abs(area);
        float edgeP = -0.001F - far * (float) Math.hypot(x2, y2);
        float edgeQ = -0.001F - far * (float) Math.hypot(x1, y1);
        float edgeR = -0.001F - far * (float) Math.hypot(x1 - x2, y1 - y2);
        for (int v = low; v <= top; v++) {
            for (int u = left; u <= right; u++) {
                float px = s.u0 + u + 0.5F - x0;
                float py = s.v0 + v + 0.5F - y0;
                float p = (px * y2 - x2 * py) / area;
                float q = (x1 * py - px * y1) / area;
                if (p < edgeP || q < edgeQ || 1 - p - q < edgeR) {
                    continue;
                }
                float r = 1 - p - q;
                float d = s.sign * (r * m.at[ci + s.axis] + p * m.at[cj + s.axis] + q * m.at[ck + s.axis]);
                int at = v * s.wide + u;
                if (d > s.depth[at]) {
                    s.depth[at] = d;
                    for (int t = 0; t < 2; t++) {
                        s.from[at * 2 + t] = r * m.uv[f * 8 + i * 2 + t] + p * m.uv[f * 8 + j * 2 + t] + q * m.uv[f * 8 + k * 2 + t];
                    }
                }
            }
        }
    }

    // ---- the picture and the mesh

    /** Finds a place in the picture for every side, tallest first, in rows. */
    private static int arrange(List<Side> sides) {
        sides.sort((p, q) -> q.high - p.high);
        int x = 0;
        int y = 0;
        int row = 0;
        for (Side s : sides) {
            if (x + s.wide > WIDE) {
                x = 0;
                y += row;
                row = 0;
            }
            s.x = x;
            s.y = y;
            x += s.wide;
            row = Math.max(row, s.high);
        }
        return Math.max(1, y + row);
    }

    private PersonMesh build(List<Side> sides) {
        int n = sides.size();
        float[] at = new float[n * 12];
        byte[] bones = new byte[n * 12];
        float[] weights = new float[n * 12];
        short[] face = new short[n * 4];
        float[] uv = new float[n * 8];
        for (int i = 0; i < n; i++) {
            Side s = sides.get(i);
            for (int v = 0; v < s.high; v++) {
                for (int u = 0; u < s.wide; u++) {
                    int to = ((s.y + v) * WIDE + s.x + u) * 2;
                    from[to] = s.from[(v * s.wide + u) * 2];
                    from[to + 1] = s.from[(v * s.wide + u) * 2 + 1];
                }
            }
            int a = s.axis == 0 ? 2 : 0;
            int b = s.axis == 1 ? 2 : 1;
            float plane = s.plane(bare);
            for (int k = 0; k < 4; k++) {
                int right = k == 1 || k == 2 ? 1 : 0;
                int up = k >> 1;
                int c = i * 12 + k * 3;
                at[c + a] = s.u0 + right * s.wide;
                at[c + b] = s.v0 + up * s.high;
                at[c + s.axis] = plane;
                bones[c] = (byte) s.bone;
                weights[c] = 1;
                face[i * 4 + k] = (short) (i * 4 + k);
                uv[i * 8 + k * 2] = (s.x + right * s.wide) / (float) WIDE;
                uv[i * 8 + k * 2 + 1] = (s.y + up * s.high) / (float) high;
            }
        }
        PersonMesh m = new PersonMesh(high, at, bones, weights, face, uv);
        for (int i = 0; i < n; i++) {
            // Corners run round the outside the way all others do.
            if (normal(m, i, sides.get(i).axis) * sides.get(i).sign < 0) {
                short c = face[i * 4 + 1];
                face[i * 4 + 1] = face[i * 4 + 3];
                face[i * 4 + 3] = c;
                for (int t = 0; t < 2; t++) {
                    float x = uv[i * 8 + 2 + t];
                    uv[i * 8 + 2 + t] = uv[i * 8 + 6 + t];
                    uv[i * 8 + 6 + t] = x;
                }
            }
        }
        return m;
    }
}
