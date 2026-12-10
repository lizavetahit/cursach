package ua.kpi.shell.server.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.DriveInfo;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.infrastructure.FileSystemService;
import ua.kpi.shell.server.infrastructure.PathGuard;
import ua.kpi.shell.server.infrastructure.ShellRepository;

/**
 * Диспетчер команд: за назвою команди викликає сервіс файлової системи, сховище або,
 * для тривалих операцій, творця з реєстру.
 */
public final class CommandDispatcher {
    private final FileSystemService fileSystem;
    private final ShellRepository repository;
    private final PathGuard guard;
    private final OperationCreatorRegistry registry;

    public CommandDispatcher(FileSystemService fileSystem, ShellRepository repository, PathGuard guard,
                             OperationCreatorRegistry registry) {
        this.fileSystem = fileSystem;
        this.repository = repository;
        this.guard = guard;
        this.registry = registry;
    }

    public PathGuard guard() {
        return guard;
    }

    public ShellRepository repository() {
        return repository;
    }

    /** Чи команда є тривалою операцією (виконується через творця й підтримує скасування). */
    public boolean isOperation(String command) {
        return registry.contains(command);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> dispatch(String command, Map<String, Object> payload, OperationContext context)
            throws ShellException {
        Map<String, Object> out = new LinkedHashMap<>();
        OperationCreator creator = registry.resolve(command);
        if (creator != null) {
            OperationRequest req = OperationRequest.fromPayload(command, payload);
            return creator.run(req, context).toMap();
        }
        switch (command) {
            case Commands.LIST_DRIVES -> {
                List<Object> l = new ArrayList<>();
                for (DriveInfo d : fileSystem.listDrives()) {
                    l.add(d.toMap());
                }
                out.put("drives", l);
            }
            case Commands.LIST_DIRECTORY -> {
                String path = string(payload, "path");
                List<Object> l = new ArrayList<>();
                for (EntryInfo e : fileSystem.listDirectory(path)) {
                    l.add(e.toMap());
                }
                out.put("path", guard.resolve(path).toString());
                out.put("entries", l);
            }
            case Commands.MAKE_DIRECTORY -> fileSystem.makeDirectory(string(payload, "path"));
            case Commands.GET_FAVORITES -> out.put("favorites", repository.getFavorites());
            case Commands.ADD_FAVORITE -> repository.addFavorite(guard.resolve(string(payload, "path")).toString());
            case Commands.REMOVE_FAVORITE -> repository.removeFavorite(string(payload, "path"));
            case Commands.GET_JOURNAL -> {
                Object lim = payload.get("limit");
                out.put("records", repository.getJournal(lim instanceof Number n ? n.intValue() : 100));
            }
            case Commands.GET_SEARCH_HISTORY -> out.put("queries", repository.getSearchHistory());
            case Commands.GET_SETTINGS -> out.put("settings", repository.getSettings());
            case Commands.SAVE_SETTINGS -> {
                Object s = payload.get("settings");
                if (s instanceof Map<?, ?> m) {
                    repository.saveSettings((Map<String, Object>) m);
                }
            }
            default -> throw new ShellException(Commands.ERR_UNKNOWN_COMMAND, "Невідома команда: " + command);
        }
        return out;
    }

    private static String string(Map<String, Object> p, String key) throws ShellException {
        Object v = p.get(key);
        if (v instanceof String s && !s.isBlank()) {
            return s;
        }
        throw new ShellException(Commands.ERR_INVALID, "Не вказано параметр «" + key + "»");
    }
}
