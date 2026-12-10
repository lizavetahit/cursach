package ua.kpi.shell.server.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.FileSystemNode;
import ua.kpi.shell.server.domain.NodeScanner;

/** Видалення файлів і каталогів разом з уміcтом, у тому числі з атрибутом «лише читання». */
public final class DeleteOperation extends FileOperation {
    private final List<Path> targets = new ArrayList<>();
    private final NodeScanner scanner;

    public DeleteOperation(OperationRequest request, OperationContext context) {
        super(request, context);
        this.scanner = new NodeScanner(context::isCancelled);
    }

    @Override
    protected void validate() throws ShellException {
        if (request.sources().isEmpty()) {
            throw new ShellException(Commands.ERR_INVALID, "Не вибрано жодного об'єкта для видалення");
        }
        for (String raw : request.sources()) {
            Path p = context.guard().resolve(raw);
            if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) {
                throw new ShellException(Commands.ERR_NOT_FOUND, "Об'єкт не знайдено: " + p);
            }
            if (context.guard().isProtectedRoot(p)) {
                throw new ShellException(Commands.ERR_FORBIDDEN, "Корінь диска чи дозволений каталог не можна видаляти: " + p);
            }
            targets.add(p);
        }
    }

    /** План: вузли піддерев у зворотному порядку, щоб вміст видалявся раніше за каталог. */
    @Override
    protected List<PlanItem> buildPlan() throws IOException {
        List<PlanItem> plan = new ArrayList<>();
        for (Path p : targets) {
            List<FileSystemNode> nodes = new ArrayList<>();
            scanner.scan(p).collect(nodes);
            for (int i = nodes.size() - 1; i >= 0; i--) {
                plan.add(new PlanItem(nodes.get(i), null));
            }
        }
        return plan;
    }

    @Override
    protected boolean processItem(PlanItem item) throws IOException {
        Path p = item.source().path();
        TransferOperation.clearReadOnly(p);
        Files.delete(p);
        return true;
    }

    @Override
    protected String journalName() {
        return "Delete";
    }

    @Override
    protected Map<String, Object> journalDetails() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sources", request.sources());
        return m;
    }
}
