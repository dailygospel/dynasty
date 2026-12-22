package dev.dynasty.persistence;

/** Base class for persistence failures. */
public class PersistenceException extends Exception {
    private static final long serialVersionUID = 1L;

    /**
     * @param message description
     */
    public PersistenceException(String message) {
        super(message);
    }

    /**
     * @param message description
     * @param cause cause
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
