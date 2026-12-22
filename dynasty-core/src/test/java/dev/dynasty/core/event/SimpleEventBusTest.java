package dev.dynasty.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimpleEventBusTest {
    interface WarEvent extends DynastyEvent { }

    record WarDeclared(String attacker) implements WarEvent { }

    record Attack(int damage) implements Cancellable { }

    record Plain() implements DynastyEvent { }

    @Test
    void dispatchesByPriorityThenSubscriptionOrder() {
        var bus = new SimpleEventBus();
        List<String> log = new ArrayList<>();
        bus.subscribe(WarDeclared.class, Priority.MONITOR, (e, c) -> log.add("monitor"));
        bus.subscribe(WarDeclared.class, Priority.NORMAL, (e, c) -> log.add("normal1"));
        bus.subscribe(WarDeclared.class, Priority.EARLY, (e, c) -> log.add("early"));
        bus.subscribe(WarDeclared.class, Priority.NORMAL, (e, c) -> log.add("normal2"));
        bus.subscribe(WarDeclared.class, Priority.LATE, (e, c) -> log.add("late"));
        assertTrue(bus.post(new WarDeclared("ostrane")));
        assertEquals(List.of("early", "normal1", "normal2", "late", "monitor"), log);
    }

    @Test
    void supertypeHandlersReceiveSubtypes() {
        var bus = new SimpleEventBus();
        List<Object> got = new ArrayList<>();
        bus.subscribe(WarEvent.class, (e, c) -> got.add(e));
        bus.subscribe(DynastyEvent.class, (e, c) -> got.add("any"));
        bus.post(new WarDeclared("x"));
        assertEquals(List.of(new WarDeclared("x"), "any"), got);
    }

    @Test
    void cancellationSkipsLaterHandlersButNotMonitor() {
        var bus = new SimpleEventBus();
        List<String> log = new ArrayList<>();
        bus.subscribe(Attack.class, Priority.EARLY, (e, c) -> c.cancel());
        bus.subscribe(Attack.class, Priority.NORMAL, (e, c) -> log.add("normal"));
        bus.subscribe(Attack.class, Priority.MONITOR, (e, c) -> log.add("monitor:" + c.isCancelled()));
        assertFalse(bus.post(new Attack(5)));
        assertEquals(List.of("monitor:true"), log);
    }

    @Test
    void illegalCancelIsReportedAsFailure() {
        List<HandlerFailure> failures = new ArrayList<>();
        var bus = new SimpleEventBus(failures::add, 5);
        bus.subscribe(Plain.class, (e, c) -> c.cancel());
        bus.subscribe(Attack.class, Priority.LATE, (e, c) -> c.cancel());
        assertTrue(bus.post(new Plain()));
        assertTrue(bus.post(new Attack(1)));
        assertEquals(2, failures.size());
    }

    @Test
    void throwingHandlerIsIsolatedThenDisabled() {
        List<HandlerFailure> failures = new ArrayList<>();
        var bus = new SimpleEventBus(failures::add, 3);
        List<String> log = new ArrayList<>();
        var bad = bus.subscribe(Plain.class, Priority.EARLY, (e, c) -> { throw new IllegalStateException("boom"); });
        bus.subscribe(Plain.class, (e, c) -> log.add("ok"));
        for (int i = 0; i < 5; i++) {
            bus.post(new Plain());
        }
        assertEquals(5, log.size(), "healthy handler always runs");
        assertEquals(3, failures.size(), "disabled after 3 failures");
        assertTrue(failures.get(2).disabled());
        assertFalse(bad.isActive());
    }

    @Test
    void enqueueDefersUntilDrainIncludingNestedEnqueues() {
        var bus = new SimpleEventBus();
        List<String> log = new ArrayList<>();
        bus.subscribe(WarDeclared.class, (e, c) -> {
            log.add(e.attacker());
            if (e.attacker().equals("a")) {
                bus.enqueue(new WarDeclared("b"));
            }
        });
        bus.enqueue(new WarDeclared("a"));
        assertEquals(List.of(), log);
        assertEquals(2, bus.drain());
        assertEquals(List.of("a", "b"), log);
    }

    @Test
    void infiniteEnqueueLoopIsStopped() {
        var bus = new SimpleEventBus();
        bus.subscribe(Plain.class, (e, c) -> bus.enqueue(new Plain()));
        bus.enqueue(new Plain());
        assertThrows(IllegalStateException.class, bus::drain);
        assertEquals(0, bus.queuedCount());
    }

    @Test
    void unsubscribeStopsDelivery() {
        var bus = new SimpleEventBus();
        List<String> log = new ArrayList<>();
        var sub = bus.subscribe(Plain.class, (e, c) -> log.add("x"));
        bus.post(new Plain());
        sub.close();
        sub.close();
        bus.post(new Plain());
        assertEquals(1, log.size());
    }
}
