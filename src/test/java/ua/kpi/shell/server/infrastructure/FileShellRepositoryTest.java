package ua.kpi.shell.server.infrastructure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FileShellRepositoryTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private ShellRepository repo(Path dir) {
        return new FileShellRepository(dir);
    }

    @Test
    public void favoritesAreAddedWithoutDuplicatesAndRemoved() throws Exception {
        ShellRepository r = repo(tmp.newFolder().toPath());
        r.addFavorite("C:\\Docs");
        r.addFavorite("D:\\Work");
        r.addFavorite("C:\\Docs");
        assertEquals(List.of("C:\\Docs", "D:\\Work"), r.getFavorites());
        r.removeFavorite("C:\\Docs");
        assertEquals(List.of("D:\\Work"), r.getFavorites());
        r.removeFavorite("not-there");
        assertEquals(1, r.getFavorites().size());
    }

    @Test
    public void dataSurvivesRecreationOfRepository() throws Exception {
        Path dir = tmp.newFolder().toPath();
        ShellRepository a = repo(dir);
        a.addFavorite("/home/u");
        a.addSearchQuery("ext = txt");
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("showHidden", true);
        a.saveSettings(settings);
        ShellRepository b = repo(dir);
        assertEquals(List.of("/home/u"), b.getFavorites());
        assertEquals(List.of("ext = txt"), b.getSearchHistory());
        assertEquals(Boolean.TRUE, b.getSettings().get("showHidden"));
    }

    @Test
    public void searchHistoryKeepsMostRecentFirstWithoutDuplicates() throws Exception {
        ShellRepository r = repo(tmp.newFolder().toPath());
        r.addSearchQuery("a");
        r.addSearchQuery("b");
        r.addSearchQuery("a");
        List<String> h = r.getSearchHistory();
        assertEquals(2, h.size());
        assertEquals("a", h.get(0));
    }

    @Test
    public void searchHistoryIsLimited() throws Exception {
        ShellRepository r = repo(tmp.newFolder().toPath());
        for (int i = 0; i < 100; i++) {
            r.addSearchQuery("q" + i);
        }
        assertTrue(r.getSearchHistory().size() <= 50);
        assertEquals("q99", r.getSearchHistory().get(0));
    }

    @Test
    public void journalReturnsLimitedNumberOfLatestRecords() throws Exception {
        ShellRepository r = repo(tmp.newFolder().toPath());
        for (int i = 0; i < 10; i++) {
            Map<String, Object> rec = new LinkedHashMap<>();
            rec.put("operation", "Copy");
            rec.put("n", (long) i);
            r.addJournalRecord(rec);
        }
        List<Map<String, Object>> last = r.getJournal(3);
        assertEquals(3, last.size());
        long max = 0;
        for (Map<String, Object> m : last) {
            max = Math.max(max, ((Number) m.get("n")).longValue());
        }
        assertEquals(9, max);
    }

    @Test
    public void journalIsWrittenAsJsonLines() throws Exception {
        Path dir = tmp.newFolder().toPath();
        ShellRepository r = repo(dir);
        r.addJournalRecord(Map.of("operation", "Delete"));
        r.addJournalRecord(Map.of("operation", "Move"));
        List<String> lines = Files.readAllLines(dir.resolve("journal.jsonl"));
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).startsWith("{") && lines.get(0).endsWith("}"));
    }

    @Test
    public void emptyRepositoryReturnsEmptyCollections() throws Exception {
        ShellRepository r = repo(tmp.newFolder().toPath());
        assertTrue(r.getFavorites().isEmpty());
        assertTrue(r.getSearchHistory().isEmpty());
        assertTrue(r.getJournal(10).isEmpty());
        assertTrue(r.getSettings().isEmpty());
    }

    @Test
    public void corruptedSettingsFileDoesNotBreakRepository() throws Exception {
        Path dir = tmp.newFolder().toPath();
        Files.writeString(dir.resolve("settings.json"), "{ broken");
        ShellRepository r = repo(dir);
        assertTrue(r.getSettings().isEmpty());
    }
}
