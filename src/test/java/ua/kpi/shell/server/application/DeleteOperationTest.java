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
import ua.kpi.shell.common.ShellException;

public class DeleteOperationTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private TestSupport env;
    private Path root;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        env = new TestSupport(root, tmp.newFolder("data").toPath());
    }

    private OperationResult delete(Path... paths) throws ShellException {
        return new DeleteOperationCreator().run(TestSupport.request("Delete", List.of(paths), null,
                ConflictPolicy.RENAME, null), env.context);
    }

    @Test
    public void deletesSingleFile() throws Exception {
        Path f = TestSupport.write(root.resolve("a.txt"), "x");
        OperationResult r = delete(f);
        assertEquals(1, r.processedCount());
        assertFalse(Files.exists(f));
    }

    @Test
    public void deletesDirectoryTreeContentBeforeDirectory() throws Exception {
        TestSupport.write(root.resolve("t/a.txt"), "1");
        TestSupport.write(root.resolve("t/s/b.txt"), "2");
        Files.createDirectories(root.resolve("t/empty"));
        OperationResult r = delete(root.resolve("t"));
        assertEquals(5, r.processedCount());
        assertTrue(r.failures().isEmpty());
        assertFalse(Files.exists(root.resolve("t")));
    }

    @Test
    public void deletesSeveralObjectsAtOnce() throws Exception {
        Path a = TestSupport.write(root.resolve("a"), "1");
        Path b = TestSupport.write(root.resolve("d/b"), "2");
        delete(a, root.resolve("d"));
        assertFalse(Files.exists(a));
        assertFalse(Files.exists(b));
    }

    @Test
    public void readOnlyFileIsDeletedToo() throws Exception {
        Path f = TestSupport.write(root.resolve("ro.txt"), "x");
        f.toFile().setReadOnly();
        delete(f);
        assertFalse(Files.exists(f));
    }

    @Test
    public void rootCannotBeDeleted() throws Exception {
        TestSupport.write(root.resolve("keep.txt"), "x");
        try {
            delete(root);
            throw new AssertionError("Очікувалася помилка");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_FORBIDDEN, e.code());
        }
        assertTrue(Files.exists(root.resolve("keep.txt")));
    }

    @Test
    public void missingObjectIsReported() {
        try {
            delete(root.resolve("nothing"));
            throw new AssertionError("Очікувалася помилка");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_NOT_FOUND, e.code());
        }
    }

    @Test
    public void emptySelectionIsInvalid() {
        try {
            delete();
            throw new AssertionError("Очікувалася помилка");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_INVALID, e.code());
        }
    }

    @Test
    public void pathOutsideAllowedRootIsForbidden() throws Exception {
        Path other = TestSupport.write(tmp.newFolder("other").toPath().resolve("x.txt"), "x");
        try {
            delete(other);
            throw new AssertionError("Очікувалася помилка");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_FORBIDDEN, e.code());
        }
        assertTrue(Files.exists(other));
    }

    @Test
    public void deleteIsWrittenToJournal() throws Exception {
        delete(TestSupport.write(root.resolve("j.txt"), "x"));
        assertEquals("Delete", env.repo.getJournal(5).get(0).get("command"));
    }
}
