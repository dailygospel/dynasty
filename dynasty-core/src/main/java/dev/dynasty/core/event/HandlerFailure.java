package dev.dynasty.core.event;

/**
 * Reported when a handler throws.
 *
 * @param event the event being dispatched
 * @param handlerDescription description of the failing handler
 * @param error the thrown error
 * @param disabled whether the handler has now been disabled after repeated failures
 */
public record HandlerFailure(DynastyEvent event, String handlerDescription, Throwable error, boolean disabled) {
}
