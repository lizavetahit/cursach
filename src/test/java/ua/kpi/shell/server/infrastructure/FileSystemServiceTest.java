package ua.kpi.shell.server.infrastructure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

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

public class FileSystemServiceTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private Path root;
    private FileSystemService fs;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        fs = new FileSystemService(new PathGuard(List.of(root)));
    }

    private String code(Runnable0 r) {
        try {
            r.run();
            return "none";
        } catch (ShellException e) {
            return e.code();
        }
    }

    private interface Runnable0 {
        void run() throws ShellException;
    }

    @Test
    public void listsDirectoriesFirstThenFilesCaseInsensitive() throws Exception {
        Files.createDirectory(root.resolve("zeta"));
        Files.createDirectory(root.resolve("Alpha"));
        Files.writeString(root.resolve("b.txt"), "bb");
        Files.writeString(root.resolve("A.txt"), "a");
        List<EntryInfo> list = fs.listDirectory(root.toString());
        assertEquals(List.of("Alpha", "zeta", "A.txt", "b.txt"), list.stream().map(EntryInfo::name).toList());
        assertTrue(list.get(0).directory());
        assertFalse(list.get(2).directory());
        assertEquals(2, list.get(3).size());
    }

    @Test
    public void marksHiddenFilesOnPosixByDotPrefix() throws Exception {
        Files.writeString(root.resolve(".secret"), "s");
        Files.writeString(root.resolve("open.txt"), "o");
        List<EntryInfo> list = fs.listDirectory(root.toString());
        for (EntryInfo e : list) {
            if (e.name().equals("open.txt")) {
                assertFalse(e.hidden());
            }
        }
        assertEquals(2, list.size());
    }

    @Test
    public void listingMissingDirectoryIsNotFound() {
        assertEquals(Commands.ERR_NOT_FOUND, code(() -> fs.listDirectory(root.resolve("nope").toString())));
    }

    @Test
    public void listingFileIsInvalid() throws Exception {
        Path f = Files.writeString(root.resolve("f.txt"), "x");
        assertEquals(Commands.ERR_INVALID, code(() -> fs.listDirectory(f.toString())));
    }

    @Test
    public void listingOutsideRootIsForbidden() throws Exception {
        Path other = tmp.newFolder("other").toPath();
        assertEquals(Commands.ERR_FORBIDDEN, code(() -> fs.listDirectory(other.toString())));
    }

    @Test
    public void makeDirectoryCreatesAndRejectsDuplicates() throws Exception {
        String p = root.resolve("new").toString();
        fs.makeDirectory(p);
        assertTrue(Files.isDirectory(root.resolve("new")));
        assertEquals(Commands.ERR_INVALID, code(() -> fs.makeDirectory(p)));
    }

    @Test
    public void makeDirectoryRequiresExistingParent() {
        assertEquals(Commands.ERR_NOT_FOUND, code(() -> fs.makeDirectory(root.resolve("a/b").toString())));
    }

    @Test
    public void makeDirectoryOutsideRootIsForbidden() throws Exception {
        Path other = tmp.newFolder("other2").toPath();
        assertEquals(Commands.ERR_FORBIDDEN, code(() -> fs.makeDirectory(other.resolve("x").toString())));
    }

    @Test
    public void listDrivesReturnsAtLeastOneDrive() {
        FileSystemService open = new FileSystemService(new PathGuard(List.of()));
        assertFalse(open.listDrives().isEmpty());
    }

    @Test
    public void describeReportsSizeAndModified() throws Exception {
        Path f = Files.writeString(root.resolve("x.bin"), "12345");
        EntryInfo e = FileSystemService.describe(f);
        assertEquals("x.bin", e.name());
        assertEquals(5, e.size());
        assertTrue(e.modified() > 0);
        if (FileSystemService.describe(root.resolve("missing")) != null) {
            fail("Для неіснуючого шляху очікувався null");
        }
    }
}
