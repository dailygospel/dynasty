package dev.dynasty.core.event;

/**
 * Handles one event type.
 *
 * @param <E> event type
 */
@FunctionalInterface
public interface EventHandler<E extends DynastyEvent> {
    /**
     * Handles the event. Must not throw; if it does, the bus logs the failure and keeps dispatching.
     *
     * @param event the event
     * @param context the dispatch context
     */
    void handle(E event, EventContext context);
}
