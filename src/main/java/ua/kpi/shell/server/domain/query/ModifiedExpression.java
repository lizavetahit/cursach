package ua.kpi.shell.server.domain.query;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import ua.kpi.shell.server.domain.FileSystemNode;

/** modified >= 2025-01-31 (порівняння виконується за календарною датою). */
public final class ModifiedExpression implements Expression {
    private final Comparison op;
    private final LocalDate date;

    public ModifiedExpression(Comparison op, LocalDate date) {
        this.op = op;
        this.date = date;
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        LocalDate d = Instant.ofEpochMilli(node.modified()).atZone(ZoneId.systemDefault()).toLocalDate();
        return op.test(d.toEpochDay(), date.toEpochDay());
    }
}
