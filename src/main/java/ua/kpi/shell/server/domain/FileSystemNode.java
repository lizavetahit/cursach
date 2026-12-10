package ua.kpi.shell.server.domain;

import ua.kpi.shell.common.Prototype;

import java.nio.file.Path;
import java.util.List;

/**
 * Вузол знімка файлової системи (файл або каталог). Знімок будується один раз
 * сканером, а для планування операцій клонується й переноситься на нові шляхи.
 */
public abstract class FileSystemNode implements Prototype<FileSystemNode> {
    protected Path path;
    protected final long size;
    protected final long modified;
    protected final boolean readOnly;
    /** Символічне посилання або точка повторного аналізу: такі вузли операції пропускають. */
    protected final boolean link;
    /** Повідомлення про помилку читання вузла (наприклад, немає прав) або null. */
    protected final String problem;

    protected FileSystemNode(Path path, long size, long modified, boolean readOnly, boolean link, String problem) {
        this.path = path;
        this.size = size;
        this.modified = modified;
        this.readOnly = readOnly;
        this.link = link;
        this.problem = problem;
    }

    public Path path() {
        return path;
    }

    public String name() {
        return path.getFileName() == null ? path.toString() : path.getFileName().toString();
    }

    public long size() {
        return size;
    }

    public long modified() {
        return modified;
    }

    public boolean readOnly() {
        return readOnly;
    }

    public boolean isLink() {
        return link;
    }

    public String problem() {
        return problem;
    }

    public abstract boolean isDirectory();

    /** Розширення без крапки (для каталогів порожнє). */
    public String extension() {
        if (isDirectory()) {
            return "";
        }
        String n = name();
        int i = n.lastIndexOf('.');
        return i > 0 ? n.substring(i + 1) : "";
    }

    /** Глибока копія вузла (разом з нащадками). */
    @Override
    public abstract FileSystemNode clone();

    /**
     * Переносить вузол і всіх нащадків з піддерева oldRoot у піддерево newRoot:
     * префікс шляху oldRoot замінюється на newRoot (це змінює й ім'я кореня, якщо воно інше).
     */
    public abstract void rebase(Path oldRoot, Path newRoot);

    /** Вузли піддерева в прямому порядку (спочатку каталог, потім вміст). */
    public abstract void collect(List<FileSystemNode> out);

    /** Загальний розмір файлів піддерева. */
    public abstract long totalSize();

    protected Path rebased(Path oldRoot, Path newRoot) {
        return newRoot.resolve(oldRoot.relativize(path).toString());
    }
}
