package ua.kpi.shell.server.application;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Копіювання файлів і каталогів (рекурсивно). */
public final class CopyOperation extends TransferOperation {

    public CopyOperation(OperationRequest request, OperationContext context) {
        super(request, context);
    }

    @Override
    protected boolean isMove() {
        return false;
    }

    @Override
    protected List<PlanItem> buildPlan() throws IOException {
        List<PlanItem> plan = new ArrayList<>();
        for (Path src : sources) {
            plan.addAll(planCopy(src, rootDestination(src)));
        }
        return plan;
    }

    @Override
    protected boolean processItem(PlanItem item) throws IOException {
        return copyItem(item, false);
    }

    @Override
    protected String journalName() {
        return "Copy";
    }
}
