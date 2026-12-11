package ua.kpi.shell.client.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.client.net.ShellClient;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/** Модель панелі + стани (State) проти справжнього сервера; «UI-потік» — той самий потік (Runnable::run). */
public class PanelModelTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private ShellServer server;
    private ShellClient client;
    private Path root;
    private PanelModel model;
    private final List<String> errors = new ArrayList<>();
    private int notifications;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        Files.createDirectory(root.resolve("zdir"));
        Files.createDirectory(root.resolve("adir"));
        Files.write(root.resolve("big.txt"), new byte[1000]);
        Files.write(root.resolve("small.md"), new byte[10]);
        Path hiddenFile = root.resolve(".hidden");
        Files.writeString(hiddenFile, "h");
        try {
            // у Windows «прихований» – це атрибут файлу, а не крапка в імені
            Files.setAttribute(hiddenFile, "dos:hidden", true);
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            // Linux/macOS: прихований файл визначається крапкою в імені
        }
        server = new ShellServer(new ServerConfig("127.0.0.1", 0, "t", List.of(root), tmp.newFolder("d").toPath(), null, null));
        client = ShellClient.connect("127.0.0.1", server.start(), "t", false, null, null);
        model = new PanelModel(client, Runnable::run, new PanelSettings(), errors::add);
        model.addListener(m -> notifications++);
    }

    @After
    public void tearDown() {
        client.close();
        server.stop();
    }

    private boolean nav(Path p) throws Exception {
        return model.navigate(p.toString()).get(10, TimeUnit.SECONDS);
    }

    private List<String> names() {
        return model.visibleEntries().stream().map(EntryInfo::name).toList();
    }

    @Test
    public void navigateSwitchesToDirectoryStateAndNotifies() throws Exception {
        assertTrue(nav(root));
        assertEquals(root.toString(), model.state().workingDirectory());
        assertEquals(root.toString(), model.settings().lastPath());
        assertTrue(notifications > 0);
    }

    @Test
    public void directoriesFirstThenByNameAndHiddenFiltered() throws Exception {
        nav(root);
        assertEquals(List.of("adir", "zdir", "big.txt", "small.md"), names());
        model.toggleHidden();
        assertTrue(names().contains(".hidden"));
    }

    @Test
    public void navigationToMissingPathReportsErrorAndKeepsState() throws Exception {
        nav(root);
        assertFalse(nav(root.resolve("nope")));
        assertEquals(1, errors.size());
        assertEquals(root.toString(), model.state().workingDirectory());
    }

    @Test
    public void openOnDirectoryEntersIt() throws Exception {
        nav(root);
        EntryInfo adir = model.visibleEntries().get(0);
        model.open(adir);
        awaitDir(root.resolve("adir"));
    }

    @Test
    public void historyBackAndForward() throws Exception {
        nav(root);
        nav(root.resolve("adir"));
        nav(root.resolve("zdir"));
        assertTrue(model.canGoBack());
        assertFalse(model.canGoForward());
        model.goBack();
        awaitDir(root.resolve("adir"));
        model.goBack();
        awaitDir(root);
        assertFalse(model.canGoBack());
        assertTrue(model.canGoForward());
        model.goForward();
        awaitDir(root.resolve("adir"));
    }

    @Test
    public void goUpFromSubdirectory() throws Exception {
        nav(root.resolve("adir"));
        model.goUp();
        awaitDir(root);
    }

    @Test
    public void drivesState() throws Exception {
        nav(root);
        model.showDrives();
        eventually(() -> model.state() instanceof DrivesState);
        assertNull(model.state().workingDirectory());
        assertFalse(model.state().writable());
        assertEquals("Диски", model.state().title());
        model.goUp(); // нікуди підніматися
        Thread.sleep(100);
        assertTrue(model.state() instanceof DrivesState);
    }

    @Test
    public void searchStateCollectsResultsAndOpenNavigatesToParent() throws Exception {
        nav(root);
        SearchResultsState s = model.beginSearch(root.toString(), "ext = txt");
        assertSame(s, model.state());
        assertFalse(s.writable());
        EntryInfo e = new EntryInfo("big.txt", root.resolve("big.txt").toString(), false, 1000, 0, false, false);
        s.add(List.of(e));
        assertEquals(1, model.visibleEntries().size());
        assertTrue(s.title().contains("ext = txt"));
        model.open(e);
        awaitDir(root);
    }

    @Test
    public void marksToggleSetAndClearedOnNavigation() throws Exception {
        nav(root);
        String p = root.resolve("big.txt").toString();
        model.toggleMark(p);
        assertEquals(java.util.Set.of(p), model.marked());
        model.toggleMark(p);
        assertTrue(model.marked().isEmpty());
        model.markAll(true);
        assertEquals(4, model.marked().size());
        model.setMarked(List.of(p));
        assertEquals(java.util.Set.of(p), model.marked());
        nav(root.resolve("adir"));
        assertTrue(model.marked().isEmpty());
    }

    /** Асинхронні переходи (open/goUp/goBack/refresh) завершуються у потоці читання клієнта: чекаємо умову. */
    private static void eventually(java.util.function.BooleanSupplier c) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!c.getAsBoolean()) {
            if (System.nanoTime() > end) {
                org.junit.Assert.fail("умова не виконалась за 10 с");
            }
            Thread.sleep(10);
        }
    }

    private void awaitDir(Path p) throws Exception {
        eventually(() -> p.toString().equals(model.state().workingDirectory()));
    }

    private static void assertSame(Object a, Object b) {
        org.junit.Assert.assertSame(a, b);
    }
}
