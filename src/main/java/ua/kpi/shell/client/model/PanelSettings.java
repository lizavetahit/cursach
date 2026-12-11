package ua.kpi.shell.client.model;

import java.util.LinkedHashMap;
import java.util.Map;
import ua.kpi.shell.common.Prototype;

/** Налаштування панелі: сортування, показ прихованих, останній каталог. Прототип: copy() дзеркалить панель. */
public final class PanelSettings implements Prototype<PanelSettings> {

    public enum SortColumn { NAME, EXT, SIZE, DATE }

    private boolean showHidden;
    private SortColumn sortColumn = SortColumn.NAME;
    private boolean ascending = true;
    private String lastPath = "";

    public boolean showHidden() {
        return showHidden;
    }

    public void showHidden(boolean v) {
        showHidden = v;
    }

    public SortColumn sortColumn() {
        return sortColumn;
    }

    public boolean ascending() {
        return ascending;
    }

    public String lastPath() {
        return lastPath;
    }

    public void lastPath(String p) {
        lastPath = p == null ? "" : p;
    }

    /** Натискання на заголовок стовпця: повторне натискання змінює напрямок. */
    public void sortBy(SortColumn c) {
        if (c == sortColumn) {
            ascending = !ascending;
        } else {
            sortColumn = c;
            ascending = true;
        }
    }

    @Override
    public PanelSettings clone() {
        PanelSettings s = new PanelSettings();
        s.showHidden = showHidden;
        s.sortColumn = sortColumn;
        s.ascending = ascending;
        s.lastPath = lastPath;
        return s;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("showHidden", showHidden);
        m.put("sort", sortColumn.name());
        m.put("ascending", ascending);
        m.put("lastPath", lastPath);
        return m;
    }

    public static PanelSettings fromMap(Map<String, Object> m) {
        PanelSettings s = new PanelSettings();
        if (m == null) {
            return s;
        }
        s.showHidden = Boolean.TRUE.equals(m.get("showHidden"));
        try {
            s.sortColumn = SortColumn.valueOf(String.valueOf(m.getOrDefault("sort", "NAME")));
        } catch (IllegalArgumentException e) {
            s.sortColumn = SortColumn.NAME;
        }
        s.ascending = !Boolean.FALSE.equals(m.get("ascending"));
        s.lastPath = m.get("lastPath") instanceof String p ? p : "";
        return s;
    }
}
