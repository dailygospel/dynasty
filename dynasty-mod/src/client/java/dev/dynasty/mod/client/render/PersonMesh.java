package dev.dynasty.mod.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.mod.DynastyMod;
import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * A body with its clothes and armour as one skin over the skeleton, so that cloth and skin bend where a joint does. Written
 * by {@code tools/art/figure.py}: corners that follow up to three bones each, and faces with a picture of their own.
 */
final class PersonMesh {
    /** What is always there. */
    static final int BODY = 1;
    /** Lids over the eyes. */
    static final int BLINK = 2;
    /** An open mouth. */
    static final int SPEAK = 4;
    /** Hair that stands up from the head; whoever puts on a hat presses it down. */
    static final int CROWN = 8;
    /** Everything there is when eyes and mouth do nothing in particular. */
    static final int ALWAYS = BODY | CROWN;
    /** Bones of the skeleton and of the cloth and hair that swing after it. */
    static final int BONES = Skeleton.BONES;

    /** The same person twice: to be looked at closely, and from afar. */
    record Pair(PersonMesh near, PersonMesh far) {
    }

    private static final Map<String, Integer> PARTS = Map.of("body", BODY, "blink", BLINK, "speak", SPEAK, "crown", CROWN);
    private static final Map<String, Optional<Pair>> ALL = new ConcurrentHashMap<>();
    private static final float CORNER = 1 / 256F;
    private static final float TEXEL = 1 / 64F;

    // Only the render thread draws.
    private static float[] moved = new float[8192];

    /** Rows of its picture. */
    private final int high;
    private final int corners;
    private final float[] at;
    private final byte[] bones;
    private final float[] weights;
    private final int faces;
    private final short[] face;
    private final float[] uv;
    private final byte[] part;
    private final boolean[] glows;
    private final boolean[] arm;

    private PersonMesh(JsonObject o) {
        ByteBuffer c = bytes(o, "corners");
        corners = c.remaining() / 11;
        at = new float[corners * 3];
        bones = new byte[corners * 3];
        weights = new float[corners * 3];
        for (int i = 0; i < corners * 3; i += 3) {
            for (int k = 0; k < 3; k++) {
                at[i + k] = c.getShort() * CORNER;
            }
            for (int k = 0; k < 3; k++) {
                bones[i + k] = c.get();
            }
            weights[i + 1] = (c.get() & 255) / 255F;
            weights[i + 2] = (c.get() & 255) / 255F;
            weights[i] = 1 - weights[i + 1] - weights[i + 2];
        }
        int[] known = o.getAsJsonArray("parts").asList().stream().mapToInt(p -> PARTS.get(p.getAsString())).toArray();
        JsonArray size = o.getAsJsonArray("texture");
        high = size.get(1).getAsInt();
        float u = TEXEL / size.get(0).getAsFloat();
        float v = TEXEL / size.get(1).getAsFloat();
        ByteBuffer f = bytes(o, "faces");
        faces = f.remaining() / 25;
        face = new short[faces * 4];
        uv = new float[faces * 8];
        part = new byte[faces];
        glows = new boolean[faces];
        arm = new boolean[faces];
        for (int i = 0; i < faces; i++) {
            int p = f.get();
            part[i] = (byte) known[p & 127];
            glows[i] = p < 0;
            arm[i] = true;
            for (int k = 0; k < 4; k++) {
                face[i * 4 + k] = f.getShort();
                arm[i] &= isArm(face[i * 4 + k] * 3);
            }
            for (int k = 0; k < 8; k += 2) {
                uv[i * 8 + k] = (f.getShort() & 0xFFFF) * u;
                uv[i * 8 + k + 1] = (f.getShort() & 0xFFFF) * v;
            }
        }
    }

    private PersonMesh(List<PersonMesh> pieces, int hidden) {
        int c = pieces.stream().mapToInt(m -> m.corners).sum();
        int f = pieces.stream().mapToInt(m -> m.faces).sum();
        high = pieces.stream().mapToInt(m -> m.high).sum();
        corners = c;
        at = new float[c * 3];
        bones = new byte[c * 3];
        weights = new float[c * 3];
        face = new short[f * 4];
        uv = new float[f * 8];
        part = new byte[f];
        glows = new boolean[f];
        arm = new boolean[f];
        int first = 0;
        int n = 0;
        int top = 0;
        for (PersonMesh m : pieces) {
            System.arraycopy(m.at, 0, at, first * 3, m.corners * 3);
            System.arraycopy(m.bones, 0, bones, first * 3, m.corners * 3);
            System.arraycopy(m.weights, 0, weights, first * 3, m.corners * 3);
            for (int i = 0; i < m.faces; i++) {
                if ((m.part[i] & hidden) != 0) {
                    continue;
                }
                part[n] = m.part[i];
                glows[n] = m.glows[i];
                arm[n] = m.arm[i];
                for (int j = 0; j < 4; j++) {
                    face[n * 4 + j] = (short) (m.face[i * 4 + j] + first);
                    uv[n * 8 + 2 * j] = m.uv[i * 8 + 2 * j];
                    uv[n * 8 + 2 * j + 1] = (m.uv[i * 8 + 2 * j + 1] * m.high + top) / high;
                }
                n++;
            }
            first += m.corners;
            top += m.high;
        }
        faces = n;
    }

