package ua.kpi.shell.client.model;

import java.util.List;
import ua.kpi.shell.common.EntryInfo;

/**
 * Стан панелі (шаблон State). Від стану залежить, що показує панель і що означають дії
 * «відкрити елемент» та «на рівень вгору»; панель не містить розгалужень за режимом.
 */
public interface PanelState {

    /** Заголовок панелі (поточний шлях, «Диски» або опис пошуку). */
    String title();

    /** Елементи, які показує панель (без сортування). */
    List<EntryInfo> entries();

    /** Каталог, у якому виконуються операції (створення, куди копіювати); null, якщо його немає. */
    String workingDirectory();

    /** Дія Enter / подвійного клацання на елементі. */
    void open(EntryInfo entry, PanelModel panel);

    /** Дія Backspace. */
    void goUp(PanelModel panel);

    /** Чи можна в цьому стані створювати каталоги та вставляти файли. */
    default boolean writable() {
        return workingDirectory() != null;
    }
}
