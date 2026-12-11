package ua.kpi.shell.client.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import ua.kpi.shell.common.EntryInfo;

/** Панель показує результати пошуку; результати надходять порціями під час пошуку. */
public final class SearchResultsState implements PanelState {
    private final String root;
    private final String query;
    private final List<EntryInfo> results = new ArrayList<>();

    public SearchResultsState(String root, String query) {
        this.root = root;
        this.query = query;
    }

    public void add(List<EntryInfo> found) {
        results.addAll(found);
    }

    public String root() {
        return root;
    }

    @Override
    public String title() {
        return "Пошук: " + query + "  [" + root + "]";
    }

    @Override
    public List<EntryInfo> entries() {
        return List.copyOf(results);
    }

    @Override
    public String workingDirectory() {
        return null;
    }

    /** Перехід до знайденого: для каталогу – у нього, для файлу – у його каталог. */
    @Override
    public void open(EntryInfo entry, PanelModel panel) {
        if (entry.directory()) {
            panel.navigate(entry.path());
        } else {
            Path parent = Path.of(entry.path()).getParent();
            panel.navigate(parent == null ? root : parent.toString());
        }
    }

    @Override
    public void goUp(PanelModel panel) {
        panel.navigate(root);
    }
}
