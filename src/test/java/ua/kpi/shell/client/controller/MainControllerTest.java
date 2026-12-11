package ua.kpi.shell.client.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.client.model.DirectoryState;
import ua.kpi.shell.client.model.PanelModel;
import ua.kpi.shell.client.model.PanelSettings;
import ua.kpi.shell.client.model.SearchResultsState;
import ua.kpi.shell.client.net.ProgressInfo;
import ua.kpi.shell.client.net.ShellClient;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/** Контролер з підміненим інтерфейсом користувача й справжнім сервером. */
public class MainControllerTest {

    /** Програмована заміна діалогів. */
    private static final class FakeUi implements UserInterface {
        final List<String> errors = new CopyOnWriteArrayList<>();
        final List<String> infos = new CopyOnWriteArrayList<>();
        volatile boolean confirmAnswer = true;
        volatile String promptAnswer;
        volatile String policy = "RENAME";
        volatile SearchRequest searchAnswer;
        volatile int confirms;
        volatile int progressOpened;
        volatile int progressClosed;

        public void error(String m) {
            errors.add(m);
        }

        public void info(String t, String m) {
            infos.add(m);
        }

        public boolean confirm(String t, String m) {
            confirms++;
            return confirmAnswer;
        }

        public String prompt(String t, String l, String i) {
            return promptAnswer;
        }

        public String chooseConflictPolicy(String m) {
            return policy;
        }

        public String chooseFromList(String t, List<String> items) {
            return items.isEmpty() ? null : items.get(0);
        }

        public SearchRequest askSearch(String r, List<String> h) {
            return searchAnswer;
        }

        public ProgressHandle openProgress(String t, Runnable onCancel) {
            progressOpened++;
            return new ProgressHandle() {
                public void update(ProgressInfo i) {
                }

                public void close() {
                    progressClosed++;
                }
            };
        }

        public void showText(String t, String s) {
            infos.add(s);
        }
    }

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private ShellServer server;
    private ShellClient client;
    private Path root;
    private Path left;
    private Path right;
    private FakeUi ui;
    private MainController c;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        left = Files.createDirectory(root.resolve("left"));
        right = Files.createDirectory(root.resolve("right"));
        Files.writeString(left.resolve("a.txt"), "aaa");
        Files.writeString(left.resolve("b.md"), "bbb");
        server = new ShellServer(new ServerConfig("127.0.0.1", 0, "t", List.of(root), tmp.newFolder("d").toPath(), null, null));
        client = ShellClient.connect("127.0.0.1", server.start(), "t", false, null, null);
        ui = new FakeUi();
        c = new MainController(client, Runnable::run, ui);
        c.panel(MainController.LEFT).navigate(left.toString()).get(10, TimeUnit.SECONDS);
        c.panel(MainController.RIGHT).navigate(right.toString()).get(10, TimeUnit.SECONDS);
    }

    @After
    public void tearDown() {
        client.close();
        server.stop();
    }

    private static void eventually(BooleanSupplier cond) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!cond.getAsBoolean()) {
            if (System.nanoTime() > end) {
                org.junit.Assert.fail("умова не виконалась за 10 с");
            }
            Thread.sleep(10);
        }
    }

    private EntryInfo entry(PanelModel p, String name) {
        return p.visibleEntries().stream().filter(e -> e.name().equals(name)).findFirst().orElseThrow();
    }

    private static void assertSame(Object a, Object b) {
        org.junit.Assert.assertSame(a, b);
    }

    @Test
    public void copyCursorElementToPassivePanel() throws Exception {
        c.copy(entry(c.active(), "a.txt"));
        eventually(() -> Files.exists(right.resolve("a.txt")));
        eventually(() -> ui.progressClosed == 1);
        assertTrue(Files.exists(left.resolve("a.txt")));
        assertEquals(1, ui.confirms);
        assertTrue(ui.errors.isEmpty());
        eventually(() -> c.passive().visibleEntries().stream().anyMatch(e -> e.name().equals("a.txt")));
    }

    @Test
    public void moveRemovesSource() throws Exception {
        c.move(entry(c.active(), "b.md"));
        eventually(() -> Files.exists(right.resolve("b.md")));
        eventually(() -> !Files.exists(left.resolve("b.md")));
    }

    @Test
    public void conflictPolicyRenameKeepsBoth() throws Exception {
        Files.writeString(right.resolve("a.txt"), "old");
        c.panel(MainController.RIGHT).navigate(right.toString()).get(10, TimeUnit.SECONDS);
        ui.policy = "RENAME";
        c.copy(entry(c.active(), "a.txt"));
        eventually(() -> {
            try (var s = Files.list(right)) {
                return s.count() == 2;
            } catch (Exception e) {
                return false;
            }
        });
        assertEquals("old", Files.readString(right.resolve("a.txt")));
    }

    @Test
    public void copyToSameDirectoryIsRejected() throws Exception {
        c.passive().navigate(left.toString()).get(10, TimeUnit.SECONDS);
        c.copy(entry(c.active(), "a.txt"));
        assertEquals(1, ui.errors.size());
        assertEquals(0, ui.confirms);
    }

    @Test
    public void renameUsesMoveWithNewName() throws Exception {
        ui.promptAnswer = "renamed.txt";
        c.rename(entry(c.active(), "a.txt"));
        eventually(() -> Files.exists(left.resolve("renamed.txt")));
        assertFalse(Files.exists(left.resolve("a.txt")));
    }

    @Test
    public void makeDirectoryCreatesAndRefreshes() throws Exception {
        ui.promptAnswer = "newdir";
        c.makeDirectory();
        eventually(() -> Files.isDirectory(left.resolve("newdir")));
        eventually(() -> c.active().visibleEntries().stream().anyMatch(e -> e.name().equals("newdir")));
    }

    @Test
    public void deleteAfterConfirmation() throws Exception {
        c.delete(entry(c.active(), "a.txt"));
        eventually(() -> !Files.exists(left.resolve("a.txt")));
        assertTrue(Files.exists(left.resolve("b.md")));
    }

    @Test
    public void searchSwitchesPanelToSearchResultsState() throws Exception {
        ui.searchAnswer = new UserInterface.SearchRequest(left.toString(), "ext = txt");
        c.search();
        eventually(() -> c.active().state() instanceof SearchResultsState s && s.entries().size() == 1);
        eventually(() -> ui.progressClosed == 1);
        assertEquals("a.txt", c.active().state().entries().get(0).name());
    }

    @Test
    public void mirrorPanelClonesSettingsAndPath() throws Exception {
        c.active().toggleHidden();
        c.mirrorPanel();
        assertTrue(c.passive().settings().showHidden());
        assertNotEquals(c.active().settings(), c.passive().settings());
        eventually(() -> left.toString().equals(c.passive().state().workingDirectory()));
    }

    @Test
    public void settingsPersistAcrossControllers() throws Exception {
        c.active().toggleHidden();
        c.saveSettings();
        MainController c2 = new MainController(client, Runnable::run, new FakeUi());
        c2.start();
        eventually(() -> c2.panel(MainController.LEFT).settings().showHidden());
        eventually(() -> left.toString().equals(c2.panel(MainController.LEFT).state().workingDirectory()));
    }

    @Test
    public void journalShowsOperations() throws Exception {
        c.delete(entry(c.active(), "a.txt"));
        eventually(() -> !Files.exists(left.resolve("a.txt")));
        c.journal();
        eventually(() -> !ui.infos.isEmpty());
        assertTrue(ui.infos.get(ui.infos.size() - 1).contains("a.txt"));
    }
}
