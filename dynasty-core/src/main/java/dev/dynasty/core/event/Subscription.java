package dev.dynasty.core.event;

/** A handle that removes a handler from its bus. */
public interface Subscription extends AutoCloseable {
    /** Removes the handler. Idempotent. */
    @Override
    void close();

    /** @return whether the handler is still subscribed and enabled */
    boolean isActive();
}
