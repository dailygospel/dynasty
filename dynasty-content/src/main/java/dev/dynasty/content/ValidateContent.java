package dev.dynasty.content;

/** Entry point of {@code ./gradlew validateContent}. */
public final class ValidateContent {
    private ValidateContent() {
    }

    /**
     * Loads all shipped content; exits non-zero with every problem listed if any is invalid.
     *
     * @param args unused
     */
    public static void main(String[] args) {
        try {
            GameContent c = GameContent.loadBundled();
            System.out.printf("Content OK: %d goods, %d recipes, %d terrains, %d cultures%n",
                    c.goods().size(), c.recipes().size(), c.terrains().size(), c.cultures().size());
        } catch (ContentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }
}
