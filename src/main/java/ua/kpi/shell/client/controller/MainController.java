package ua.kpi.shell.client.controller;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import ua.kpi.shell.client.model.DirectoryState;
import ua.kpi.shell.client.model.PanelModel;
import ua.kpi.shell.client.model.PanelSettings;
import ua.kpi.shell.client.model.SearchResultsState;
import ua.kpi.shell.client.net.OperationListener;
import ua.kpi.shell.client.net.OperationOutcome;
import ua.kpi.shell.client.net.ProgressInfo;
import ua.kpi.shell.client.net.RunningOperation;
import ua.kpi.shell.client.net.ShellApi;
import ua.kpi.shell.common.EntryInfo;

/**
 * Контролер клієнта (MVC): перетворює дії користувача на запити до сервера й оновлює моделі панелей.
 * Усі публічні методи викликаються з потоку інтерфейсу.
 */
public final class MainController {
    public static final int LEFT = 0;
    public static final int RIGHT = 1;

    private final ShellApi api;
    private final Executor ui;
    private final UserInterface view;
    private final PanelModel[] panels = new PanelModel[2];
    private int active = LEFT;

    public MainController(ShellApi api, Executor ui, UserInterface view) {
        this.api = api;
        this.ui = ui;
        this.view = view;
        panels[LEFT] = new PanelModel(api, ui, new PanelSettings(), view::error);
        panels[RIGHT] = new PanelModel(api, ui, new PanelSettings(), view::error);
    }

    public PanelModel panel(int index) {
        return panels[index];
    }

    public int activeIndex() {
        return active;
    }

    public void setActive(int index) {
        active = index;
    }

    public PanelModel active() {
        return panels[active];
    }

    public PanelModel passive() {
        return panels[1 - active];
    }

    /** Завантажує збережені налаштування та відкриває початкові каталоги панелей. */
    @SuppressWarnings("unchecked")
    public void start() {
        api.settings().whenComplete((m, err) -> ui.execute(() -> {
            for (int i = 0; i < 2; i++) {
                String key = i == LEFT ? "left" : "right";
                if (err == null && m != null && m.get(key) instanceof Map<?, ?> pm) {
                    panels[i].settings(PanelSettings.fromMap((Map<String, Object>) pm));
                }
                String last = panels[i].settings().lastPath();
                if (last.isEmpty()) {
                    panels[i].showDrives();
                } else {
                    int idx = i;
                    panels[i].navigate(last).thenAccept(ok -> {
                        if (!ok) {
                            ui.execute(panels[idx]::showDrives);
                        }
                    });
                }
            }
        }));
    }

    /** Зберігає налаштування панелей на сервері (при закритті програми). */
    public void saveSettings() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("left", panels[LEFT].settings().toMap());
        m.put("right", panels[RIGHT].settings().toMap());
        try {
            api.saveSettings(m).get(3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // закриття програми не блокуємо через помилку збереження
        }
    }

    // ---- допоміжне ----

    /** Цілі операції: позначені елементи, а якщо їх немає – елемент під курсором. */
    private List<EntryInfo> targets(PanelModel p, EntryInfo cursor) {
        Set<String> marked = p.marked();
        List<EntryInfo> list = new ArrayList<>();
        if (!marked.isEmpty()) {
            for (EntryInfo e : p.visibleEntries()) {
                if (marked.contains(e.path())) {
                    list.add(e);
                }
            }
        } else if (cursor != null) {
            list.add(cursor);
        }
        return list;
    }

    private static String describe(List<EntryInfo> t) {
        return t.size() == 1 ? "«" + t.get(0).name() + "»" : t.size() + " елементів";
    }

    // ---- мережа дисків і навігація ----

