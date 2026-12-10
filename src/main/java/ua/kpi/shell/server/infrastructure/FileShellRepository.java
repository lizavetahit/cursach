package ua.kpi.shell.server.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.kpi.shell.common.Json;

/**
 * Реалізація сховища у вигляді JSON-файлів у каталозі даних:
 * journal.jsonl (дописування), favorites.json, search-history.json, settings.json.
 */
public final class FileShellRepository implements ShellRepository {
    private static final int MAX_HISTORY = 50;
    private final Path dir;

    public FileShellRepository(Path dataDir) {
        this.dir = dataDir;
        try {
            Files.createDirectories(dataDir);
        } catch (IOException e) {
            throw new IllegalStateException("Не вдалося створити каталог даних " + dataDir + ": " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized void addJournalRecord(Map<String, Object> record) {
        try {
            Files.writeString(dir.resolve("journal.jsonl"), Json.write(record) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // помилка журналювання не повинна переривати файлову операцію
        }
    }

    @Override
    public synchronized List<Map<String, Object>> getJournal(int limit) {
        List<Map<String, Object>> result = new ArrayList<>();
        Path f = dir.resolve("journal.jsonl");
        if (!Files.exists(f)) {
            return result;
        }
        try {
            List<String> lines = Files.readAllLines(f, StandardCharsets.UTF_8);
            for (int i = Math.max(0, lines.size() - limit); i < lines.size(); i++) {
                if (!lines.get(i).isBlank()) {
                    try {
                        result.add(Json.parseObject(lines.get(i)));
                    } catch (RuntimeException ignored) {
                        // пошкоджений рядок пропускаємо
                    }
                }
            }
        } catch (IOException e) {
            // повертаємо те, що встигли прочитати
        }
        return result;
    }

    @Override
    public synchronized List<String> getFavorites() {
        return readList("favorites.json");
    }

    @Override
    public synchronized void addFavorite(String path) {
        List<String> l = readList("favorites.json");
        if (!l.contains(path)) {
            l.add(path);
            writeJson("favorites.json", l);
        }
    }

    @Override
    public synchronized void removeFavorite(String path) {
        List<String> l = readList("favorites.json");
        if (l.remove(path)) {
            writeJson("favorites.json", l);
        }
    }

    @Override
    public synchronized void addSearchQuery(String query) {
        List<String> l = readList("search-history.json");
        l.remove(query);
        l.add(0, query);
        while (l.size() > MAX_HISTORY) {
            l.remove(l.size() - 1);
        }
        writeJson("search-history.json", l);
    }

    @Override
    public synchronized List<String> getSearchHistory() {
        return readList("search-history.json");
    }

    @Override
    @SuppressWarnings("unchecked")
    public synchronized Map<String, Object> getSettings() {
        Path f = dir.resolve("settings.json");
        try {
            if (Files.exists(f)) {
                return Json.parseObject(Files.readString(f, StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            // пошкоджений файл налаштувань ігноруємо
        }
        return new LinkedHashMap<>();
    }

    @Override
    public synchronized void saveSettings(Map<String, Object> settings) {
        writeJson("settings.json", settings);
    }

    @SuppressWarnings("unchecked")
    private List<String> readList(String name) {
        Path f = dir.resolve(name);
        List<String> result = new ArrayList<>();
        try {
            if (Files.exists(f)) {
                Object v = Json.parse(Files.readString(f, StandardCharsets.UTF_8));
                if (v instanceof List<?> l) {
                    for (Object o : l) {
                        result.add(String.valueOf(o));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // пошкоджений файл вважаємо порожнім
        }
        return result;
    }

    /** Запис через тимчасовий файл, щоб не залишити пошкодженого файлу у разі збою. */
    private void writeJson(String name, Object value) {
        Path f = dir.resolve(name);
        Path tmp = dir.resolve(name + ".tmp");
        try {
            Files.writeString(tmp, Json.write(value), StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // запис службових даних не критичний
        }
    }
}
