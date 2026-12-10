package ua.kpi.shell.server.application;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.FileSystemNode;
import ua.kpi.shell.server.domain.NodeScanner;
import ua.kpi.shell.server.domain.query.Expression;
import ua.kpi.shell.server.domain.query.SearchQueryParser;
import ua.kpi.shell.server.infrastructure.FileSystemService;

/** Рекурсивний пошук за запитом; запит розбирає Interpreter, результати передаються порціями. */
public final class SearchOperation extends FileOperation {
    private static final int BATCH = 100;
    private static final int MAX_RESULTS = 100_000;

    private Path root;
    private Expression expression;
    private final NodeScanner scanner;
    private final List<EntryInfo> batch = new ArrayList<>();
    private long visited;

    public SearchOperation(OperationRequest request, OperationContext context) {
        super(request, context);
        this.scanner = new NodeScanner(context::isCancelled);
    }

    @Override
    protected void validate() throws ShellException {
        if (request.root() == null) {
            throw new ShellException(Commands.ERR_INVALID, "Не вказано каталог пошуку");
        }
        root = context.guard().resolve(request.root());
        if (!Files.isDirectory(root)) {
            throw new ShellException(Commands.ERR_NOT_FOUND, "Каталог пошуку не існує: " + root);
        }
        expression = SearchQueryParser.parse(request.query());
    }

    @Override
    protected List<PlanItem> buildPlan() throws IOException {
        BasicFileAttributes a = Files.readAttributes(root, BasicFileAttributes.class);
        List<PlanItem> plan = new ArrayList<>();
        plan.add(new PlanItem(scanner.describe(root, a), null));
        return plan;
    }

    @Override
    protected boolean processItem(PlanItem item) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (context.isCancelled()) {
                    return FileVisitResult.TERMINATE;
                }
                if (!dir.equals(root)) {
                    check(dir, attrs);
                }
                return result.foundCount() >= MAX_RESULTS ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (context.isCancelled()) {
                    return FileVisitResult.TERMINATE;
                }
                if (!attrs.isSymbolicLink() && !attrs.isOther()) {
                    check(file, attrs);
                }
                return result.foundCount() >= MAX_RESULTS ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                return context.isCancelled() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }
        });
        flush();
        if (context.isCancelled()) {
            result.cancelled();
        }
        return true;
    }

    private void check(Path p, BasicFileAttributes attrs) {
        visited++;
        FileSystemNode node = scanner.describe(p, attrs);
        if (expression.interpret(node)) {
            batch.add(FileSystemService.describe(p, attrs));
            result.found(1);
            if (batch.size() >= BATCH) {
                flush();
            }
        }
        if ((visited & 0xFF) == 0) {
            reportProgress(p.getParent() == null ? p.toString() : p.getParent().toString(), false);
        }
    }

    private void flush() {
        if (!batch.isEmpty()) {
            context.sink().found(new ArrayList<>(batch));
            batch.clear();
        }
    }

    @Override
    protected long estimateTotal(List<PlanItem> plan) {
        return 0;
    }

    @Override
    protected void onCompleted() {
        context.repository().addSearchQuery(request.query());
    }

    @Override
    protected String journalName() {
        return "Search";
    }

    @Override
    protected Map<String, Object> journalDetails() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("root", request.root());
        m.put("query", request.query());
        m.put("found", result.foundCount());
        return m;
    }
}
