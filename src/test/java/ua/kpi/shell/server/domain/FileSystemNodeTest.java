package ua.kpi.shell.server.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FileSystemNodeTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private DirectoryNode sampleTree(Path root) {
        DirectoryNode dir = new DirectoryNode(root, 1000, false, false, null);
        dir.add(new FileNode(root.resolve("a.txt"), 10, 1, false, false, null));
        DirectoryNode sub = new DirectoryNode(root.resolve("sub"), 2000, false, false, null);
        sub.add(new FileNode(root.resolve("sub").resolve("b.log"), 32, 2, false, false, null));
        dir.add(sub);
        return dir;
    }

    @Test
    public void totalSizeSumsFilesOfWholeSubtree() {
        assertEquals(42, sampleTree(Path.of("/src/photos")).totalSize());
    }

    @Test
    public void collectReturnsNodesInPreOrder() {
        List<FileSystemNode> out = new ArrayList<>();
        sampleTree(Path.of("/src/photos")).collect(out);
        assertEquals(4, out.size());
        assertEquals("photos", out.get(0).name());
        assertEquals("a.txt", out.get(1).name());
        assertEquals("sub", out.get(2).name());
        assertEquals("b.log", out.get(3).name());
    }

    @Test
    public void cloneIsDeepAndIndependent() {
        DirectoryNode original = sampleTree(Path.of("/src/photos"));
        DirectoryNode copy = (DirectoryNode) original.clone();
        assertNotSame(original, copy);
        assertNotSame(original.children().get(1), copy.children().get(1));
        copy.rebase(Path.of("/src/photos"), Path.of("/dst/photos"));
        assertEquals(Path.of("/src/photos"), original.path());
        assertEquals(Path.of("/dst/photos"), copy.path());
    }

    @Test
    public void rebaseMovesAllDescendantsToNewRoot() {
        DirectoryNode copy = (DirectoryNode) sampleTree(Path.of("/src/photos")).clone();
        copy.rebase(Path.of("/src/photos"), Path.of("/dst/album"));
        List<FileSystemNode> out = new ArrayList<>();
        copy.collect(out);
        assertEquals(Path.of("/dst/album"), out.get(0).path());
        assertEquals(Path.of("/dst/album/a.txt"), out.get(1).path());
        assertEquals(Path.of("/dst/album/sub"), out.get(2).path());
        assertEquals(Path.of("/dst/album/sub/b.log"), out.get(3).path());
    }

    @Test
    public void fileNodeCloneKeepsAttributes() {
        FileNode f = new FileNode(Path.of("/x/y.txt"), 7, 99, true, false, null);
        FileSystemNode c = f.clone();
        assertNotSame(f, c);
        assertEquals(7, c.size());
        assertEquals(99, c.modified());
        assertTrue(c.readOnly());
        c.rebase(Path.of("/x/y.txt"), Path.of("/z/renamed.txt"));
        assertEquals("renamed.txt", c.name());
        assertEquals("y.txt", f.name());
    }

    @Test
    public void extensionIsEmptyForDirectoriesAndDotFiles() {
        assertEquals("txt", new FileNode(Path.of("/a/b.txt"), 1, 1, false, false, null).extension());
        assertEquals("", new FileNode(Path.of("/a/.gitignore"), 1, 1, false, false, null).extension());
        assertEquals("", new DirectoryNode(Path.of("/a/b.d"), 1, false, false, null).extension());
    }

    @Test
    public void scannerBuildsTreeFromRealDirectory() throws Exception {
        Path root = tmp.newFolder("tree").toPath();
        Files.writeString(root.resolve("one.txt"), "12345");
        Files.createDirectories(root.resolve("d/e"));
        Files.writeString(root.resolve("d/e/two.txt"), "1234567890");
        FileSystemNode node = new NodeScanner(() -> false).scan(root);
        assertTrue(node.isDirectory());
        assertEquals(15, node.totalSize());
        List<FileSystemNode> all = new ArrayList<>();
        node.collect(all);
        assertEquals(5, all.size());
    }

    @Test
    public void scannerStopsWhenCancelled() throws Exception {
        Path root = tmp.newFolder("big").toPath();
        for (int i = 0; i < 20; i++) {
            Files.writeString(root.resolve("f" + i), "x");
        }
        FileSystemNode node = new NodeScanner(() -> true).scan(root);
        List<FileSystemNode> all = new ArrayList<>();
        node.collect(all);
        assertTrue(all.size() < 21);
    }

    @Test
    public void scannerMarksSymbolicLinkAndDoesNotFollowIt() throws Exception {
        Path root = tmp.newFolder("lk").toPath();
        Path target = tmp.newFolder("target").toPath();
        Files.writeString(target.resolve("secret.txt"), "secret");
        try {
            Files.createSymbolicLink(root.resolve("link"), target);
        } catch (UnsupportedOperationException | java.io.IOException e) {
            return;
        }
        FileSystemNode node = new NodeScanner(() -> false).scan(root);
        List<FileSystemNode> all = new ArrayList<>();
        node.collect(all);
        assertEquals(2, all.size());
        assertTrue(all.get(1).isLink());
        assertEquals(0, node.totalSize() - all.get(1).size());
    }
}
