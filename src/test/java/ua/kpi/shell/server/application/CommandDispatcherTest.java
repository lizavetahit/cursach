package ua.kpi.shell.server.application;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.infrastructure.FileShellRepository;
import ua.kpi.shell.server.infrastructure.FileSystemService;
import ua.kpi.shell.server.infrastructure.PathGuard;

public class CommandDispatcherTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private Path root;
    private CommandDispatcher d;
    private OperationContext ctx;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        PathGuard guard = new PathGuard(List.of(root));
        FileShellRepository repo = new FileShellRepository(tmp.newFolder("data").toPath());
        d = new CommandDispatcher(new FileSystemService(guard), repo, guard, OperationCreatorRegistry.standard());
        ctx = new OperationContext(guard, repo, new TestSupport.Events());
    }

    private String code(String command, Map<String, Object> payload) {
        try {
            d.dispatch(command, payload, ctx);
            return "none";
        } catch (ShellException e) {
            return e.code();
        }
    }

    @Test
    public void listDirectoryReturnsPathAndEntries() throws Exception {
        TestSupport.write(root.resolve("a.txt"), "x");
        Map<String, Object> r = d.dispatch(Commands.LIST_DIRECTORY, Map.of("path", root.toString()), ctx);
        assertEquals(root.toString(), r.get("path"));
        assertEquals(1, ((List<?>) r.get("entries")).size());
    }

    @Test
    public void missingPathParameterIsInvalid() {
        assertEquals(Commands.ERR_INVALID, code(Commands.LIST_DIRECTORY, Map.of()));
        assertEquals(Commands.ERR_INVALID, code(Commands.MAKE_DIRECTORY, Map.of("path", " ")));
    }

    @Test
    public void unknownCommandIsReported() {
        assertEquals(Commands.ERR_UNKNOWN_COMMAND, code("Format", Map.of()));
    }

    @Test
    public void favoritesLifecycle() throws Exception {
        d.dispatch(Commands.ADD_FAVORITE, Map.of("path", root.toString()), ctx);
        assertEquals(List.of(root.toString()), d.dispatch(Commands.GET_FAVORITES, Map.of(), ctx).get("favorites"));
        d.dispatch(Commands.REMOVE_FAVORITE, Map.of("path", root.toString()), ctx);
        assertTrue(((List<?>) d.dispatch(Commands.GET_FAVORITES, Map.of(), ctx).get("favorites")).isEmpty());
    }

    @Test
    public void favoriteOutsideAllowedRootIsForbidden() throws Exception {
        Path other = tmp.newFolder("other").toPath();
        assertEquals(Commands.ERR_FORBIDDEN, code(Commands.ADD_FAVORITE, Map.of("path", other.toString())));
    }

    @Test
    public void settingsAreSavedAndReturned() throws Exception {
        d.dispatch(Commands.SAVE_SETTINGS, Map.of("settings", Map.of("showHidden", true)), ctx);
        Map<?, ?> s = (Map<?, ?>) d.dispatch(Commands.GET_SETTINGS, Map.of(), ctx).get("settings");
        assertEquals(Boolean.TRUE, s.get("showHidden"));
    }

    @Test
    public void operationsAreDispatchedThroughRegistry() throws Exception {
        Path src = TestSupport.write(root.resolve("a.txt"), "x");
        Path dst = Files.createDirectory(root.resolve("dst"));
        assertTrue(d.isOperation(Commands.COPY));
        assertTrue(!d.isOperation(Commands.LIST_DIRECTORY));
        Map<String, Object> r = d.dispatch(Commands.COPY,
                Map.of("sources", List.of(src.toString()), "target", dst.toString(), "policy", "rename"), ctx);
        assertEquals(1, r.get("processed"));
        assertTrue(Files.exists(dst.resolve("a.txt")));
    }
}
