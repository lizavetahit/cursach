package ua.kpi.shell.client.controller;

import java.util.List;
import ua.kpi.shell.client.net.ProgressInfo;

/** Діалоги, які контролер просить показати в представленні (відокремлює контролер від Swing). */
public interface UserInterface {

    /** Вікно прогресу тривалої операції. */
    interface ProgressHandle {
        void update(ProgressInfo info);

        void close();
    }

    record SearchRequest(String root, String query) {
    }

    void error(String message);

    void info(String title, String message);

    boolean confirm(String title, String message);

    /** Запитує рядок; null, якщо користувач скасував. */
    String prompt(String title, String label, String initial);

    /** Запитує політику конфліктів імен: OVERWRITE, SKIP, RENAME або null (скасування). */
    String chooseConflictPolicy(String message);

    String chooseFromList(String title, List<String> items);

    SearchRequest askSearch(String defaultRoot, List<String> history);

    ProgressHandle openProgress(String title, Runnable onCancel);

    void showText(String title, String text);
}
