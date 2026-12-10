package ua.kpi.shell.common;

/** Прикладна помилка протоколу з машинним кодом і повідомленням для користувача. */
public class ShellException extends Exception {
    private final String code;
    private final int position;

    public ShellException(String code, String message) {
        this(code, message, -1);
    }

    public ShellException(String code, String message, int position) {
        super(message);
        this.code = code;
        this.position = position;
    }

    public String code() {
        return code;
    }

    /** Позиція помилки в запиті пошуку або -1. */
    public int position() {
        return position;
    }
}
