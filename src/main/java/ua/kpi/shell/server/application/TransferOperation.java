package ua.kpi.shell.server.application;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.DosFileAttributeView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.FileSystemNode;
import ua.kpi.shell.server.domain.NodeScanner;

/**
 * Спільна частина копіювання та переміщення: перевірка джерел і цілі, визначення
 * імен призначення за політикою конфліктів, планування копіювання клонуванням
 * дерева вузлів і блокове копіювання файлів.
 */
public abstract class TransferOperation extends FileOperation {
    private static final int BLOCK = 1024 * 1024;

    protected final List<Path> sources = new ArrayList<>();
    protected Path targetDir;
    protected final NodeScanner scanner;

    protected TransferOperation(OperationRequest request, OperationContext context) {
        super(request, context);
        this.scanner = new NodeScanner(context::isCancelled);
    }

    protected abstract boolean isMove();

    @Override
    protected void validate() throws ShellException {
        if (request.sources().isEmpty()) {
            throw new ShellException(Commands.ERR_INVALID, "Не вибрано жодного об'єкта");
        }
        if (request.target() == null) {
            throw new ShellException(Commands.ERR_INVALID, "Не вказано цільовий каталог");
        }
        targetDir = context.guard().resolve(request.target());
        if (!Files.isDirectory(targetDir)) {
            throw new ShellException(Commands.ERR_NOT_FOUND, "Цільовий каталог не існує: " + targetDir);
        }
        for (String raw : request.sources()) {
            Path src = context.guard().resolve(raw);
            if (!Files.exists(src, LinkOption.NOFOLLOW_LINKS)) {
                throw new ShellException(Commands.ERR_NOT_FOUND, "Об'єкт не знайдено: " + src);
            }
            if (Files.isDirectory(src, LinkOption.NOFOLLOW_LINKS)
                    && (targetDir.equals(src) || targetDir.startsWith(src))) {
                throw new ShellException(Commands.ERR_INVALID,
                        "Не можна " + (isMove() ? "перемістити" : "скопіювати") + " каталог у самого себе: " + src);
            }
            if (isMove() && context.guard().isProtectedRoot(src)) {
                throw new ShellException(Commands.ERR_FORBIDDEN, "Корінь диска чи дозволений каталог не можна переміщувати: " + src);
            }
            sources.add(src);
        }
        if (request.newName() != null) {
            validateNewName(request.newName());
            if (sources.size() != 1) {
                throw new ShellException(Commands.ERR_INVALID, "Нове ім'я можна задати лише для одного об'єкта");
            }
        }
    }

    private static void validateNewName(String n) throws ShellException {
        if (n.contains("/") || n.contains("\\") || n.equals(".") || n.equals("..")
                || n.chars().anyMatch(c -> "<>:\"|?*".indexOf(c) >= 0 || c < 32)) {
            throw new ShellException(Commands.ERR_INVALID, "Недопустиме ім'я: " + n);
        }
    }

    /** Ім'я кореня призначення з урахуванням нового імені та політики конфліктів. */
    protected Path rootDestination(Path src) {
        String name = request.newName() != null ? request.newName() : src.getFileName().toString();
        Path dst = targetDir.resolve(name);
        boolean exists = Files.exists(dst, LinkOption.NOFOLLOW_LINKS);
        if (dst.equals(src) && !isMove()) {
            return uniqueName(dst);
        }
        if (exists && request.policy() == ConflictPolicy.RENAME && !dst.equals(src)) {
            return uniqueName(dst);
        }
        return dst;
    }

    /** name (1).ext, name (2).ext ... */
    protected static Path uniqueName(Path p) {
        String n = p.getFileName().toString();
        int dot = n.lastIndexOf('.');
        String base = dot > 0 ? n.substring(0, dot) : n;
        String ext = dot > 0 ? n.substring(dot) : "";
        for (int i = 1; i < 10000; i++) {
            Path c = p.resolveSibling(base + " (" + i + ")" + ext);
            if (!Files.exists(c, LinkOption.NOFOLLOW_LINKS)) {
                return c;
            }
        }
        return p;
    }

