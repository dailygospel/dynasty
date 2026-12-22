package dev.dynasty.mod.client.render;

import dev.dynasty.mod.client.mixin.ModelPartAccessor;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

/**
 * An elbow, a knee or a waist for a limb that Minecraft makes in one piece. The boxes of the limb are cut in two where it
 * bends, and a ring turned by half the angle closes the gap on the outside. Textures stay where they were.
 */
final class Joint {
    /** Half the height of the ring. More would stick out of a sharply bent arm. */
    private static final float RING = 0.95F;

    private final ModelPart lower;
    private final ModelPart ring;

    /**
     * @param limb part to cut
     * @param at height of the cut in the part's own space
     */
    Joint(ModelPart limb, float at) {
        ModelPartAccessor a = (ModelPartAccessor) (Object) limb;
        List<ModelPart.Cube> up = new ArrayList<>();
        List<ModelPart.Cube> down = new ArrayList<>();
        List<ModelPart.Cube> mid = new ArrayList<>();
        float x = 0;
        for (ModelPart.Cube c : a.dynasty$cubes()) {
            if (c.minY >= at || c.maxY <= at) {
                (c.minY >= at ? down : up).add(moved(c, c.minY >= at ? (c.minX + c.maxX) / 2 : 0, c.minY >= at ? at : 0));
                continue;
            }
            x = (c.minX + c.maxX) / 2;
            up.add(slice(c, -1000, at, 0, 0));
            down.add(slice(c, at, 1000, x, at));
            mid.add(slice(c, at - RING, at + RING, x, at));
        }
        a.dynasty$cubes(List.copyOf(up));
        lower = new ModelPart(List.copyOf(down), Map.of());
        ring = new ModelPart(List.copyOf(mid), Map.of());
        lower.setPos(x, at, 0);
        ring.setPos(x, at, 0);
        // A hair thinner, so that a straight limb does not flicker where ring and halves lie on each other.
        ring.xScale = 0.985F;
        ring.zScale = 0.985F;
        ring.visible = false;
        a.dynasty$children().put("dynasty_lower", lower);
        a.dynasty$children().put("dynasty_ring", ring);
    }

    /** @param turn rotation of the lower half against the upper, in the model's axes */
    void bend(Quaternionfc turn) {
        Bones.turn(lower, turn);
        Bones.turn(ring, new Quaternionf().slerp(turn, 0.5F));
        ring.visible = Math.abs(turn.w()) < 0.9999F;
    }

    void straighten() {
        lower.setRotation(0, 0, 0);
        ring.visible = false;
    }

    private static ModelPart.Cube moved(ModelPart.Cube c, float x, float y) {
        return x == 0 && y == 0 ? c : slice(c, -1000, 1000, x, y);
    }

    /** The part of a box between two heights, moved so that (x, y) becomes its origin. */
    private static ModelPart.Cube slice(ModelPart.Cube c, float from, float to, float x, float y) {
        List<ModelPart.Polygon> kept = new ArrayList<>();
        for (ModelPart.Polygon p : c.polygons) {
            float min = Float.MAX_VALUE;
            float max = -Float.MAX_VALUE;
            for (ModelPart.Vertex v : p.vertices()) {
                min = Math.min(min, v.y());
                max = Math.max(max, v.y());
            }
            if (max - min < 1e-4) {
                if (min >= from && min <= to) {
                    kept.add(new ModelPart.Polygon(shift(p.vertices().clone(), x, y), p.normal()));
                }
                continue;
            }
            if (max <= from || min >= to) {
                continue;
            }
            ModelPart.Vertex[] v = p.vertices().clone();
            ModelPart.Vertex[] out = new ModelPart.Vertex[4];
            for (int i = 0; i < 4; i++) {
                // The other end of the upright edge this corner lies on.
                ModelPart.Vertex other = null;
                for (ModelPart.Vertex o : v) {
                    if (o.x() == v[i].x() && o.z() == v[i].z() && o.y() != v[i].y()) {
                        other = o;
                    }
                }
                float h = Math.clamp(v[i].y(), from, to);
                float k = other == null ? 0 : (h - v[i].y()) / (other.y() - v[i].y());
                out[i] = other == null ? v[i] : new ModelPart.Vertex(v[i].x(), h, v[i].z(), v[i].u() + (other.u() - v[i].u()) * k,
                        v[i].v() + (other.v() - v[i].v()) * k);
            }
            kept.add(new ModelPart.Polygon(shift(out, x, y), p.normal()));
        }
        // A cube makes its own faces; ask for as many as needed and put ours in their place.
        EnumSet<Direction> faces = EnumSet.noneOf(Direction.class);
        for (int i = 0; i < kept.size(); i++) {
            faces.add(Direction.values()[i]);
        }
        float y0 = Math.max(c.minY, from);
        ModelPart.Cube cube = new ModelPart.Cube(0, 0, c.minX - x, y0 - y, c.minZ, c.maxX - c.minX, Math.min(c.maxY, to) - y0, c.maxZ - c.minZ,
                0, 0, 0, false, 64, 64, faces);
        for (int i = 0; i < kept.size(); i++) {
            cube.polygons[i] = kept.get(i);
        }
        return cube;
    }

    private static ModelPart.Vertex[] shift(ModelPart.Vertex[] vs, float x, float y) {
        for (int i = 0; i < vs.length; i++) {
            ModelPart.Vertex v = vs[i];
            vs[i] = new ModelPart.Vertex(v.x() - x, v.y() - y, v.z(), v.u(), v.v());
        }
        return vs;
    }
}
