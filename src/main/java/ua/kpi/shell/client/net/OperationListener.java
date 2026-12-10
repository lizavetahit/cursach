package ua.kpi.shell.client.net;

import java.util.List;
import ua.kpi.shell.common.EntryInfo;

/** Отримувач подій тривалої операції; методи викликаються з потоку читання з'єднання. */
public interface OperationListener {
    OperationListener NONE = new OperationListener() {
    };

    default void onProgress(ProgressInfo info) {
    }

    default void onFound(List<EntryInfo> entries) {
    }
}
