package dev.dynasty.core.id;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A stable, namespaced identifier for content and data ({@code namespace:path}).
 *
 * <p>Same character rules as Minecraft resource locations so ids can be passed across the bridge unchanged.
 *
 * @param namespace lowercase namespace, e.g. {@code dynasty}
 * @param path lowercase path, may contain {@code /}
 */
public record DynastyId(String namespace, String path) implements Comparable<DynastyId> {
    /** Default namespace for DYNASTY's own content. */
    public static final String DEFAULT_NAMESPACE = "dynasty";

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");

    /** Validates both parts. */
    public DynastyId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (!NAMESPACE.matcher(namespace).matches()) {
            throw new IllegalArgumentException("Invalid namespace: '" + namespace + "'");
        }
        if (!PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("Invalid path: '" + path + "'");
        }
    }

    /**
     * Creates an id in the {@value #DEFAULT_NAMESPACE} namespace.
     *
     * @param path the path
     * @return the id
     */
    public static DynastyId of(String path) {
        return new DynastyId(DEFAULT_NAMESPACE, path);
    }

    /**
     * Parses {@code namespace:path}, or {@code path} (default namespace).
     *
     * @param text the text to parse
     * @return the id
     * @throws IllegalArgumentException if the text is not a valid id
     */
    public static DynastyId parse(String text) {
        Objects.requireNonNull(text, "text");
        int colon = text.indexOf(':');
        if (colon < 0) {
            return of(text);
        }
        if (text.indexOf(':', colon + 1) >= 0) {
            throw new IllegalArgumentException("Invalid id (multiple ':'): '" + text + "'");
        }
        return new DynastyId(text.substring(0, colon), text.substring(colon + 1));
    }

    @Override
    public int compareTo(DynastyId o) {
        int c = namespace.compareTo(o.namespace);
        return c != 0 ? c : path.compareTo(o.path);
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }
}
