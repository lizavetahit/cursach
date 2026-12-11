package ua.kpi.shell.client.model;

import java.nio.file.Path;
import java.util.List;
import ua.kpi.shell.common.EntryInfo;

/** Панель показує вміст каталогу. */
public final class DirectoryState implements PanelState {
    private final String path;
    private final List<EntryInfo> entries;

    public DirectoryState(String path, List<EntryInfo> entries) {
        this.path = path;
        this.entries = List.copyOf(entries);
    }

    @Override
    public String title() {
        return path;
    }

    @Override
    public List<EntryInfo> entries() {
        return entries;
    }

    @Override
    public String workingDirectory() {
        return path;
    }

    @Override
    public void open(EntryInfo entry, PanelModel panel) {
        if (entry.directory()) {
            panel.navigate(entry.path());
        }
    }

    @Override
    public void goUp(PanelModel panel) {
        Path parent = Path.of(path).getParent();
        if (parent == null) {
            panel.showDrives();
        } else {
            panel.navigate(parent.toString());
        }
    }
}