    /**
     * Makes one mesh of several. Their pictures, all equally wide, lie below each other in the picture it needs.
     *
     * @param pieces meshes to join
     * @param hidden parts to leave out, as the sum of their numbers
     * @return one mesh
     */
    static PersonMesh join(List<PersonMesh> pieces, int hidden) {
        return new PersonMesh(pieces, hidden);
    }

    private boolean isArm(int corner) {
        float w = 0;
        for (int k = 0; k < 3; k++) {
            w += bones[corner + k] >= Bone.ARM_R.ordinal() && bones[corner + k] <= Bone.HAND_L.ordinal() ? weights[corner + k] : 0;
        }
        return w > 0.55F;
    }

    private static ByteBuffer bytes(JsonObject o, String key) {
        return ByteBuffer.wrap(Base64.getDecoder().decode(o.get(key).getAsString())).order(ByteOrder.LITTLE_ENDIAN);
    }

    /**
     * @param who name of a look, like {@code odo_0}, or of a piece, like {@code wardrobe/hat/straw}
     * @return its meshes; empty if nobody has drawn it
     */
    static Optional<Pair> of(String who) {
        return ALL.computeIfAbsent(who, PersonMesh::load);
    }

    private static Optional<Pair> load(String who) {
        Identifier id = DynastyMod.id("people/" + who + ".json");
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(id)) {
            JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
            List<PersonMesh> all = new ArrayList<>();
            o.getAsJsonArray("meshes").forEach(m -> all.add(new PersonMesh(m.getAsJsonObject())));
            return Optional.of(new Pair(all.getFirst(), all.getLast()));
        } catch (IOException | RuntimeException e) {
            DynastyMod.LOG.error("Nobody looks like {}", who, e);
            return Optional.empty();
        }
    }

    /**
     * Draws it.
     *
     * @param bones where every bone has gone, from its place at rest; see {@link Skeleton}
     * @param to from body space, in pixels, to wherever the buffer expects corners
     * @param parts which parts, as the sum of their numbers
     * @param arms whether nothing but the arms is wanted
     * @param shining whether only faces are wanted on which something shines
     * @param out buffer
     * @param light packed light
     * @param overlay packed overlay
     */
    void draw(Matrix4f[] bones, Matrix4fc to, int parts, boolean arms, boolean shining, VertexConsumer out, int light, int overlay) {
        move(bones, to);
        float[] p = moved;
        // A screen draws its people mirrored, which turns every face inside out.
        float side = to.determinant3x3() < 0 ? -1 : 1;
        for (int i = 0; i < faces; i++) {
            if ((part[i] & parts) == 0 || arms && !arm[i] || shining && !glows[i]) {
                continue;
            }
            int f = i * 4;
            int a = face[f] * 3;
            int b = face[f + 1] * 3;
            int c = face[f + 2] * 3;
            int d = face[f + 3] * 3;
            float x1 = p[c] - p[a];
            float y1 = p[c + 1] - p[a + 1];
            float z1 = p[c + 2] - p[a + 2];
            float x2 = p[b] - p[d];
            float y2 = p[b + 1] - p[d + 1];
            float z2 = p[b + 2] - p[d + 2];
            float nx = y1 * z2 - z1 * y2;
            float ny = z1 * x2 - x1 * z2;
            float nz = x1 * y2 - y1 * x2;
            float n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (n < 1e-12F) {
                continue;
            }
            n *= side;
            nx /= n;
            ny /= n;
            nz /= n;
            for (int k = 3; k >= 0; k--) {
                int at = face[f + k] * 3;
                out.addVertex(p[at], p[at + 1], p[at + 2], -1, uv[i * 8 + 2 * k], uv[i * 8 + 2 * k + 1], overlay, light, nx, ny, nz);
            }
        }
    }

    private void move(Matrix4f[] skeleton, Matrix4fc to) {
        if (moved.length < corners * 3) {
            moved = new float[corners * 3];
        }
        Matrix4f[] m = new Matrix4f[BONES];
        for (int i = 0; i < BONES; i++) {
            m[i] = to.mul(skeleton[i], new Matrix4f());
        }
        for (int i = 0; i < corners * 3; i += 3) {
            float x = at[i];
            float y = at[i + 1];
            float z = at[i + 2];
            float ox = 0;
            float oy = 0;
            float oz = 0;
            for (int k = 0; k < 3; k++) {
                float w = weights[i + k];
                if (w <= 0) {
                    continue;
                }
                Matrix4f b = m[bones[i + k]];
                ox += w * (b.m00() * x + b.m10() * y + b.m20() * z + b.m30());
                oy += w * (b.m01() * x + b.m11() * y + b.m21() * z + b.m31());
                oz += w * (b.m02() * x + b.m12() * y + b.m22() * z + b.m32());
            }
            moved[i] = ox;
            moved[i + 1] = oy;
            moved[i + 2] = oz;
        }
    }
}
