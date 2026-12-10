package ua.kpi.shell.server.application;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.FileSystemNode;

/**
 * Переміщення та перейменування. У межах одного тому виконується миттєва операція
 * Files.move; між різними томами – копіювання з наступним видаленням джерела.
 */
public final class MoveOperation extends TransferOperation {
    private final Set<Path> atomicRoots = new HashSet<>();
    private final List<FileSystemNode> copiedTrees = new ArrayList<>();

    public MoveOperation(OperationRequest request, OperationContext context) {
        super(request, context);
    }

    @Override
    protected boolean isMove() {
        return true;
    }

    @Override
    protected void validate() throws ShellException {
        super.validate();
        if (request.newName() != null && sources.get(0).getFileName().toString().equals(request.newName())
                && sources.get(0).getParent().equals(targetDir)) {
            throw new ShellException(Commands.ERR_INVALID, "Нове ім'я збігається з поточним");
        }
    }

    @Override
    protected List<PlanItem> buildPlan() throws IOException {
        List<PlanItem> plan = new ArrayList<>();
        for (Path src : sources) {
            Path dst = rootDestination(src);
            if (dst.equals(src)) {
                continue;
            }
            boolean dstIsDir = Files.isDirectory(dst, LinkOption.NOFOLLOW_LINKS);
            if (sameVolume(src, targetDir) && !dstIsDir) {
                BasicFileAttributes a = Files.readAttributes(src, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                plan.add(new PlanItem(scanner.describe(src, a), dst));
                atomicRoots.add(src);
            } else {
                List<PlanItem> items = planCopy(src, dst);
                plan.addAll(items);
                copiedTrees.add(items.get(0).source());
            }
        }
        return plan;
    }

    private static boolean sameVolume(Path a, Path b) {
        try {
            return Files.getFileStore(a).equals(Files.getFileStore(b));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    @Override
    protected boolean processItem(PlanItem item) throws IOException {
        Path src = item.source().path();
        if (!atomicRoots.contains(src)) {
            return copyItem(item, true);
        }
        Path dst = item.target();
        if (Files.exists(dst, LinkOption.NOFOLLOW_LINKS)) {
            if (request.policy() == ConflictPolicy.SKIP) {
                return false;
            }
            if (item.source().isDirectory()) {
                throw new IOException("Каталог не можна перемістити на існуючий файл: " + dst);
            }
            clearReadOnly(dst);
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
            return true;
        }
        try {
            Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(src, dst);
        }
        return true;
    }

    /** Після копіювання між томами видаляємо порожні каталоги-джерела (знизу вгору). */
    @Override
    protected void onCompleted() {
        if (result.isCancelled()) {
            return;
        }
        for (FileSystemNode tree : copiedTrees) {
            List<FileSystemNode> all = new ArrayList<>();
            tree.collect(all);
            for (int i = all.size() - 1; i >= 0; i--) {
                FileSystemNode n = all.get(i);
                if (n.isDirectory()) {
                    try {
                        deleteWithAttributes(n.path());
                    } catch (DirectoryNotEmptyException e) {
                        // у каталозі лишились пропущені об'єкти – залишаємо його
                    } catch (IOException e) {
                        result.fail(n.path().toString(), describe(e));
                    }
                }
            }
        }
    }

    @Override
    protected String journalName() {
        return "Move";
    }
}
