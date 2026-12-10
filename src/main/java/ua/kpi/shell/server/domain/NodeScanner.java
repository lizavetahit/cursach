package ua.kpi.shell.server.domain;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.util.function.BooleanSupplier;

/** Будує знімок піддерева файлової системи, не слідуючи за символічними посиланнями. */
public final class NodeScanner {
    private final BooleanSupplier cancelled;

    public NodeScanner(BooleanSupplier cancelled) {
        this.cancelled = cancelled;
    }

    /** Повне піддерево. */
    public FileSystemNode scan(Path path) throws IOException {
        return build(path, true);
    }

    /** Один вузол без дочірніх (для пошуку, де обхід виконується окремо). */
    public FileSystemNode describe(Path path, BasicFileAttributes attrs) {
        return create(path, attrs, null);
    }

    private FileSystemNode build(Path path, boolean recurse) throws IOException {
        BasicFileAttributes a = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        FileSystemNode node = create(path, a, null);
        if (recurse && node instanceof DirectoryNode dir && !dir.isLink()) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(path)) {
                for (Path child : ds) {
                    if (cancelled.getAsBoolean()) {
                        break;
                    }
                    try {
                        dir.add(build(child, true));
                    } catch (IOException e) {
                        dir.add(new FileNode(child, 0, 0, false, false, e.getMessage()));
                    }
                }
            } catch (IOException e) {
                DirectoryNode broken = new DirectoryNode(path, dir.modified(), dir.readOnly(), false,
                        "Не вдалося прочитати каталог: " + e.getMessage());
                return broken;
            }
        }
        return node;
    }

    private static FileSystemNode create(Path path, BasicFileAttributes a, String problem) {
        boolean link = a.isSymbolicLink() || a.isOther();
        boolean ro = false;
        if (a instanceof DosFileAttributes d) {
            ro = d.isReadOnly();
        }
        if (a.isDirectory() && !link) {
            return new DirectoryNode(path, a.lastModifiedTime().toMillis(), ro, false, problem);
        }
        return new FileNode(path, a.size(), a.lastModifiedTime().toMillis(), ro, link, problem);
    }
}
