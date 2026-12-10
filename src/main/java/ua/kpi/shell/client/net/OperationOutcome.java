package ua.kpi.shell.client.net;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Підсумок операції, отриманий від сервера. */
public record OperationOutcome(int processed, int skipped, int found, boolean cancelled, List<Failure> failures) {

    public record Failure(String path, String message) {
    }

    @SuppressWarnings("unchecked")
    public static OperationOutcome fromMap(Map<String, Object> m) {
        List<Failure> f = new ArrayList<>();
        if (m.get("failures") instanceof List<?> l) {
            for (Object o : l) {
                Map<String, Object> e = (Map<String, Object>) o;
                f.add(new Failure((String) e.get("path"), (String) e.get("message")));
            }
        }
        return new OperationOutcome(num(m.get("processed")), num(m.get("skipped")), num(m.get("found")),
                Boolean.TRUE.equals(m.get("cancelled")), f);
    }

    private static int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }
}
