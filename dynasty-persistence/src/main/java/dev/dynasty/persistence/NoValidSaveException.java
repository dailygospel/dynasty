package dev.dynasty.persistence;

import java.util.List;

/** Thrown when no generation on disk passes validation. */
public final class NoValidSaveException extends PersistenceException {
    private static final long serialVersionUID = 1L;
    private final transient List<String> problems;

    /**
     * @param problems one entry per rejected generation
     */
    public NoValidSaveException(List<String> problems) {
        super("No valid campaign save found. Problems: " + problems);
        this.problems = List.copyOf(problems);
    }

    /** @return why each generation was rejected */
    public List<String> problems() {
        return problems;
    }
}
