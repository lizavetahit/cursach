package ua.kpi.shell.server.domain.query;

import ua.kpi.shell.server.domain.FileSystemNode;

/** type = file | type = dir. */
public final class TypeExpression implements Expression {
    private final boolean wantDirectory;
    private final boolean negate;

    public TypeExpression(boolean wantDirectory, boolean negate) {
        this.wantDirectory = wantDirectory;
        this.negate = negate;
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        return (node.isDirectory() == wantDirectory) != negate;
    }
}
