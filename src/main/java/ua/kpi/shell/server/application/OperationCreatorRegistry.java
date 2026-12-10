package ua.kpi.shell.server.application;

import java.util.HashMap;
import java.util.Map;
import ua.kpi.shell.common.Commands;

/** Реєстр творців операцій за назвою команди. */
public final class OperationCreatorRegistry {
    private final Map<String, OperationCreator> creators = new HashMap<>();

    public OperationCreatorRegistry register(String command, OperationCreator creator) {
        creators.put(command, creator);
        return this;
    }

    public OperationCreator resolve(String command) {
        return creators.get(command);
    }

    public boolean contains(String command) {
        return creators.containsKey(command);
    }

    public static OperationCreatorRegistry standard() {
        return new OperationCreatorRegistry()
                .register(Commands.COPY, new CopyOperationCreator())
                .register(Commands.MOVE, new MoveOperationCreator())
                .register(Commands.DELETE, new DeleteOperationCreator())
                .register(Commands.SEARCH, new SearchOperationCreator());
    }
}
