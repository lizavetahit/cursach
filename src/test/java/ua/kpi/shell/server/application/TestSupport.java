package ua.kpi.shell.server.application;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.server.infrastructure.FileShellRepository;
import ua.kpi.shell.server.infrastructure.PathGuard;
import ua.kpi.shell.server.infrastructure.ShellRepository;

/** Спільні допоміжні засоби тестів операцій. */
final class TestSupport {
    static final class Events implements OperationContext.EventSink {
        final List<long[]> progress = new ArrayList<>();
        final List<EntryInfo> found = new ArrayList<>();

        @Override
        public void progress(long done, long total, long itemsDone, long itemsTotal, String current) {
            progress.add(new long[] {done, total, itemsDone, itemsTotal});
        }

        @Override
        public void found(List<EntryInfo> batch) {
            found.addAll(batch);
        }
    }

    final Path root;
    final ShellRepository repo;
    final Events events = new Events();
    final OperationContext context;

    TestSupport(Path root, Path dataDir) {
        this.root = root;
        this.repo = new FileShellRepository(dataDir);
        this.context = new OperationContext(new PathGuard(List.of(root)), repo, events);
    }

    static Path write(Path p, String text) throws java.io.IOException {
        Files.createDirectories(p.getParent());
        return Files.writeString(p, text);
    }

    static OperationRequest request(String kind, List<Path> sources, Path target, ConflictPolicy policy, String newName) {
        return new OperationRequest(kind, sources.stream().map(Path::toString).toList(),
                target == null ? null : target.toString(), policy, newName, null, null);
    }
}
