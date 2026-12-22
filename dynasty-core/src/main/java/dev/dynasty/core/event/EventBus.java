package dev.dynasty.core.event;

/**
 * Synchronous, single-threaded event bus.
 *
 * <p>Handlers for an event's exact class and for every supertype/interface it implements are called. Use
 * {@link #enqueue} for events raised while mutating state inside a tick, then {@link #drain} at the tick boundary.
 */
public interface EventBus {
    /**
     * Subscribes a handler.
     *
     * @param type event type (supertypes receive subtype events)
     * @param priority ordering bucket
     * @param handler the handler
     * @param <E> event type
     * @return a subscription handle
     */
    <E extends DynastyEvent> Subscription subscribe(Class<E> type, Priority priority, EventHandler<? super E> handler);

    /**
     * Subscribes at {@link Priority#NORMAL}.
     *
     * @param type event type
     * @param handler the handler
     * @param <E> event type
     * @return a subscription handle
     */
    default <E extends DynastyEvent> Subscription subscribe(Class<E> type, EventHandler<? super E> handler) {
        return subscribe(type, Priority.NORMAL, handler);
    }

    /**
     * Dispatches immediately.
     *
     * @param event the event
     * @return {@code true} if the event was not cancelled
     */
    boolean post(DynastyEvent event);

    /**
     * Queues an event for the next {@link #drain()}.
     *
     * @param event the event
     */
    void enqueue(DynastyEvent event);

    /**
     * Dispatches queued events in FIFO order, including any enqueued while draining.
     *
     * @return number of events dispatched
     */
    int drain();
}
