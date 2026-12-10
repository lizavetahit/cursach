package ua.kpi.shell.server.infrastructure;

import java.util.List;
import java.util.Map;

/** Сховище службових даних сервера: журнал операцій, обрані каталоги, історія пошуку, налаштування. */
public interface ShellRepository {
    void addJournalRecord(Map<String, Object> record);

    List<Map<String, Object>> getJournal(int limit);

    List<String> getFavorites();

    void addFavorite(String path);

    void removeFavorite(String path);

    void addSearchQuery(String query);

    List<String> getSearchHistory();

    Map<String, Object> getSettings();

    void saveSettings(Map<String, Object> settings);
}
