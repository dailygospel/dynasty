package dev.dynasty.core.event;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Default {@link EventBus}. Not thread-safe: each bus is owned by one thread (the logical server thread).
 *
 * <p>Crash resistance: a throwing handler never aborts dispatch. After {@code maxConsecutiveFailures} consecutive
 * failures the handler is disabled and reported via the failure listener.
 */
public final class SimpleEventBus implements EventBus {
    /** Default number of consecutive failures before a handler is disabled. */
    public static final int DEFAULT_MAX_FAILURES = 5;
    /** Guard against handlers that enqueue forever. */
    public static final int MAX_DRAIN = 100_000;

    private final Map<Class<?>, List<Registration<?>>> handlers = new HashMap<>();
    private final Map<Class<?>, List<Registration<?>>> resolved = new HashMap<>();
    private final Deque<DynastyEvent> queue = new ArrayDeque<>();
    private final Consumer<HandlerFailure> failureListener;
    private final int maxConsecutiveFailures;
    private final AtomicLong order = new AtomicLong();

    /** Creates a bus that ignores handler failures (they are still isolated). */
    public SimpleEventBus() {
        this(f -> { }, DEFAULT_MAX_FAILURES);
    }

    /**
     * Creates a bus.
     *
     * @param failureListener notified whenever a handler throws
     * @param maxConsecutiveFailures failures before a handler is disabled; must be positive
     */
    public SimpleEventBus(Consumer<HandlerFailure> failureListener, int maxConsecutiveFailures) {
        this.failureListener = Objects.requireNonNull(failureListener);
        if (maxConsecutiveFailures <= 0) {
            throw new IllegalArgumentException("maxConsecutiveFailures must be > 0");
        }
        this.maxConsecutiveFailures = maxConsecutiveFailures;
    }

    @Override
    public <E extends DynastyEvent> Subscription subscribe(Class<E> type, Priority priority,
                                                            EventHandler<? super E> handler) {
        Objects.requireNonNull(type);
        Objects.requireNonNull(priority);
        Objects.requireNonNull(handler);
        Registration<E> reg = new Registration<>(type, priority, handler, order.getAndIncrement());
        handlers.computeIfAbsent(type, k -> new ArrayList<>()).add(reg);
        resolved.clear();
        return reg;
    }

    @Override
    public boolean post(DynastyEvent event) {
        Objects.requireNonNull(event);
        List<Registration<?>> regs = resolve(event.getClass());
        Ctx ctx = new Ctx(event instanceof Cancellable);
        for (Registration<?> reg : regs) {
            if (!reg.active) {
                continue;
            }
            if (ctx.cancelled && reg.priority != Priority.MONITOR) {
                continue;
            }
            ctx.current = reg.priority;
            try {
                reg.invoke(event, ctx);
                reg.consecutiveFailures = 0;
            } catch (RuntimeException | LinkageError | AssertionError e) {
                reg.consecutiveFailures++;
                boolean disable = reg.consecutiveFailures >= maxConsecutiveFailures;
                if (disable) {
                    reg.active = false;
                }
                failureListener.accept(new HandlerFailure(event, reg.toString(), e, disable));
            }
        }
        return !ctx.cancelled;
    }

    @Override
    public void enqueue(DynastyEvent event) {
        queue.addLast(Objects.requireNonNull(event));
    }

    @Override
    public int drain() {
        int n = 0;
        DynastyEvent e;
        while ((e = queue.pollFirst()) != null) {
            if (++n > MAX_DRAIN) {
                queue.clear();
                throw new IllegalStateException("Event drain exceeded " + MAX_DRAIN + " events; likely an enqueue loop");
            }
            post(e);
        }
        return n;
    }

    /** @return number of events waiting for {@link #drain()} */
    public int queuedCount() {
        return queue.size();
    }

    private List<Registration<?>> resolve(Class<?> eventClass) {
        return resolved.computeIfAbsent(eventClass, cls -> {
            List<Registration<?>> out = new ArrayList<>();
            for (Class<?> t : typeHierarchy(cls)) {
                out.addAll(handlers.getOrDefault(t, List.of()));
            }
            out.sort((a, b) -> {
                int c = a.priority.compareTo(b.priority);
                return c != 0 ? c : Long.compare(a.order, b.order);
            });
            return Collections.unmodifiableList(out);
        });
    }

    private static Set<Class<?>> typeHierarchy(Class<?> cls) {
        Set<Class<?>> out = new LinkedHashSet<>();
        Deque<Class<?>> todo = new ArrayDeque<>();
        todo.add(cls);
        while (!todo.isEmpty()) {
            Class<?> c = todo.poll();
            if (!DynastyEvent.class.isAssignableFrom(c) || !out.add(c)) {
                continue;
            }
            if (c.getSuperclass() != null) {
                todo.add(c.getSuperclass());
            }
            todo.addAll(List.of(c.getInterfaces()));
        }
        return out;
    }

    private final class Registration<E extends DynastyEvent> implements Subscription {
        final Class<E> type;
        final Priority priority;
        final EventHandler<? super E> handler;
        final long order;
        boolean active = true;
        int consecutiveFailures;

        Registration(Class<E> type, Priority priority, EventHandler<? super E> handler, long order) {
            this.type = type;
            this.priority = priority;
            this.handler = handler;
            this.order = order;
        }

        void invoke(DynastyEvent event, EventContext ctx) {
            handler.handle(type.cast(event), ctx);
        }

        @Override
        public void close() {
            active = false;
            List<Registration<?>> list = handlers.get(type);
            if (list != null && list.remove(this)) {
                resolved.clear();
            }
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public String toString() {
            return "Handler[" + type.getSimpleName() + "@" + priority + "#" + order + " " + handler + "]";
        }
    }

    private static final class Ctx implements EventContext {
        final boolean cancellable;
        boolean cancelled;
        Priority current = Priority.NORMAL;

        Ctx(boolean cancellable) {
            this.cancellable = cancellable;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void cancel() {
            if (!cancellable) {
                throw new IllegalStateException("Event is not Cancellable");
            }
            if (!current.mayCancel()) {
                throw new IllegalStateException(current + " handlers may not cancel");
            }
            cancelled = true;
        }

        @Override
        public Priority priority() {
            return current;
        }
    }
}
