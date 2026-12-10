package ua.kpi.shell.server.application;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.server.infrastructure.PathGuard;
import ua.kpi.shell.server.infrastructure.ShellRepository;

/** Контекст виконання однієї операції: прапорець скасування, канал подій і спільні сервіси. */
public final class OperationContext {

    /** Канал, яким операція повідомляє клієнта про хід виконання. */
    public interface EventSink {
        void progress(long done, long total, long itemsDone, long itemsTotal, String current);

        void found(List<EntryInfo> batch);
    }

    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final PathGuard guard;
    private final ShellRepository repository;
    private final EventSink sink;

    public OperationContext(PathGuard guard, ShellRepository repository, EventSink sink) {
        this.guard = guard;
        this.repository = repository;
        this.sink = sink;
    }

    public void cancel() {
        cancelled.set(true);
    }

    public boolean isCancelled() {
        return cancelled.get() || Thread.currentThread().isInterrupted();
    }

    public PathGuard guard() {
        return guard;
    }

    public ShellRepository repository() {
        return repository;
    }

    public EventSink sink() {
        return sink;
    }
}
