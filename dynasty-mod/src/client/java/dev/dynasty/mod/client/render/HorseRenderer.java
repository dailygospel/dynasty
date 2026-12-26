package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.fx.ShaderPacks;
import dev.dynasty.mod.client.mount.Canter;
import dev.dynasty.mod.client.prefs.Pace;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.mount.Warhorse;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/** Draws horses: a body in one of eight coats, its saddle, and the colours of whomever it carries to war. */
public final class HorseRenderer extends EntityRenderer<Warhorse, HorseState> {
    private static final Map<String, Identifier> PICTURES = new ConcurrentHashMap<>();
    /** Squared blocks beyond which the simpler mesh does. */
    private static final double FAR = 22 * 22;
    /** From this weight on a horse carries cloth and steel of its own. */
    private static final double HEAVY = 1.2;
    private static final int LIES = 240;
    private static final float SINKS = 20;
    private static final int BARE = PersonMesh.BODY | PersonMesh.SADDLE;

    private final boolean heavy;

    /**
     * @param context renderer context
     * @param weight how heavy the horse is
     */
    public HorseRenderer(EntityRendererProvider.Context context, double weight) {
        super(context);
        heavy = weight > HEAVY;
        shadowRadius = 0.85F;
    }

    @Override
    public HorseState createRenderState() {
        return new HorseState();
    }

    @Override
    public boolean shouldShowName(Warhorse horse, double distance) {
        return false;
    }

    /** Head and tail reach out of the box a horse stands in. */
    @Override
    protected AABB getBoundingBoxForCulling(Warhorse horse, float partial) {
        return super.getBoundingBoxForCulling(horse, partial).inflate(0.9, 0.5, 0.9);
    }

    @Override
    public void extractRenderState(Warhorse horse, HorseState state, float partial) {
        super.extractRenderState(horse, state, partial);
        Canter c = Canter.of(horse);
        state.bones = c.bones(partial);
        state.coat = horse.coat();
        state.colours = horse.colours();
        state.barded = heavy;
        state.ridden = horse.isVehicle();
        state.wild = horse.isWild();
        state.size = Horses.size(horse.steed());
        state.facing = horse.getYRot(partial);
        state.sunk = Math.clamp((c.down() + partial - LIES + SINKS) / SINKS, 0, 1);
        state.overlay = OverlayTexture.pack(OverlayTexture.u(horse.hurtTime > 8 ? 0.16F : 0), OverlayTexture.v(false));
    }

    @Override
    public void submit(HorseState state, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        if (!state.isInvisible) {
            stack.pushPose();
            stack.rotateDegrees(Axis.YP, -state.facing);
            stack.scale(state.size, state.size, state.size);
            stack.translate(0, -0.7F * state.sunk, 0);
            // A shadow shows no more than an outline.
            boolean far = ShaderPacks.inShadows() || state.distanceToCameraSq > FAR * Pace.sight();
            // Nobody stands in the world whose picture is drawn in a book.
            PersonMesh.View view = PersonMesh.View.now(state.distanceToCameraSq > 0);
            boolean clad = !state.colours.isEmpty();
            draw("horse", "horse_" + state.coat, far, state.wild ? PersonMesh.BODY : BARE | (state.ridden ? PersonMesh.REINS : 0), view, state, stack, out);
            if (clad) {
                draw("barding", "barding_" + state.colours, far, PersonMesh.BLANKET | (state.barded ? PersonMesh.TRAPPER | PersonMesh.STEEL : 0), view, state, stack, out);
            }
            stack.popPose();
        }
        super.submit(state, stack, out, camera);
    }

    private static void draw(String mesh, String picture, boolean far, int parts, PersonMesh.View view, HorseState state, PoseStack stack, SubmitNodeCollector out) {
        PersonMesh.at("horses/" + mesh).ifPresent(pair -> {
            PersonMesh m = far ? pair.far() : pair.near();
            Identifier id = PICTURES.computeIfAbsent(picture + (far ? "_far" : ""), p -> DynastyMod.id("textures/entity/horse/" + p + ".png"));
            out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(id),
                    (pose, buffer) -> m.draw(state.bones, new Matrix4f(pose.pose()).scale(1 / 16F), parts, false, false, PersonMesh.Place.ALL, view, buffer, state.lightCoords, state.overlay));
        });
    }
}
