package ua.kpi.shell.server.domain.query;

import ua.kpi.shell.server.domain.FileSystemNode;

/** Вираз мови запитів пошуку: перевіряє, чи задовольняє вузол умову. */
public interface Expression {
    boolean interpret(FileSystemNode node);
}
