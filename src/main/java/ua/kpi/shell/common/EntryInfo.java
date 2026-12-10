package ua.kpi.shell.common;

import java.util.LinkedHashMap;
import java.util.Map;

/** Опис елемента файлової системи, що передається клієнту. */
public record EntryInfo(String name, String path, boolean directory, long size, long modified,
                        boolean hidden, boolean readOnly) {

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("path", path);
        m.put("dir", directory);
        m.put("size", size);
        m.put("modified", modified);
        m.put("hidden", hidden);
        m.put("readOnly", readOnly);
        return m;
    }

    public static EntryInfo fromMap(Map<String, Object> m) {
        return new EntryInfo((String) m.get("name"), (String) m.get("path"),
                Boolean.TRUE.equals(m.get("dir")), num(m.get("size")), num(m.get("modified")),
                Boolean.TRUE.equals(m.get("hidden")), Boolean.TRUE.equals(m.get("readOnly")));
    }

    /** Розширення без крапки або порожній рядок (для каталогів завжди порожній). */
    public String extension() {
        if (directory) {
            return "";
        }
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(i + 1) : "";
    }

    static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }
}
