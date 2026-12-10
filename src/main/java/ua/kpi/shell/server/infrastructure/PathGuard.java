package ua.kpi.shell.server.infrastructure;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;

/**
 * Перевіряє шляхи, що надходять від клієнта: нормалізація, абсолютність,
 * належність до дозволених кореневих каталогів (захист від Path Traversal).
 */
public final class PathGuard {
    private final List<Path> allowedRoots;

    /** Порожній список означає «дозволено все». */
    public PathGuard(List<Path> allowedRoots) {
        List<Path> roots = new ArrayList<>();
        for (Path r : allowedRoots) {
            roots.add(canonical(r.toAbsolutePath().normalize()));
        }
        this.allowedRoots = List.copyOf(roots);
    }

    public boolean isUnrestricted() {
        return allowedRoots.isEmpty();
    }

    public List<Path> allowedRoots() {
        return allowedRoots;
    }

    /** Розбирає, нормалізує й перевіряє шлях; кидає ShellException, якщо шлях недопустимий. */
    public Path resolve(String raw) throws ShellException {
        if (raw == null || raw.isBlank() || raw.indexOf('\0') >= 0) {
            throw new ShellException(Commands.ERR_INVALID, "Порожній або некоректний шлях");
        }
        Path p;
        try {
            p = Paths.get(raw);
        } catch (InvalidPathException e) {
            throw new ShellException(Commands.ERR_INVALID, "Некоректний шлях: " + raw);
        }
        if (!p.isAbsolute()) {
            throw new ShellException(Commands.ERR_INVALID, "Потрібен абсолютний шлях: " + raw);
        }
        p = p.normalize();
        ensureAllowed(p);
        return p;
    }

    /** Перевіряє, що шлях (з урахуванням символічних посилань) лежить усередині дозволеного кореня. */
    public void ensureAllowed(Path normalized) throws ShellException {
        if (allowedRoots.isEmpty()) {
            return;
        }
        Path real = canonical(normalized);
        for (Path root : allowedRoots) {
            if (real.startsWith(root)) {
                return;
            }
        }
        throw new ShellException(Commands.ERR_FORBIDDEN, "Доступ до шляху заборонено: " + normalized);
    }

    /** Чи є шлях самим дозволеним коренем або коренем диска (їх не можна видаляти чи переміщувати). */
    public boolean isProtectedRoot(Path p) {
        Path n = p.toAbsolutePath().normalize();
        if (n.getParent() == null) {
            return true;
        }
        for (Path r : allowedRoots) {
            if (r.equals(canonical(n))) {
                return true;
            }
        }
        return false;
    }

    /** Реальний шлях найближчого існуючого предка + решта шляху. */
    private static Path canonical(Path p) {
        Path existing = p;
        Path tail = null;
        while (existing != null && !Files.exists(existing)) {
            Path name = existing.getFileName();
            tail = tail == null ? name : name.resolve(tail);
            existing = existing.getParent();
        }
        if (existing == null) {
            return p;
        }
        try {
            Path real = existing.toRealPath();
            return tail == null ? real : real.resolve(tail);
        } catch (IOException e) {
            return p;
        }
    }
}
