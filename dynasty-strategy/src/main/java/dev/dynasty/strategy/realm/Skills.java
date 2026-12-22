package dev.dynasty.strategy.realm;

/**
 * A lord's coarse abilities, each 0..20.
 *
 * @param martial war
 * @param stewardship governing
 * @param diplomacy persuasion
 * @param learning scholarship and magic
 */
public record Skills(int martial, int stewardship, int diplomacy, int learning) {
}
