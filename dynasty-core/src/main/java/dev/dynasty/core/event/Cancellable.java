package dev.dynasty.core.event;

/**
 * An event that {@link Priority#EARLY} or {@link Priority#NORMAL} handlers may cancel.
 *
 * <p>Events stay immutable; cancellation state lives in the {@link EventContext} passed to handlers.
 */
public interface Cancellable extends DynastyEvent {
}
