package dev.dynasty.persistence;

/** Thrown when a save was written by a newer DYNASTY version. Downgrades are refused, never truncated. */
public final class NewerSaveException extends PersistenceException {
    private static final long serialVersionUID = 1L;

    /**
     * @param section section id
     * @param found version on disk
     * @param supported newest version this build understands
     */
    public NewerSaveException(String section, int found, int supported) {
        super("Section '" + section + "' has schema v" + found + " but this build supports up to v" + supported
                + ". The save was made by a newer version of DYNASTY.");
    }
}
