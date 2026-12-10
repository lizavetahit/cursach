package ua.kpi.shell.server.application;

import ua.kpi.shell.common.ShellException;

/**
 * Творець операції (Factory Method). Диспетчер працює лише з цим абстрактним типом
 * і не знає конкретних класів операцій.
 */
public abstract class OperationCreator {

    /** Фабричний метод: створює конкретну операцію. */
    protected abstract FileOperation createOperation(OperationRequest request, OperationContext context);

    /** Створює й виконує операцію. */
    public final OperationResult run(OperationRequest request, OperationContext context) throws ShellException {
        FileOperation op = createOperation(request, context);
        return op.execute();
    }
}
