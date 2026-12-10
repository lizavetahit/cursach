package ua.kpi.shell.server.application;

public final class MoveOperationCreator extends OperationCreator {
    @Override
    protected FileOperation createOperation(OperationRequest request, OperationContext context) {
        return new MoveOperation(request, context);
    }
}
