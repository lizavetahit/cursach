package ua.kpi.shell.client.model;

import java.util.List;
import ua.kpi.shell.common.DriveInfo;
import ua.kpi.shell.common.EntryInfo;

/** Панель показує список дисків. */
public final class DrivesState implements PanelState {
    private final List<DriveInfo> drives;
    private final List<EntryInfo> entries;

    public DrivesState(List<DriveInfo> drives) {
        this.drives = List.copyOf(drives);
        this.entries = drives.stream()
                .map(d -> new EntryInfo(d.label() == null || d.label().isBlank() ? d.path() : d.path() + "  " + d.label(),
                        d.path(), true, d.total() - d.free(), 0, false, false))
                .toList();
    }

    public List<DriveInfo> drives() {
        return drives;
    }

    @Override
    public String title() {
        return "Диски";
    }

    @Override
    public List<EntryInfo> entries() {
        return entries;
    }

    @Override
    public String workingDirectory() {
        return null;
    }

    @Override
    public void open(EntryInfo entry, PanelModel panel) {
        panel.navigate(entry.path());
    }

    @Override
    public void goUp(PanelModel panel) {
        // вище за список дисків підніматися нікуди
    }
}
