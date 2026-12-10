package ua.kpi.shell.server.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Підсумок виконання операції: скільки оброблено, пропущено, які об'єкти не вдалося обробити. */
public final class OperationResult {
    private int processed;
    private int skipped;
    private int found;
    private boolean cancelled;
    private final List<String[]> failures = new ArrayList<>();

    public void processed() {
        processed++;
    }

    public void skipped() {
        skipped++;
    }

    public void found(int n) {
        found += n;
    }

    public void fail(String path, String message) {
        failures.add(new String[] {path, message});
    }

    public void cancelled() {
        cancelled = true;
    }

    public int processedCount() {
        return processed;
    }

    public int skippedCount() {
        return skipped;
    }

    public int foundCount() {
        return found;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public List<String[]> failures() {
        return failures;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("processed", processed);
        m.put("skipped", skipped);
        m.put("found", found);
        m.put("cancelled", cancelled);
        List<Object> f = new ArrayList<>();
        for (String[] x : failures) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("path", x[0]);
            e.put("message", x[1]);
            f.add(e);
        }
        m.put("failures", f);
        return m;
    }
}