    public void switchDrive(int panelIndex) {
        api.listDrives().whenComplete((drives, err) -> ui.execute(() -> {
            if (err != null) {
                view.error(PanelModel.messageOf(err));
                return;
            }
            List<String> items = drives.stream().map(d -> d.path()
                    + (d.label() == null || d.label().isBlank() ? "" : "  " + d.label())
                    + (d.ready() ? "  (вільно " + SizeFormat.bytes(d.free()) + " з " + SizeFormat.bytes(d.total()) + ")"
                    : "  (не готовий)")).toList();
            String chosen = view.chooseFromList("Змінити диск", items);
            if (chosen != null) {
                int i = items.indexOf(chosen);
                panels[panelIndex].navigate(drives.get(i).path());
            }
        }));
    }

    public void mirrorPanel() {
        // Прототип: налаштування активної панелі клонуються для пасивної
        passive().settings(active().settings().clone());
        PanelModel a = active();
        if (a.state() instanceof DirectoryState d) {
            passive().navigate(d.workingDirectory());
        }
    }

    // ---- операції з файлами ----

    public void copy(EntryInfo cursor) {
        transfer(cursor, false);
    }

    public void move(EntryInfo cursor) {
        transfer(cursor, true);
    }

    private void transfer(EntryInfo cursor, boolean move) {
        PanelModel from = active();
        PanelModel to = passive();
        List<EntryInfo> t = targets(from, cursor);
        String verb = move ? "Перемістити" : "Копіювати";
        if (t.isEmpty()) {
            view.info(verb, "Немає виділених елементів.");
            return;
        }
        String targetDir = to.state().workingDirectory();
        if (targetDir == null) {
            view.error("Відкрийте в протилежній панелі каталог, куди потрібно " + (move ? "перемістити" : "копіювати") + ".");
            return;
        }
        if (from.state().workingDirectory() != null && from.state().workingDirectory().equals(targetDir)) {
            view.error("Початковий і цільовий каталоги збігаються.");
            return;
        }
        if (!view.confirm(verb, verb + " " + describe(t) + "\nу " + targetDir + " ?")) {
            return;
        }
        Set<String> existing = new HashSet<>();
        for (EntryInfo e : to.state().entries()) {
            existing.add(e.name().toLowerCase());
        }
        boolean conflict = t.stream().anyMatch(e -> existing.contains(e.name().toLowerCase()));
        String policy = "SKIP";
        if (conflict) {
            policy = view.chooseConflictPolicy("У цільовому каталозі вже є елементи з такими самими іменами.");
            if (policy == null) {
                return;
            }
        }
        List<String> sources = t.stream().map(EntryInfo::path).toList();
        String title = verb + "…";
        Holder h = new Holder();
        UserInterface.ProgressHandle ph = view.openProgress(title, () -> h.cancel());
        OperationListener l = progressListener(ph);
        RunningOperation op = move ? api.move(sources, targetDir, policy, null, l) : api.copy(sources, targetDir, policy, l);
        h.op = op;
        finishOperation(op, ph, title, () -> {
            from.refresh();
            to.refresh();
        });
    }

    /** Перейменування одного об'єкта: переміщення в той самий каталог із новим іменем. */
    public void rename(EntryInfo cursor) {
        PanelModel from = active();
        List<EntryInfo> t = targets(from, cursor);
        String dir = from.state().workingDirectory();
        if (t.size() != 1 || dir == null) {
            view.error("Для перейменування виберіть один об'єкт у вікні з вмістом каталогу.");
            return;
        }
        String name = view.prompt("Перейменувати", "Нове ім'я:", t.get(0).name());
        if (name == null || name.isBlank() || name.equals(t.get(0).name())) {
            return;
        }
        Holder h = new Holder();
        UserInterface.ProgressHandle ph = view.openProgress("Перейменування…", () -> h.cancel());
        RunningOperation op = api.move(List.of(t.get(0).path()), dir, "SKIP", name.trim(), progressListener(ph));
        h.op = op;
        finishOperation(op, ph, "Перейменування", from::refresh);
    }

