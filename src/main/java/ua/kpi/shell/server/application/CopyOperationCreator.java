package ua.kpi.shell.server.application;

public final class CopyOperationCreator extends OperationCreator {
    @Override
    protected FileOperation createOperation(OperationRequest request, OperationContext context) {
        return new CopyOperation(request, context);
    }
}
