package dev.dynasty.content;

import java.util.List;

/** Thrown when content is missing or invalid. Lists every problem found, not just the first. */
public final class ContentException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient List<String> problems;

    /**
     * @param problems one line per problem
     */
    public ContentException(List<String> problems) {
        super("Invalid content:\n  " + String.join("\n  ", problems));
        this.problems = List.copyOf(problems);
    }

    /** @return every problem found */
    public List<String> problems() {
        return problems;
    }
}