    /**
     * Планує копіювання піддерева: знімок джерела клонується й переноситься на шлях призначення
     * (Prototype), після чого обидва дерева обходяться паралельно.
     */
    protected List<PlanItem> planCopy(Path src, Path dstRoot) throws IOException {
        FileSystemNode snapshot = scanner.scan(src);
        FileSystemNode target = snapshot.clone();
        target.rebase(src, dstRoot);
        List<FileSystemNode> from = new ArrayList<>();
        List<FileSystemNode> to = new ArrayList<>();
        snapshot.collect(from);
        target.collect(to);
        List<PlanItem> items = new ArrayList<>();
        for (int i = 0; i < from.size(); i++) {
            items.add(new PlanItem(from.get(i), to.get(i).path()));
        }
        return items;
    }

    @Override
    protected long estimateTotal(List<PlanItem> plan) {
        long sum = 0;
        for (PlanItem i : plan) {
            if (!i.source().isDirectory() && !i.source().isLink()) {
                sum += i.source().size();
            }
        }
        return sum;
    }

    @Override
    protected long itemWeight(PlanItem item) {
        return 0;
    }

    /** Копіює один елемент плану (каталог створюється, файл копіюється блоками). */
    protected boolean copyItem(PlanItem item, boolean deleteSource) throws IOException {
        FileSystemNode node = item.source();
        if (node.isLink()) {
            return false;
        }
        if (node.problem() != null) {
            throw new IOException(node.problem());
        }
        Path src = node.path();
        Path dst = item.target();
        if (node.isDirectory()) {
            if (Files.exists(dst, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(dst, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Об'єкт із таким іменем уже існує і не є каталогом: " + dst);
            }
            Files.createDirectories(dst);
            return true;
        }
        if (Files.exists(dst, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isDirectory(dst, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("У цілі існує каталог із таким іменем: " + dst);
            }
            if (src.equals(dst)) {
                dst = uniqueName(dst);
            } else if (request.policy() == ConflictPolicy.SKIP) {
                return false;
            } else if (request.policy() == ConflictPolicy.RENAME) {
                dst = uniqueName(dst);
            }
        }
        copyFile(src, dst, node.modified());
        if (deleteSource) {
            deleteWithAttributes(src);
        }
        return true;
    }

    private void copyFile(Path src, Path dst, long modified) throws IOException {
        Path tmp = dst.resolveSibling(dst.getFileName() + ".shell-part");
        boolean completed = false;
        try (InputStream in = Files.newInputStream(src);
             OutputStream out = Files.newOutputStream(tmp, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                     StandardOpenOption.WRITE)) {
            byte[] buf = new byte[BLOCK];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (context.isCancelled()) {
                    throw new IOException("Операцію скасовано");
                }
                out.write(buf, 0, n);
                advance(n, src.getFileName().toString());
            }
            completed = true;
        } finally {
            if (!completed) {
                Files.deleteIfExists(tmp);
            }
        }
        try {
            clearReadOnly(dst);
            Files.move(tmp, dst, StandardCopyOption.REPLACE_EXISTING);
            Files.setLastModifiedTime(dst, java.nio.file.attribute.FileTime.fromMillis(modified));
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
    }

    protected static void clearReadOnly(Path p) {
        try {
            DosFileAttributeView v = Files.getFileAttributeView(p, DosFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
            if (v != null && Files.exists(p, LinkOption.NOFOLLOW_LINKS) && v.readAttributes().isReadOnly()) {
                v.setReadOnly(false);
            }
        } catch (IOException | RuntimeException e) {
            // якщо атрибут зняти не вдалося, наступна дія повідомить про помилку
        }
    }

    protected static void deleteWithAttributes(Path p) throws IOException {
        clearReadOnly(p);
        Files.delete(p);
    }

    @Override
    protected Map<String, Object> journalDetails() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sources", request.sources());
        m.put("target", request.target());
        m.put("policy", request.policy().name());
        return m;
    }
}
