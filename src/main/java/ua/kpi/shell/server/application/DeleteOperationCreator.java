package ua.kpi.shell.server.application;

public final class DeleteOperationCreator extends OperationCreator {
    @Override
    protected FileOperation createOperation(OperationRequest request, OperationContext context) {
        return new DeleteOperation(request, context);
    }
}
