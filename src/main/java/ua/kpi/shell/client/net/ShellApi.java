package ua.kpi.shell.client.net;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import ua.kpi.shell.common.DriveInfo;

/**
 * Прикладний інтерфейс клієнта до сервера оболонки. Усі методи асинхронні; помилки сервера
 * повертаються як {@link ua.kpi.shell.common.ShellException} у виняткових результатах.
 */
public interface ShellApi {
    CompletableFuture<List<DriveInfo>> listDrives();

    CompletableFuture<DirectoryListing> listDirectory(String path);

    CompletableFuture<Void> makeDirectory(String path);

    RunningOperation copy(List<String> sources, String target, String policy, OperationListener listener);

    RunningOperation move(List<String> sources, String target, String policy, String newName, OperationListener listener);

    RunningOperation delete(List<String> paths, OperationListener listener);

    RunningOperation search(String root, String query, OperationListener listener);

    CompletableFuture<Void> cancel(long operationId);

    CompletableFuture<List<String>> favorites();

    CompletableFuture<Void> addFavorite(String path);

    CompletableFuture<Void> removeFavorite(String path);

    CompletableFuture<List<Map<String, Object>>> journal(int limit);

    CompletableFuture<List<String>> searchHistory();

    CompletableFuture<Map<String, Object>> settings();

    CompletableFuture<Void> saveSettings(Map<String, Object> settings);
}
