package ua.kpi.shell.client.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SizeFormatTest {
    @Test
    public void bytesBelowKilobyte() {
        assertEquals("0 Б", SizeFormat.bytes(0));
        assertEquals("1023 Б", SizeFormat.bytes(1023));
    }

    @Test
    public void scalesUnits() {
        assertEquals("1.0 КБ", SizeFormat.bytes(1024));
        assertEquals("1.5 КБ", SizeFormat.bytes(1536));
        assertEquals("1.0 МБ", SizeFormat.bytes(1024L * 1024));
        assertEquals("2.0 ГБ", SizeFormat.bytes(2L * 1024 * 1024 * 1024));
        assertEquals("1.0 ТБ", SizeFormat.bytes(1024L * 1024 * 1024 * 1024));
    }

    @Test
    public void hugeValuesStayInTerabytes() {
        assertTrue(SizeFormat.bytes(Long.MAX_VALUE).endsWith("ТБ"));
    }

    @Test
    public void dateEmptyForNonPositive() {
        assertEquals("", SizeFormat.date(0));
        assertEquals("", SizeFormat.date(-5));
    }

    @Test
    public void dateHasExpectedShape() {
        assertTrue(SizeFormat.date(1_700_000_000_000L).matches("\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}"));
    }
}
