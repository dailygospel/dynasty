package dev.dynasty.rpg.character;

/**
 * What a player's character looks like: places in the lists of {@code people/wardrobe.json}, counted from 0. A place beyond the
 * end of a list starts over at its beginning.
 *
 * @param woman whether it is a woman
 * @param skin colour of the skin
 * @param shade colour of the hair
 * @param eyes colour of the eyes
 * @param face face
 * @param hair haircut
 * @param beard beard; 0 is none
 * @param cloth colour of the clothes; 0 is the one that goes with the character's past
 */
public record Appearance(boolean woman, int skin, int shade, int eyes, int face, int hair, int beard, int cloth) {
    /** How many numbers {@link #pack} can give. */
    public static final int COUNT = 1 << 29;
    private static final int LONG = 16;

    /** Checks that everything fits into one number. */
    public Appearance {
        for (int n : new int[] {skin, shade, eyes, face, hair, beard, cloth}) {
            if (n < 0 || n >= LONG) {
                throw new IllegalArgumentException("No list is that long: " + n);
            }
        }
    }

    /** @return all of it in one number; odd for a woman */
    public int pack() {
        int n = cloth;
        for (int next : new int[] {beard, hair, face, eyes, shade, skin}) {
            n = n * LONG + next;
        }
        return 2 * n + (woman ? 1 : 0);
    }

    /**
     * @param packed a number from {@link #pack}
     * @return what it stands for
     */
    public static Appearance of(int packed) {
        int n = Math.floorMod(packed, COUNT);
        int[] at = new int[7];
        int rest = n >> 1;
        for (int i = 0; i < at.length; i++) {
            at[i] = rest % LONG;
            rest /= LONG;
        }
        return new Appearance((n & 1) == 1, at[0], at[1], at[2], at[3], at[4], at[5], at[6]);
    }
}
