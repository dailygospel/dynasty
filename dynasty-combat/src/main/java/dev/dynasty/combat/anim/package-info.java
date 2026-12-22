/**
 * The skeleton all humanoids share, and the animations that move it. The server samples the same clips to find out where a
 * blade is, so what players see is what hits.
 *
 * <p>Poses are in <i>body space</i>: pixels (16 to a block), Y up, facing +Z with the left hand towards +X, which is how a
 * Minecraft entity with yaw 0 stands in the world.
 */
package dev.dynasty.combat.anim;
