package dev.dynasty.mod.client.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Why a mixin: the boxes of a finished model part are private, and joints have to cut them in two. */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {
    /** @return boxes */
    @Accessor("cubes")
    List<ModelPart.Cube> dynasty$cubes();

    /** @param cubes new boxes */
    @Mutable
    @Accessor("cubes")
    void dynasty$cubes(List<ModelPart.Cube> cubes);

    /** @return parts that hang from this one */
    @Accessor("children")
    Map<String, ModelPart> dynasty$children();
}
