package ua.kpi.shell.server.domain.query;

import ua.kpi.shell.server.domain.FileSystemNode;

public final class NotExpression implements Expression {
    private final Expression inner;

    public NotExpression(Expression inner) {
        this.inner = inner;
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        return !inner.interpret(node);
    }
}
