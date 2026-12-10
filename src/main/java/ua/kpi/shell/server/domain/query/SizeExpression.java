package ua.kpi.shell.server.domain.query;

import ua.kpi.shell.server.domain.FileSystemNode;

/** size > 10MB. Каталоги за розміром не відбираються. */
public final class SizeExpression implements Expression {
    private final Comparison op;
    private final long bytes;

    public SizeExpression(Comparison op, long bytes) {
        this.op = op;
        this.bytes = bytes;
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        return !node.isDirectory() && op.test(node.size(), bytes);
    }
}
