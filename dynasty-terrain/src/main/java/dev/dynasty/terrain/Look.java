package dev.dynasty.terrain;

/**
 * What a building is made of. The templates are drawn once; a look exchanges their blocks for others of the same shape.
 * The names are those of {@link Looks}.
 *
 * @param stone masonry, e.g. {@code brick}
 * @param timber posts, boards, doors and furniture
 * @param wall what fills the panels between the posts
 * @param roof roofing
 * @param cloth awnings, blankets and flags
 */
public record Look(String stone, String timber, String wall, String roof, String cloth) {
    /** As the templates are drawn. */
    public static final Look PLAIN = new Look("grey", "dark", "white", "drawn", "drawn");

    /** @return whether nothing is exchanged */
    public boolean isPlain() {
        return equals(PLAIN);
    }

    Look roofed(String other) {
        return new Look(stone, timber, wall, other, cloth);
    }
}
