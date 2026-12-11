package ua.kpi.shell.client.controller;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Форматування розмірів і дат для відображення. */
public final class SizeFormat {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    private SizeFormat() {
    }

    public static String bytes(long b) {
        if (b < 1024) {
            return b + " Б";
        }
        String[] units = {"КБ", "МБ", "ГБ", "ТБ"};
        double v = b;
        int i = -1;
        do {
            v /= 1024;
            i++;
        } while (v >= 1024 && i < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", v, units[i]);
    }

    public static String date(long millis) {
        return millis <= 0 ? "" : DATE.format(Instant.ofEpochMilli(millis));
    }
}
