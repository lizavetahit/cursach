package ua.kpi.shell.server.domain;

import java.nio.file.Path;
import java.util.List;

/** Лист дерева: звичайний файл. */
public final class FileNode extends FileSystemNode {

    public FileNode(Path path, long size, long modified, boolean readOnly, boolean link, String problem) {
        super(path, size, modified, readOnly, link, problem);
    }

    @Override
    public boolean isDirectory() {
        return false;
    }

    @Override
    public FileSystemNode clone() {
        return new FileNode(path, size, modified, readOnly, link, problem);
    }

    @Override
    public void rebase(Path oldRoot, Path newRoot) {
        this.path = rebased(oldRoot, newRoot);
    }

    @Override
    public void collect(List<FileSystemNode> out) {
        out.add(this);
    }

    @Override
    public long totalSize() {
        return size;
    }
}
