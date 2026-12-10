package ua.kpi.shell.common;

import java.util.LinkedHashMap;
import java.util.Map;

/** Опис логічного диска. */
public record DriveInfo(String path, String label, String type, long total, long free, boolean ready) {

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", path);
        m.put("label", label);
        m.put("type", type);
        m.put("total", total);
        m.put("free", free);
        m.put("ready", ready);
        return m;
    }

    public static DriveInfo fromMap(Map<String, Object> m) {
        return new DriveInfo((String) m.get("path"), (String) m.get("label"), (String) m.get("type"),
                EntryInfo.num(m.get("total")), EntryInfo.num(m.get("free")), Boolean.TRUE.equals(m.get("ready")));
    }
}
