package ua.kpi.shell.server.domain.query;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.Test;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.DirectoryNode;
import ua.kpi.shell.server.domain.FileNode;
import ua.kpi.shell.server.domain.FileSystemNode;

public class SearchQueryParserTest {
    private static FileSystemNode file(String name, long size) {
        return new FileNode(Path.of("/data", name), size, 0, false, false, null);
    }

    private static FileSystemNode file(String name, long size, LocalDate date) {
        long ms = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 3_600_000L;
        return new FileNode(Path.of("/data", name), size, ms, false, false, null);
    }

    private static FileSystemNode dir(String name) {
        return new DirectoryNode(Path.of("/data", name), 0, false, false, null);
    }

    private static boolean matches(String query, FileSystemNode node) throws ShellException {
        return SearchQueryParser.parse(query).interpret(node);
    }

    private static int syntaxPosition(String query) {
        try {
            SearchQueryParser.parse(query);
            fail("Очікувалася синтаксична помилка: " + query);
            return -1;
        } catch (ShellException e) {
            assertEquals(Commands.ERR_SYNTAX, e.code());
            return e.position();
        }
    }

    @Test
    public void bareMaskMatchesByName() throws Exception {
        assertTrue(matches("*.txt", file("notes.txt", 1)));
        assertFalse(matches("*.txt", file("notes.doc", 1)));
        assertTrue(matches("rep?rt.docx", file("report.docx", 1)));
    }

    @Test
    public void nameConditionsAreCaseInsensitive() throws Exception {
        assertTrue(matches("name like REP*", file("report.docx", 1)));
        assertTrue(matches("name = Report.DOCX", file("report.docx", 1)));
        assertTrue(matches("name != other", file("report.docx", 1)));
        assertFalse(matches("name != report.docx", file("report.docx", 1)));
    }

    @Test
    public void cyrillicNamesAreMatchedIgnoringCase() throws Exception {
        assertTrue(matches("name like звіт*", file("Звіт_семестр.docx", 1)));
    }

    @Test
    public void extensionCondition() throws Exception {
        assertTrue(matches("ext = txt", file("a.txt", 1)));
        assertFalse(matches("ext = txt", file("a.md", 1)));
        assertTrue(matches("ext != txt", file("a.md", 1)));
    }

    @Test
    public void sizeConditionUnderstandsUnits() throws Exception {
        assertTrue(matches("size > 10KB", file("big.bin", 20 * 1024)));
        assertFalse(matches("size > 10KB", file("small.bin", 5 * 1024)));
        assertTrue(matches("size <= 1MB", file("m.bin", 1024 * 1024)));
        assertTrue(matches("size >= 2GB", file("g.bin", 3L * 1024 * 1024 * 1024)));
        assertTrue(matches("size = 100", file("exact.bin", 100)));
        assertTrue(matches("size < 100B", file("tiny.bin", 99)));
    }

    @Test
    public void typeCondition() throws Exception {
        assertTrue(matches("type = dir", dir("d")));
        assertFalse(matches("type = dir", file("f", 1)));
        assertTrue(matches("type = file", file("f", 1)));
        assertTrue(matches("type != dir", file("f", 1)));
    }

    @Test
    public void andOrNotAndParenthesesFollowPriorities() throws Exception {
        FileSystemNode txtBig = file("a.txt", 5000);
        FileSystemNode txtSmall = file("b.txt", 10);
        FileSystemNode mdBig = file("c.md", 5000);
        assertTrue(matches("ext = txt and size > 1KB", txtBig));
        assertFalse(matches("ext = txt and size > 1KB", txtSmall));
        assertTrue(matches("ext = txt or size > 1KB", mdBig));
        assertTrue(matches("not ext = txt", mdBig));
        assertFalse(matches("not ext = txt", txtBig));
        // AND сильніший за OR: a OR (b AND c)
        assertTrue(matches("ext = md or ext = txt and size < 100", txtSmall));
        assertFalse(matches("ext = md or ext = txt and size < 100", txtBig));
        assertFalse(matches("(ext = md or ext = txt) and size < 100", txtBig));
        assertTrue(matches("(ext = md or ext = txt) and size < 100", txtSmall));
    }

    @Test
    public void emptyQueryIsSyntaxError() {
        assertEquals(0, syntaxPosition(""));
        assertEquals(0, syntaxPosition("   "));
    }

    @Test
    public void errorsReportPositionOfProblem() {
        assertTrue(syntaxPosition("size >") >= 0);
        assertTrue(syntaxPosition("(name = a") >= 0);
        assertTrue(syntaxPosition("type > file") >= 0);
        assertTrue(syntaxPosition("size > abc") >= 0);
        assertTrue(syntaxPosition("modified > 2026-13-45") >= 0);
        assertTrue(syntaxPosition("ext = txt and") >= 0);
        assertTrue(syntaxPosition("unknownfield = 1") >= 0);
        assertTrue(syntaxPosition("ext = a )") >= 0);
    }
}
