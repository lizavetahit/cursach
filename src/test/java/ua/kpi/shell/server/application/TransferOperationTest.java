package ua.kpi.shell.server.application;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;

/** Копіювання та переміщення над справжніми файлами у тимчасовому каталозі. */
public class TransferOperationTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private TestSupport env;
    private Path root;
    private Path src;
    private Path dst;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        env = new TestSupport(root, tmp.newFolder("data").toPath());
        src = Files.createDirectories(root.resolve("src"));
        dst = Files.createDirectories(root.resolve("dst"));
    }

    private OperationResult copy(List<Path> sources, ConflictPolicy policy, String newName) throws ShellException {
        return new CopyOperationCreator().run(TestSupport.request("Copy", sources, dst, policy, newName), env.context);
    }

    private OperationResult move(List<Path> sources, ConflictPolicy policy, String newName) throws ShellException {
        return new MoveOperationCreator().run(TestSupport.request("Move", sources, dst, policy, newName), env.context);
    }

    private String errorOf(ThrowingRunnable r) {
        try {
            r.run();
            return "none";
        } catch (ShellException e) {
            return e.code();
        }
    }

    private interface ThrowingRunnable {
        void run() throws ShellException;
    }

    private long countFiles(Path dir) throws Exception {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    private boolean hasTempFiles(Path dir) throws Exception {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.anyMatch(p -> p.getFileName().toString().endsWith(".shell-part"));
        }
    }

    // ---- копіювання ----

    @Test
    public void copiesSingleFileAndKeepsOriginal() throws Exception {
        Path f = TestSupport.write(src.resolve("a.txt"), "hello");
        OperationResult r = copy(List.of(f), ConflictPolicy.RENAME, null);
        assertEquals(1, r.processedCount());
        assertEquals("hello", Files.readString(dst.resolve("a.txt")));
        assertTrue(Files.exists(f));
    }

    @Test
    public void copiesDirectoryTreeRecursivelyWithEmptyDirectories() throws Exception {
        TestSupport.write(src.resolve("tree/one.txt"), "1");
        TestSupport.write(src.resolve("tree/sub/two.txt"), "22");
        Files.createDirectories(src.resolve("tree/empty"));
        OperationResult r = copy(List.of(src.resolve("tree")), ConflictPolicy.RENAME, null);
        assertEquals(5, r.processedCount());
        assertEquals("22", Files.readString(dst.resolve("tree/sub/two.txt")));
        assertTrue(Files.isDirectory(dst.resolve("tree/empty")));
        assertEquals(2, countFiles(src.resolve("tree")));
        assertFalse(hasTempFiles(dst));
    }

    @Test
    public void skipPolicyKeepsExistingTarget() throws Exception {
        TestSupport.write(src.resolve("a.txt"), "new");
        TestSupport.write(dst.resolve("a.txt"), "old");
        OperationResult r = copy(List.of(src.resolve("a.txt")), ConflictPolicy.SKIP, null);
        assertEquals(1, r.skippedCount());
        assertEquals("old", Files.readString(dst.resolve("a.txt")));
    }

    @Test
    public void renamePolicyCreatesNumberedCopy() throws Exception {
        TestSupport.write(src.resolve("a.txt"), "new");
        TestSupport.write(dst.resolve("a.txt"), "old");
        copy(List.of(src.resolve("a.txt")), ConflictPolicy.RENAME, null);
        assertEquals("old", Files.readString(dst.resolve("a.txt")));
        assertEquals("new", Files.readString(dst.resolve("a (1).txt")));
        copy(List.of(src.resolve("a.txt")), ConflictPolicy.RENAME, null);
        assertTrue(Files.exists(dst.resolve("a (2).txt")));
    }

    @Test
    public void directoryCannotBeCopiedIntoItself() throws Exception {
        Files.createDirectories(src.resolve("d/inner"));
        String code = errorOf(() -> new CopyOperationCreator().run(TestSupport.request("Copy",
                List.of(src.resolve("d")), src.resolve("d/inner"), ConflictPolicy.RENAME, null), env.context));
        assertEquals(Commands.ERR_INVALID, code);
        assertFalse(Files.exists(src.resolve("d/inner/d")));
    }

    @Test
    public void validationErrors() throws Exception {
        Path f = TestSupport.write(src.resolve("a.txt"), "x");
        assertEquals(Commands.ERR_INVALID, errorOf(() -> copy(List.of(), ConflictPolicy.RENAME, null)));
        assertEquals(Commands.ERR_NOT_FOUND, errorOf(() -> copy(List.of(src.resolve("missing")), ConflictPolicy.RENAME, null)));
        assertEquals(Commands.ERR_NOT_FOUND, errorOf(() -> new CopyOperationCreator().run(TestSupport.request("Copy",
                List.of(f), root.resolve("no-such-dir"), ConflictPolicy.RENAME, null), env.context)));
        assertEquals(Commands.ERR_INVALID, errorOf(() -> new CopyOperationCreator().run(TestSupport.request("Copy",
                List.of(f), null, ConflictPolicy.RENAME, null), env.context)));
        assertEquals(Commands.ERR_FORBIDDEN, errorOf(() -> new CopyOperationCreator().run(TestSupport.request("Copy",
                List.of(f), tmp.getRoot().toPath(), ConflictPolicy.RENAME, null), env.context)));
    }

    @Test
    public void cancelledCopyLeavesNoPartialFiles() throws Exception {
        for (int i = 0; i < 5; i++) {
            Files.write(src.resolve("f" + i), new byte[200_000]);
        }
        env.context.cancel();
        OperationResult r = copy(List.of(src.resolve("f0"), src.resolve("f1"), src.resolve("f2")), ConflictPolicy.RENAME, null);
        assertTrue(r.isCancelled());
        assertFalse(hasTempFiles(dst));
        assertEquals(0, countFiles(dst));
    }

    // ---- переміщення ----

    @Test
    public void movesFileAndRemovesSource() throws Exception {
        TestSupport.write(src.resolve("a.txt"), "moved");
        OperationResult r = move(List.of(src.resolve("a.txt")), ConflictPolicy.RENAME, null);
        assertEquals(1, r.processedCount());
        assertFalse(Files.exists(src.resolve("a.txt")));
        assertEquals("moved", Files.readString(dst.resolve("a.txt")));
    }

    @Test
    public void renameIsMoveWithNewNameInSameDirectory() throws Exception {
        TestSupport.write(src.resolve("old.txt"), "x");
        new MoveOperationCreator().run(TestSupport.request("Move", List.of(src.resolve("old.txt")), src,
                ConflictPolicy.RENAME, "new.txt"), env.context);
        assertFalse(Files.exists(src.resolve("old.txt")));
        assertEquals("x", Files.readString(src.resolve("new.txt")));
    }

    @Test
    public void allowedRootCannotBeMoved() {
        String code = errorOf(() -> new MoveOperationCreator().run(TestSupport.request("Move", List.of(root),
                dst, ConflictPolicy.RENAME, null), env.context));
        assertTrue(code.equals(Commands.ERR_FORBIDDEN) || code.equals(Commands.ERR_INVALID));
    }

    private static void fail_if_missing(Path p) {
        if (!Files.exists(p)) {
            fail("Каталог зник: " + p);
        }
    }
}
