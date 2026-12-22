/**
 * Data-driven game content: goods, workshop recipes, terrain yields, cultures and chronicle text.
 *
 * <p>Content lives in {@code data/dynasty/<type>/*.json}, listed in {@code data/dynasty/index.json}. Loading
 * validates every file and every cross-reference, and reports all problems at once. Pure Java: no Minecraft or
 * Fabric imports (enforced by ArchUnit).
 */
package dev.dynasty.content;
