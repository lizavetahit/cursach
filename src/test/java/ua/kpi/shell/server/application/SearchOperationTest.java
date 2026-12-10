package ua.kpi.shell.server.application;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.ShellException;

public class SearchOperationTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private TestSupport env;
    private Path root;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        env = new TestSupport(root, tmp.newFolder("data").toPath());
        TestSupport.write(root.resolve("a/one.txt"), "hello");
        TestSupport.write(root.resolve("a/sub/two.log"), "world world");
        TestSupport.write(root.resolve("a/sub/big.txt"), "x".repeat(5000));
        TestSupport.write(root.resolve("b/Readme.md"), "doc");
        TestSupport.write(root.resolve("b/звіт.txt"), "ua");
        Files.createDirectories(root.resolve("b/photos"));
    }

    private OperationResult search(Path from, String query) throws ShellException {
        OperationRequest r = new OperationRequest("Search", List.of(), null, ConflictPolicy.RENAME, null,
                from.toString(), query);
        return new SearchOperationCreator().run(r, env.context);
    }

    private List<String> names() {
        return env.events.found.stream().map(EntryInfo::name).sorted().toList();
    }

    @Test
    public void findsByExtensionRecursively() throws Exception {
        OperationResult r = search(root, "ext = txt");
        assertEquals(3, r.foundCount());
        assertEquals(List.of("big.txt", "one.txt", "звіт.txt"), names());
    }

    @Test
    public void combinesConditionsWithAndOrNot() throws Exception {
        search(root, "ext = txt and size > 1KB");
        assertEquals(List.of("big.txt"), names());
        env.events.found.clear();
        search(root, "ext = md or ext = log");
        assertEquals(List.of("Readme.md", "two.log"), names());
        env.events.found.clear();
        search(root, "type = file and not ext = txt");
        assertEquals(List.of("Readme.md", "two.log"), names());
    }

    @Test
    public void findsDirectoriesByType() throws Exception {
        search(root, "type = dir");
        assertEquals(List.of("a", "b", "photos", "sub"), names());
    }

    @Test
    public void cyrillicMaskIsFound() throws Exception {
        search(root, "звіт*");
        assertEquals(List.of("звіт.txt"), names());
    }

    @Test
    public void successfulSearchIsAddedToHistory() throws Exception {
        search(root, "ext = md");
        assertEquals(List.of("ext = md"), env.repo.getSearchHistory());
        assertEquals("Search", env.repo.getJournal(5).get(0).get("command"));
    }

    @Test
    public void syntaxErrorDoesNotStartSearchOrChangeHistory() {
        try {
            search(root, "size >");
            throw new AssertionError("Очікувалася помилка");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_SYNTAX, e.code());
            assertTrue(e.position() >= 0);
        }
        assertTrue(env.events.found.isEmpty());
        assertTrue(env.repo.getSearchHistory().isEmpty());
    }

    @Test
    public void cancelledSearchReportsCancellation() throws Exception {
        env.context.cancel();
        OperationResult r = search(root, "*");
        assertTrue(r.isCancelled());
        assertFalse(r.foundCount() > 6);
    }
}
