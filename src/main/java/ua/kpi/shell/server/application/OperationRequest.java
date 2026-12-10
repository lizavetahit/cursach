package ua.kpi.shell.server.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Параметри файлової операції, розібрані з повідомлення клієнта. */
public record OperationRequest(String kind, List<String> sources, String target, ConflictPolicy policy,
                               String newName, String root, String query) {

    public static OperationRequest fromPayload(String kind, Map<String, Object> p) {
        List<String> sources = new ArrayList<>();
        Object s = p.get(p.containsKey("sources") ? "sources" : "paths");
        if (s instanceof List<?> l) {
            for (Object o : l) {
                sources.add(String.valueOf(o));
            }
        }
        return new OperationRequest(kind, sources, str(p.get("target")), ConflictPolicy.parse(p.get("policy")),
                str(p.get("newName")), str(p.get("root")), str(p.get("query")));
    }

    private static String str(Object o) {
        return o instanceof String s && !s.isEmpty() ? s : null;
    }
}
