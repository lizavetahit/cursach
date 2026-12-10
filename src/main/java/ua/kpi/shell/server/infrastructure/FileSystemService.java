package ua.kpi.shell.server.infrastructure;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.DriveInfo;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.ShellException;

/** Адаптер до файлової системи ОС: перелік дисків, вмісту каталогів, створення каталогів. */
public final class FileSystemService {
    private final PathGuard guard;

    public FileSystemService(PathGuard guard) {
        this.guard = guard;
    }

    public List<DriveInfo> listDrives() {
        List<DriveInfo> result = new ArrayList<>();
        for (Path root : FileSystems.getDefault().getRootDirectories()) {
            if (!guard.isUnrestricted() && !coversAllowed(root)) {
                continue;
            }
            String label = "";
            String type = "";
            long total = 0;
            long free = 0;
            boolean ready = false;
            try {
                if (Files.isReadable(root)) {
                    FileStore store = Files.getFileStore(root);
                    label = store.name() == null ? "" : store.name();
                    type = store.type() == null ? "" : store.type();
                    total = store.getTotalSpace();
                    free = store.getUsableSpace();
                    ready = true;
                }
            } catch (IOException | RuntimeException e) {
                ready = false;
            }
            result.add(new DriveInfo(root.toString(), label, type, total, free, ready));
        }
        return result;
    }

    private boolean coversAllowed(Path root) {
        for (Path a : guard.allowedRoots()) {
            if (a.startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    /** Вміст каталогу: спочатку каталоги, потім файли, всередині груп – за іменем без урахування регістру. */
    public List<EntryInfo> listDirectory(String rawPath) throws ShellException {
        Path dir = guard.resolve(rawPath);
        if (!Files.exists(dir)) {
            throw new ShellException(Commands.ERR_NOT_FOUND, "Каталог не знайдено: " + dir);
        }
        if (!Files.isDirectory(dir)) {
            throw new ShellException(Commands.ERR_INVALID, "Це не каталог: " + dir);
        }
        List<EntryInfo> list = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                EntryInfo info = describe(p);
                if (info != null) {
                    list.add(info);
                }
            }
        } catch (AccessDeniedException e) {
            throw new ShellException(Commands.ERR_FORBIDDEN, "Немає прав доступу до каталогу: " + dir);
        } catch (NoSuchFileException e) {
            throw new ShellException(Commands.ERR_NOT_FOUND, "Каталог не знайдено: " + dir);
        } catch (IOException | RuntimeException e) {
            throw new ShellException(Commands.ERR_IO, "Не вдалося прочитати каталог " + dir + ": " + e.getMessage());
        }
        list.sort(Comparator.comparing((EntryInfo e) -> !e.directory())
                .thenComparing(e -> e.name().toLowerCase()));
        return list;
    }

    /** Створює EntryInfo для шляху; null, якщо атрибути прочитати неможливо. */
    public static EntryInfo describe(Path p) {
        try {
            BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return describe(p, a);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static EntryInfo describe(Path p, BasicFileAttributes a) {
        boolean hidden = false;
        boolean readOnly = false;
        try {
            if (a instanceof DosFileAttributes d) {
                hidden = d.isHidden();
                readOnly = d.isReadOnly();
            } else {
                Path fn = p.getFileName();
                hidden = fn != null && fn.toString().startsWith(".");
                readOnly = !Files.isWritable(p);
            }
        } catch (RuntimeException e) {
            // атрибути недоступні – залишаємо значення за замовчуванням
        }
        String name = p.getFileName() == null ? p.toString() : p.getFileName().toString();
        return new EntryInfo(name, p.toString(), a.isDirectory(), a.isDirectory() ? 0 : a.size(),
                a.lastModifiedTime().toMillis(), hidden, readOnly);
    }

    public void makeDirectory(String rawPath) throws ShellException {
        Path dir = guard.resolve(rawPath);
        if (Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
            throw new ShellException(Commands.ERR_INVALID, "Об'єкт із таким іменем уже існує: " + dir);
        }
        Path parent = dir.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new ShellException(Commands.ERR_NOT_FOUND, "Батьківський каталог не існує: " + parent);
        }
        try {
            Files.createDirectory(dir);
        } catch (AccessDeniedException e) {
            throw new ShellException(Commands.ERR_FORBIDDEN, "Немає прав на створення каталогу: " + dir);
        } catch (IOException e) {
            throw new ShellException(Commands.ERR_IO, "Не вдалося створити каталог: " + e.getMessage());
        }
    }
}
