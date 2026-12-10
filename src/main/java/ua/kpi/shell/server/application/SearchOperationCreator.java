package ua.kpi.shell.server.application;

public final class SearchOperationCreator extends OperationCreator {
    @Override
    protected FileOperation createOperation(OperationRequest request, OperationContext context) {
        return new SearchOperation(request, context);
    }
}
