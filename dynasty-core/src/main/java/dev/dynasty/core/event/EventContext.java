package dev.dynasty.core.event;

/** Per-dispatch context handed to handlers. */
public interface EventContext {
    /** @return whether a handler has cancelled this dispatch */
    boolean isCancelled();

    /**
     * Cancels the dispatch: later handlers below {@link Priority#MONITOR} are skipped.
     *
     * @throws IllegalStateException if the event is not {@link Cancellable} or the handler's priority may not cancel
     */
    void cancel();

    /** @return the priority of the handler currently running */
    Priority priority();
}