    /** Перехід до каталогу, шлях якого введено вручну. */
    public void goToPath() {
        String initial = active().state().workingDirectory();
        String p = view.prompt("Перейти до каталогу", "Шлях:", initial == null ? "" : initial);
        if (p != null && !p.isBlank()) {
            active().navigate(p.trim());
        }
    }

    public void makeDirectory() {
        String dir = active().state().workingDirectory();
        if (dir == null) {
            view.error("Створити каталог можна лише у вікні з вмістом каталогу.");
            return;
        }
        String name = view.prompt("Новий каталог", "Ім'я каталогу:", "");
        if (name == null || name.isBlank()) {
            return;
        }
        String path = Path.of(dir).resolve(name.trim()).toString();
        api.makeDirectory(path).whenComplete((v, err) -> ui.execute(() -> {
            if (err != null) {
                view.error(PanelModel.messageOf(err));
            }
            active().refresh();
        }));
    }

    public void delete(EntryInfo cursor) {
        PanelModel from = active();
        List<EntryInfo> t = targets(from, cursor);
        if (t.isEmpty()) {
            view.info("Видалення", "Немає виділених елементів.");
            return;
        }
        if (!view.confirm("Видалити", "Видалити " + describe(t) + "?\nДію не можна скасувати.")) {
            return;
        }
        Holder h = new Holder();
        UserInterface.ProgressHandle ph = view.openProgress("Видалення…", () -> h.cancel());
        RunningOperation op = api.delete(t.stream().map(EntryInfo::path).toList(), progressListener(ph));
        h.op = op;
        finishOperation(op, ph, "Видалення", from::refresh);
    }

    public void search() {
        PanelModel p = active();
        String root = p.state().workingDirectory();
        if (root == null && p.state() instanceof SearchResultsState s) {
            root = s.root();
        }
        if (root == null) {
            view.error("Відкрийте каталог, у якому потрібно шукати.");
            return;
        }
        String finalRoot = root;
        api.searchHistory().whenComplete((hist, err) -> ui.execute(() -> {
            UserInterface.SearchRequest req = view.askSearch(finalRoot, err != null ? List.of() : hist);
            if (req == null || req.query().isBlank()) {
                return;
            }
            runSearch(p, req);
        }));
    }

    private void runSearch(PanelModel p, UserInterface.SearchRequest req) {
        SearchResultsState state = p.beginSearch(req.root(), req.query());
        Holder h = new Holder();
        UserInterface.ProgressHandle ph = view.openProgress("Пошук…", () -> h.cancel());
        OperationListener l = new OperationListener() {
            @Override
            public void onProgress(ProgressInfo info) {
                ui.execute(() -> ph.update(info));
            }

            @Override
            public void onFound(List<EntryInfo> entries) {
                ui.execute(() -> {
                    state.add(entries);
                    p.searchProgress();
                });
            }
        };
        RunningOperation op = api.search(req.root(), req.query(), l);
        h.op = op;
        finishOperation(op, ph, "Пошук", null);
    }

    private OperationListener progressListener(UserInterface.ProgressHandle ph) {
        return new OperationListener() {
            @Override
            public void onProgress(ProgressInfo info) {
                ui.execute(() -> ph.update(info));
            }
        };
    }

    private void finishOperation(RunningOperation op, UserInterface.ProgressHandle ph, String title, Runnable after) {
        op.outcome().whenComplete((r, err) -> ui.execute(() -> {
            ph.close();
            if (after != null) {
                after.run();
            }
            if (err != null) {
                view.error(PanelModel.messageOf(err));
                return;
            }
            report(title, r);
        }));
    }

