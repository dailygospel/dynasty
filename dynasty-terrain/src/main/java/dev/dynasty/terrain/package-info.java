/**
 * The block-level shape of a campaign's land. {@link dev.dynasty.terrain.LandModel} answers, for any column, how high
 * the ground is, where water stands and what road or settlement covers it, all from the immutable continent map.
 *
 * <p>Pure Java: chunk generation, the campaign map preview and the road-walk tests share the same code, and none of it
 * needs a running game. Heights are surface planes: ground 70 means the top solid block is y=69 and feet stand at 70.
 */
package dev.dynasty.terrain;
