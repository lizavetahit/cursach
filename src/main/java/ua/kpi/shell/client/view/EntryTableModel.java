package ua.kpi.shell.client.view;

import java.util.List;
import javax.swing.table.AbstractTableModel;
import ua.kpi.shell.client.controller.SizeFormat;
import ua.kpi.shell.client.model.DrivesState;
import ua.kpi.shell.client.model.PanelModel;
import ua.kpi.shell.client.model.SearchResultsState;
import ua.kpi.shell.common.EntryInfo;

/** Адаптер моделі панелі до таблиці Swing. */
final class EntryTableModel extends AbstractTableModel {
    static final String[] COLUMNS = {"Ім'я", "Тип", "Розмір", "Дата зміни", "Атрибути"};

    private final PanelModel panel;
    private List<EntryInfo> rows = List.of();

    EntryTableModel(PanelModel panel) {
        this.panel = panel;
    }

    void reload() {
        rows = panel.visibleEntries();
        fireTableDataChanged();
    }

    EntryInfo entryAt(int row) {
        return row >= 0 && row < rows.size() ? rows.get(row) : null;
    }

    boolean isMarked(int row) {
        EntryInfo e = entryAt(row);
        return e != null && panel.marked().contains(e.path());
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int c) {
        return COLUMNS[c];
    }

    @Override
    public Object getValueAt(int r, int c) {
        EntryInfo e = rows.get(r);
        boolean drives = panel.state() instanceof DrivesState;
        return switch (c) {
            case 0 -> {
                String n = e.name();
                if (panel.state() instanceof SearchResultsState s) {
                    n = relative(s.root(), e.path());
                }
                yield e.directory() && !drives ? "[" + n + "]" : n;
            }
            case 1 -> e.directory() ? (drives ? "диск" : "<кат.>") : e.extension();
            case 2 -> drives ? SizeFormat.bytes(e.size()) + " зайнято" : e.directory() ? "" : SizeFormat.bytes(e.size());
            case 3 -> SizeFormat.date(e.modified());
            default -> (e.readOnly() ? "R" : "") + (e.hidden() ? "H" : "");
        };
    }

    private static String relative(String root, String path) {
        try {
            return java.nio.file.Path.of(root).relativize(java.nio.file.Path.of(path)).toString();
        } catch (IllegalArgumentException ex) {
            return path;
        }
    }
}
