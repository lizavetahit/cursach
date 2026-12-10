package ua.kpi.shell.server.infrastructure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;

public class PathGuardTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static void expectCode(PathGuard g, String path, String code) {
        try {
            g.resolve(path);
            fail("Очікувався код " + code + " для " + path);
        } catch (ShellException e) {
            assertEquals(code, e.code());
        }
    }

    @Test
    public void rejectsBlankNullAndNulCharacter() {
        PathGuard g = new PathGuard(List.of());
        expectCode(g, null, Commands.ERR_INVALID);
        expectCode(g, "  ", Commands.ERR_INVALID);
        expectCode(g, "/tmp/a\0b", Commands.ERR_INVALID);
    }

    @Test
    public void rejectsRelativePaths() {
        PathGuard g = new PathGuard(List.of());
        expectCode(g, "folder/file.txt", Commands.ERR_INVALID);
        expectCode(g, "../file.txt", Commands.ERR_INVALID);
    }

    @Test
    public void unrestrictedGuardAcceptsAnyAbsolutePathAndNormalizesIt() throws Exception {
        PathGuard g = new PathGuard(List.of());
        assertTrue(g.isUnrestricted());
        Path p = tmp.getRoot().toPath().toAbsolutePath();
        assertEquals(p, g.resolve(p.resolve("a").resolve("..").toString()));
    }

    @Test
    public void allowsPathsInsideRootAndForbidsOutside() throws Exception {
        Path root = tmp.newFolder("root").toPath();
        Path outside = tmp.newFolder("other").toPath();
        PathGuard g = new PathGuard(List.of(root));
        assertFalse(g.isUnrestricted());
        assertEquals(root.resolve("a"), g.resolve(root.resolve("a").toString()).toAbsolutePath().normalize()
                .getParent().resolve("a"));
        expectCode(g, outside.toString(), Commands.ERR_FORBIDDEN);
    }

    @Test
    public void dotDotCannotEscapeRoot() throws Exception {
        Path root = tmp.newFolder("root").toPath();
        PathGuard g = new PathGuard(List.of(root));
        expectCode(g, root.resolve("sub").resolve("..").resolve("..").toString(), Commands.ERR_FORBIDDEN);
    }

    @Test
    public void siblingWithCommonPrefixIsForbidden() throws Exception {
        Path root = tmp.newFolder("data").toPath();
        Path sibling = tmp.newFolder("data-private").toPath();
        PathGuard g = new PathGuard(List.of(root));
        expectCode(g, sibling.toString(), Commands.ERR_FORBIDDEN);
    }

    @Test
    public void rootsAreProtected() throws Exception {
        Path root = tmp.newFolder("root").toPath();
        Path sub = Files.createDirectory(root.resolve("sub"));
        PathGuard g = new PathGuard(List.of(root));
        assertTrue(g.isProtectedRoot(root));
        assertFalse(g.isProtectedRoot(sub));
        assertTrue(g.isProtectedRoot(root.getRoot()));
    }

    @Test
    public void symbolicLinkCannotLeadOutsideRoot() throws Exception {
        Path root = tmp.newFolder("root").toPath();
        Path outside = tmp.newFolder("outside").toPath();
        Files.writeString(outside.resolve("secret.txt"), "x");
        Path link = root.resolve("link");
        try {
            Files.createSymbolicLink(link, outside);
        } catch (UnsupportedOperationException | IOException e) {
            return; // символічні посилання недоступні в цьому середовищі (наприклад, немає прав у Windows)
        }
        PathGuard g = new PathGuard(List.of(root));
        expectCode(g, new File(link.toFile(), "secret.txt").getPath(), Commands.ERR_FORBIDDEN);
    }
}
