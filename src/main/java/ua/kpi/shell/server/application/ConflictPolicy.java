package ua.kpi.shell.server.application;

import java.util.Locale;

/** Політика вирішення конфлікту імен, коли в цілі вже є об'єкт з таким самим іменем. */
public enum ConflictPolicy {
    OVERWRITE, SKIP, RENAME;

    public static ConflictPolicy parse(Object value) {
        if (value instanceof String s) {
            try {
                return valueOf(s.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return RENAME;
            }
        }
        return RENAME;
    }
}
