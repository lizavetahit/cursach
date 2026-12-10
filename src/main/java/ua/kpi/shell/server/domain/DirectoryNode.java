package ua.kpi.shell.server.domain;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Вузол-контейнер: каталог із дочірніми вузлами. */
public final class DirectoryNode extends FileSystemNode {
    private final List<FileSystemNode> children = new ArrayList<>();

    public DirectoryNode(Path path, long modified, boolean readOnly, boolean link, String problem) {
        super(path, 0, modified, readOnly, link, problem);
    }

    public List<FileSystemNode> children() {
        return children;
    }

    public void add(FileSystemNode child) {
        children.add(child);
    }

    @Override
    public boolean isDirectory() {
        return true;
    }

    @Override
    public FileSystemNode clone() {
        DirectoryNode copy = new DirectoryNode(path, modified, readOnly, link, problem);
        for (FileSystemNode c : children) {
            copy.children.add(c.clone());
        }
        return copy;
    }

    @Override
    public void rebase(Path oldRoot, Path newRoot) {
        Path newPath = rebased(oldRoot, newRoot);
        for (FileSystemNode c : children) {
            c.rebase(oldRoot, newRoot);
        }
        this.path = newPath;
    }

    @Override
    public void collect(List<FileSystemNode> out) {
        out.add(this);
        for (FileSystemNode c : children) {
            c.collect(out);
        }
    }

    @Override
    public long totalSize() {
        long sum = 0;
        for (FileSystemNode c : children) {
            sum += c.totalSize();
        }
        return sum;
    }
}
