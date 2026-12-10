package ua.kpi.shell.server.domain.query;

import ua.kpi.shell.server.domain.FileSystemNode;

public final class AndExpression implements Expression {
    private final Expression left;
    private final Expression right;

    public AndExpression(Expression left, Expression right) {
        this.left = left;
        this.right = right;
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        return left.interpret(node) && right.interpret(node);
    }
}