    private void report(String title, OperationOutcome r) {
        boolean search = title.startsWith("Пошук");
        StringBuilder sb = new StringBuilder();
        if (search) {
            sb.append("Знайдено елементів: ").append(r.found());
        } else {
            sb.append("Оброблено елементів: ").append(r.processed());
            if (r.skipped() > 0) {
                sb.append("\nПропущено: ").append(r.skipped());
            }
        }
        if (r.cancelled()) {
            sb.append("\nОперацію скасовано користувачем.");
        }
        if (!r.failures().isEmpty()) {
            sb.append("\n\nПомилки (").append(r.failures().size()).append("):");
            int n = 0;
            for (OperationOutcome.Failure f : r.failures()) {
                if (++n > 8) {
                    sb.append("\n…");
                    break;
                }
                sb.append("\n• ").append(f.path()).append(" — ").append(f.message());
            }
            view.error(sb.toString());
        } else if (r.cancelled() || (!search && r.skipped() > 0)) {
            view.info(title, sb.toString());
        }
    }

    /** Зв'язує кнопку «Скасувати» з операцією, яка запускається пізніше за вікно прогресу. */
    private final class Holder {
        volatile RunningOperation op;

        void cancel() {
            RunningOperation o = op;
            if (o != null) {
                api.cancel(o.id());
            }
        }
    }

    // ---- обране, журнал ----

    public void favorites() {
        api.favorites().whenComplete((list, err) -> ui.execute(() -> {
            if (err != null) {
                view.error(PanelModel.messageOf(err));
                return;
            }
            if (list.isEmpty()) {
                view.info("Обране", "Список порожній. Додайте поточний каталог через меню «Обране» або контекстне меню.");
                return;
            }
            String chosen = view.chooseFromList("Обрані каталоги", list);
            if (chosen != null) {
                active().navigate(chosen);
            }
        }));
    }

    public void addFavorite() {
        String dir = active().state().workingDirectory();
        if (dir == null) {
            return;
        }
        api.addFavorite(dir).whenComplete((v, err) -> ui.execute(() -> {
            if (err != null) {
                view.error(PanelModel.messageOf(err));
            } else {
                view.info("Обране", "Каталог додано до обраного:\n" + dir);
            }
        }));
    }

    public void removeFavorite() {
        api.favorites().whenComplete((list, err) -> ui.execute(() -> {
            if (err != null || list.isEmpty()) {
                return;
            }
            String chosen = view.chooseFromList("Видалити з обраного", list);
            if (chosen != null) {
                api.removeFavorite(chosen);
            }
        }));
    }

    public void journal() {
        api.journal(100).whenComplete((records, err) -> ui.execute(() -> {
            if (err != null) {
                view.error(PanelModel.messageOf(err));
                return;
            }
            DateTimeFormatter f = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.systemDefault());
            StringBuilder sb = new StringBuilder();
            for (Map<String, Object> r : records) {
                long t = r.get("time") instanceof Number n ? n.longValue() : 0;
                String cmd = String.valueOf(r.get("command"));
                String name = switch (cmd) {
                    case "Copy" -> "Копіювання";
                    case "Move" -> "Переміщення";
                    case "Delete" -> "Видалення";
                    case "Search" -> "Пошук";
                    default -> cmd;
                };
                sb.append(f.format(Instant.ofEpochMilli(t))).append("  ").append(name).append(": ");
                if ("Search".equals(cmd)) {
                    sb.append("знайдено ").append(r.get("found"));
                } else {
                    sb.append("оброблено ").append(r.get("processed")).append(", пропущено ").append(r.get("skipped"))
                            .append(", помилок ").append(r.get("failed"));
                }
                if (Boolean.TRUE.equals(r.get("cancelled"))) {
                    sb.append(", скасовано");
                }
                for (String k : new String[]{"root", "target", "query", "sources"}) {
                    if (r.get(k) != null) {
                        String v = String.valueOf(r.get(k));
                        sb.append("\n      ").append(k).append(": ").append(v.length() > 90 ? v.substring(0, 89) + "…" : v);
                    }
                }
                sb.append('\n');
            }
            view.showText("Журнал операцій", sb.length() == 0 ? "Журнал порожній." : sb.toString());
        }));
    }
}
