package ua.kpi.shell.client.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import ua.kpi.shell.client.net.ShellApi;
import ua.kpi.shell.common.EntryInfo;

/**
 * Модель однієї панелі: поточний стан, налаштування, виділення. Не залежить від Swing; результати
 * асинхронних запитів повертаються в потік інтерфейсу через виконавця {@code ui}.
 */
public final class PanelModel {

    /** Слухач змін моделі (представлення). */
    public interface Listener {
        void panelChanged(PanelModel model);
    }

    private final ShellApi api;
    private final Executor ui;
    private final Consumer<String> errors;
    private final List<Listener> listeners = new ArrayList<>();
    private final Set<String> marked = new LinkedHashSet<>();
    private PanelSettings settings;
    private PanelState state = new DirectoryState("", List.of());
    private long navigationSeq;
    private final java.util.ArrayDeque<String> back = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<String> forward = new java.util.ArrayDeque<>();

    public PanelModel(ShellApi api, Executor ui, PanelSettings settings, Consumer<String> errors) {
        this.api = api;
        this.ui = ui;
        this.settings = settings;
        this.errors = errors;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public PanelState state() {
        return state;
    }

    public PanelSettings settings() {
        return settings;
    }

    public void settings(PanelSettings s) {
        settings = s;
        fire();
    }

    /** Елементи для показу: відфільтровані за прихованістю та відсортовані (каталоги першими). */
    public List<EntryInfo> visibleEntries() {
        List<EntryInfo> list = new ArrayList<>();
        for (EntryInfo e : state.entries()) {
            if (settings.showHidden() || !e.hidden()) {
                list.add(e);
            }
        }
        if (!(state instanceof DrivesState)) {
            list.sort(comparator());
        }
        return list;
    }

    private Comparator<EntryInfo> comparator() {
        Comparator<EntryInfo> c = switch (settings.sortColumn()) {
            case NAME -> Comparator.comparing((EntryInfo e) -> e.name().toLowerCase(Locale.ROOT));
            case EXT -> Comparator.comparing((EntryInfo e) -> e.extension().toLowerCase(Locale.ROOT))
                    .thenComparing(e -> e.name().toLowerCase(Locale.ROOT));
            case SIZE -> Comparator.comparingLong(EntryInfo::size)
                    .thenComparing(e -> e.name().toLowerCase(Locale.ROOT));
            case DATE -> Comparator.comparingLong(EntryInfo::modified)
                    .thenComparing(e -> e.name().toLowerCase(Locale.ROOT));
        };
        if (!settings.ascending()) {
            c = c.reversed();
        }
        return Comparator.comparing((EntryInfo e) -> !e.directory()).thenComparing(c);
    }

    // ---- виділення (Insert / Space) ----

    public Set<String> marked() {
        return Set.copyOf(marked);
    }

    public void toggleMark(String path) {
        if (!marked.remove(path)) {
            marked.add(path);
        }
        fire();
    }

    /** Синхронізує виділення з вибором користувача в таблиці (без повторного малювання). */
    public void setMarked(java.util.Collection<String> paths) {
        marked.clear();
        marked.addAll(paths);
    }

    public void markAll(boolean on) {
        marked.clear();
        if (on) {
            for (EntryInfo e : visibleEntries()) {
                marked.add(e.path());
            }
        }
        fire();
    }

    public void sortBy(PanelSettings.SortColumn c) {
        settings.sortBy(c);
        fire();
    }

    public void toggleHidden() {
        settings.showHidden(!settings.showHidden());
        fire();
    }

    // ---- навігація (виконується через поточний стан) ----

    public void open(EntryInfo e) {
        state.open(e, this);
    }

    public void goUp() {
        state.goUp(this);
    }

    /** Чи є куди повертатися (історія переходів між каталогами). */
    public boolean canGoBack() {
        return !back.isEmpty();
    }

    public boolean canGoForward() {
        return !forward.isEmpty();
    }

    /** Повернутися до попереднього каталогу з історії. */
    public void goBack() {
        if (back.isEmpty()) {
            return;
        }
        String target = back.pop();
        String cur = currentDirectory();
        navigate(target, false).thenAccept(ok -> {
            if (ok && !cur.isEmpty()) {
                forward.push(cur);
            } else if (!ok) {
                back.push(target);
            }
        });
    }

    /** Перейти вперед після повернення назад. */
    public void goForward() {
        if (forward.isEmpty()) {
            return;
        }
        String target = forward.pop();
        String cur = currentDirectory();
        navigate(target, false).thenAccept(ok -> {
            if (ok && !cur.isEmpty()) {
                back.push(cur);
            } else if (!ok) {
                forward.push(target);
            }
        });
    }

    private String currentDirectory() {
        return state instanceof DirectoryState d ? d.workingDirectory() : "";
    }

    public CompletableFuture<Boolean> navigate(String path) {
        return navigate(path, true);
    }

    private CompletableFuture<Boolean> navigate(String path, boolean record) {
        long seq = ++navigationSeq;
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        api.listDirectory(path).whenComplete((listing, err) -> ui.execute(() -> {
            if (seq != navigationSeq) {
                result.complete(false);
                return;
            }
            if (err != null) {
                errors.accept(messageOf(err));
                result.complete(false);
                return;
            }
            marked.clear();
            String before = currentDirectory();
            if (record && !before.isEmpty() && !before.equals(listing.path())) {
                back.push(before);
                forward.clear();
            }
            settings.lastPath(listing.path());
            setState(new DirectoryState(listing.path(), listing.entries()));
            result.complete(true);
        }));
        return result;
    }

    public void refresh() {
        if (state instanceof DirectoryState d) {
            navigate(d.workingDirectory());
        } else if (state instanceof DrivesState) {
            showDrives();
        }
    }

    public void showDrives() {
        long seq = ++navigationSeq;
        api.listDrives().whenComplete((drives, err) -> ui.execute(() -> {
            if (seq != navigationSeq) {
                return;
            }
            if (err != null) {
                errors.accept(messageOf(err));
                return;
            }
            marked.clear();
            setState(new DrivesState(drives));
        }));
    }

    /** Перехід у режим результатів пошуку; повертає стан, до якого додаються знайдені елементи. */
    public SearchResultsState beginSearch(String root, String query) {
        navigationSeq++;
        marked.clear();
        SearchResultsState s = new SearchResultsState(root, query);
        setState(s);
        return s;
    }

    public void searchProgress() {
        fire();
    }

    private void setState(PanelState s) {
        state = s;
        fire();
    }

    private void fire() {
        for (Listener l : List.copyOf(listeners)) {
            l.panelChanged(this);
        }
    }

    public static String messageOf(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && (c instanceof java.util.concurrent.CompletionException
                || c instanceof java.util.concurrent.ExecutionException)) {
            c = c.getCause();
        }
        return c.getMessage() == null ? c.toString() : c.getMessage();
    }
}
