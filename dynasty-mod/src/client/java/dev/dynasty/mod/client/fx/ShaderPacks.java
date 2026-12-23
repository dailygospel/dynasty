package dev.dynasty.mod.client.fx;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;

/**
 * Tells Iris which part of a shader pack should draw DYNASTY's own effects. Iris leaves out whatever it does not know, so
 * without this no spell would be seen while a pack is on. Does nothing when Iris is not installed.
 */
public final class ShaderPacks {
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static final Set<RenderPipeline> TOLD = Collections.newSetFromMap(new IdentityHashMap<>());

    private ShaderPacks() {
    }

    /**
     * Makes a pipeline known to Iris.
     *
     * @param light whether it draws light, which shines by itself, or smoke, which the pack lights
     * @param pipeline what draws it
     * @return the same pipeline
     */
    static synchronized RenderPipeline known(boolean light, RenderPipeline pipeline) {
        if (IRIS && TOLD.add(pipeline)) {
            Iris.assign(light, pipeline);
        }
        return pipeline;
    }

    /** @return whether a shader pack draws the world right now */
    public static boolean inUse() {
        return IRIS && Iris.inUse();
    }

    /** @return whether what is being drawn now is only seen by the sun, for the shadows it casts */
    public static boolean inShadows() {
        return IRIS && Iris.inShadows();
    }

    /** Apart, so that the class loader never looks for Iris when it is missing. */
    private static final class Iris {
        private static boolean inUse() {
            return IrisApi.getInstance().isShaderPackInUse();
        }

        private static boolean inShadows() {
            return IrisApi.getInstance().isRenderingShadowPass();
        }

        private static void assign(boolean light, RenderPipeline pipeline) {
            // Of the programs that every pack has, the beacon's is the one for light in the air. The pack's
            // own shader replaces ours, also its colours: see Glow.PAINTED_FIRE.
            IrisApi.getInstance().assignPipeline(pipeline, light ? IrisProgram.BEACON_BEAM : IrisProgram.PARTICLES_TRANSLUCENT);
        }
    }
}
