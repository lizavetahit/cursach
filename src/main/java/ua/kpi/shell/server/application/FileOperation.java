package ua.kpi.shell.server.application;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.FileSystemNode;

/**
 * Базовий клас файлової операції. Метод {@link #execute()} задає єдиний скелет
 * (Template Method): перевірка параметрів, побудова плану, обробка елементів із
 * підтримкою скасування та прогресу, завершальні дії та запис у журнал.
 * Спадкоємці реалізують лише змінні кроки.
 */
public abstract class FileOperation {

    /** Елемент плану: вузол-джерело та (необов'язково) шлях призначення. */
    public record PlanItem(FileSystemNode source, Path target) {
    }

    protected final OperationRequest request;
    protected final OperationContext context;
    protected final OperationResult result = new OperationResult();
    private long done;
    private long total;
    private long itemsDone;
    private long itemsTotal;
    private long lastReport;

    protected FileOperation(OperationRequest request, OperationContext context) {
        this.request = request;
        this.context = context;
    }

    /** Шаблонний метод. */
    public final OperationResult execute() throws ShellException {
        validate();
        List<PlanItem> plan;
        try {
            plan = buildPlan();
        } catch (IOException e) {
            throw new ShellException("IO", "Не вдалося підготувати операцію: " + e.getMessage());
        }
        total = estimateTotal(plan);
        itemsTotal = plan.size();
        reportProgress(null, true);
        for (PlanItem item : plan) {
            if (context.isCancelled()) {
                result.cancelled();
                break;
            }
            try {
                if (processItem(item)) {
                    result.processed();
                } else {
                    result.skipped();
                }
            } catch (IOException | RuntimeException e) {
                if (context.isCancelled()) {
                    result.cancelled();
                    break;
                }
                result.fail(item.source().path().toString(), describe(e));
            }
            itemsDone++;
            done += itemWeight(item);
            reportProgress(item.source().name(), false);
        }
        onCompleted();
        reportProgress(null, true);
        writeJournal();
        return result;
    }

    /** Крок 1: перевірка параметрів (кидає ShellException при помилці). */
    protected abstract void validate() throws ShellException;

    /** Крок 2: побудова плану обробки. */
    protected abstract List<PlanItem> buildPlan() throws IOException;

    /**
     * Крок 3: обробка одного елемента.
     *
     * @return true, якщо елемент оброблено; false, якщо його пропущено
     */
    protected abstract boolean processItem(PlanItem item) throws IOException;

    /** Крок 4 (хук): завершальні дії; за замовчуванням нічого. */
    protected void onCompleted() {
    }

    /** Загальний обсяг роботи для індикатора; за замовчуванням – кількість елементів. */
    protected long estimateTotal(List<PlanItem> plan) {
        return plan.size();
    }

    /** Внесок елемента в «виконано» після його обробки; за замовчуванням 1. */
    protected long itemWeight(PlanItem item) {
        return 1;
    }

    /** Назва команди для журналу. */
    protected abstract String journalName();

    /** Додаткові поля запису журналу. */
    protected Map<String, Object> journalDetails() {
        return new LinkedHashMap<>();
    }

    /** Додає до виконаного обсягу (використовується при блоковому копіюванні файлів). */
    protected final void advance(long bytes, String current) {
        done += bytes;
        reportProgress(current, false);
    }

    protected final void reportProgress(String current, boolean force) {
        long now = System.currentTimeMillis();
        if (force || now - lastReport >= 100) {
            lastReport = now;
            context.sink().progress(done, total, itemsDone, itemsTotal, current);
        }
    }

    protected static String describe(Exception e) {
        String m = e.getMessage();
        String type = e.getClass().getSimpleName();
        if (e instanceof java.nio.file.AccessDeniedException) {
            return "Немає прав доступу: " + m;
        }
        if (e instanceof java.nio.file.NoSuchFileException) {
            return "Об'єкт не знайдено: " + m;
        }
        if (e instanceof java.nio.file.DirectoryNotEmptyException) {
            return "Каталог не порожній: " + m;
        }
        if (e instanceof java.nio.file.FileSystemException fse && fse.getReason() != null) {
            return fse.getReason() + ": " + fse.getFile();
        }
        return m == null ? type : m;
    }

    private void writeJournal() {
        Map<String, Object> rec = new LinkedHashMap<>();
        rec.put("time", System.currentTimeMillis());
        rec.put("command", journalName());
        rec.putAll(journalDetails());
        rec.put("processed", result.processedCount());
        rec.put("skipped", result.skippedCount());
        rec.put("failed", result.failures().size());
        rec.put("cancelled", result.isCancelled());
        context.repository().addJournalRecord(rec);
    }
}
