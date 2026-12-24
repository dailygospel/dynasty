package dev.dynasty.mod.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whom a creature picks as its enemy, for creatures that are given one. */
@Mixin(Mob.class)
public interface MobAccessor {
    /** @return the goals that choose a target */
    @Accessor("targetSelector")
    GoalSelector dynasty$targets();
}
