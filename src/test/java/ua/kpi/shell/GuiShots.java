package ua.kpi.shell;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import ua.kpi.shell.client.controller.MainController;
import ua.kpi.shell.client.net.ShellClient;
import ua.kpi.shell.client.view.MainFrame;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/** Допоміжний засіб: запускає вікно програми на демонстраційних даних і зберігає знімки екрана. */
public final class GuiShots {
    static Path out;
    static MainFrame frame;
    static MainController ctl;

    static void snap(Window w, String name) throws Exception {
        BufferedImage img = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        if (SwingUtilities.isEventDispatchThread()) { w.paint(g); } else { SwingUtilities.invokeAndWait(() -> w.paint(g)); }
        g.dispose();
        ImageIO.write(img, "png", out.resolve(name + ".png").toFile());
        System.out.println("snap " + name + " " + w.getWidth() + "x" + w.getHeight());
    }

    static void onEdt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static void pause(long ms) throws Exception {
        Thread.sleep(ms);
    }

    /** Чекає на видимий діалог, знімає його й натискає кнопку з потрібним текстом. */
    static void dialogAndClick(String shotName, String button) {
        Thread t = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    Thread.sleep(100);
                    for (Window w : Window.getWindows()) {
                        if (w instanceof JDialog d && d.isVisible()) {
                            Thread.sleep(300);
                            if (shotName != null) {
                                snap(d, shotName);
                            }
                            if (button != null) {
                                SwingUtilities.invokeAndWait(() -> click(d, button));
                            }
                            return;
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        t.setDaemon(true);
        t.start();
    }

    static boolean click(Container c, String text) {
        for (Component k : c.getComponents()) {
            if (k instanceof AbstractButton b && text.equals(b.getText())) {
                b.doClick();
                return true;
            }
            if (k instanceof Container cc && click(cc, text)) {
                return true;
            }
        }
        return false;
    }

    static void file(Path p, int size, String date) throws Exception {
        Files.createDirectories(p.getParent());
        byte[] b = new byte[size];
        new Random(size).nextBytes(b);
        Files.write(p, b);
        Files.setLastModifiedTime(p, FileTime.fromMillis(java.time.LocalDateTime.parse(date)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()));
    }

    public static void main(String[] args) throws Exception {
        out = Path.of(args[0]);
        Files.createDirectories(out);
        Path demo = Path.of("/home/student");
        if (Files.exists(demo)) { try (var w = Files.walk(demo)) { w.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete()); } }
        Path docs = demo.resolve("Документи");
        file(docs.resolve("Звіт_семестр.docx"), 184_320, "2026-11-20T14:05:00");
        file(docs.resolve("Кошторис.xlsx"), 52_480, "2026-11-18T09:30:00");
        file(docs.resolve("Конспект_ТРПЗ.pdf"), 2_411_520, "2026-10-02T18:12:00");
        file(docs.resolve("Реферат.txt"), 8_192, "2026-09-14T11:40:00");
        file(docs.resolve("Архів/Договір_2025.pdf"), 640_000, "2025-12-01T10:00:00");
        file(docs.resolve("Архів/Нотатки.txt"), 3_072, "2025-11-11T16:20:00");
        file(docs.resolve("Архів/Лист.txt"), 1_536, "2025-05-03T08:15:00");
        file(demo.resolve("Проєкти/Shell/README.md"), 2_048, "2026-12-01T12:00:00");
        file(demo.resolve("Проєкти/Shell/notes.txt"), 6_400, "2026-12-03T19:45:00");
        file(demo.resolve("Фото/Відпустка/IMG_0101.jpg"), 3_145_728, "2026-07-12T13:22:00");
        file(demo.resolve("Фото/Відпустка/IMG_0102.jpg"), 2_936_012, "2026-07-12T13:25:00");
        file(demo.resolve("Фото/Відпустка/IMG_0103.jpg"), 3_355_443, "2026-07-12T13:31:00");
        file(demo.resolve("Музика/playlist.m3u"), 1_024, "2026-03-01T20:00:00");
        file(demo.resolve("Завантаження/setup.exe"), 12_582_912, "2026-11-28T15:10:00");
        file(demo.resolve("Завантаження/Реферат.txt"), 8_192, "2026-11-29T10:00:00");
        file(demo.resolve("Завантаження/ТРПЗ_лекція_5.pdf"), 1_894_400, "2026-11-30T09:00:00");
        file(demo.resolve(".config"), 512, "2026-01-10T10:00:00");
        Files.createDirectories(demo.resolve("Резервні копії"));
        Path data = Path.of("/tmp/shell-demo-data");
        Files.createDirectories(data);
        Files.createDirectories(data);
        System.setProperty("user.home", demo.getParent().toString());
        UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());

        String token = "demo-token-1234";
        ShellServer server = new ShellServer(new ServerConfig("127.0.0.1", 0, token, List.of(), data, null, null));
        int port = server.start();
        ShellClient client = ShellClient.connect("127.0.0.1", port, token, false, null, null);
        onEdt(() -> {
            frame = new MainFrame(client, "Локальний режим · сервер 127.0.0.1:" + port);
            frame.setVisible(true);
            frame.start();
        });
        Field f = MainFrame.class.getDeclaredField("controller");
        f.setAccessible(true);
        ctl = (MainController) f.get(frame);
        onEdt(() -> frame.setSize(930, 480));
        pause(1500);
        snap(frame, "01_start_drives");

        onEdt(() -> {
            ctl.panel(0).navigate(demo.toString());
            ctl.panel(1).navigate(demo.resolve("Завантаження").toString());
        });
        pause(1200);
        onEdt(() -> ctl.panel(0).navigate(docs.toString()));
        pause(800);
        onEdt(() -> {
            var entries = ctl.panel(0).visibleEntries();
            for (var e : entries) {
                if (e.name().equals("Реферат.txt") || e.name().equals("Кошторис.xlsx")) {
                    ctl.panel(0).toggleMark(e.path());
                }
            }
        });
        pause(500);
        snap(frame, "02_two_panels");

        // вибір диска
        dialogAndClick("03_drive_dialog", "Скасувати");
        SwingUtilities.invokeLater(() -> ctl.switchDrive(0));
        pause(2500);

        // копіювання з конфліктом імен
        SwingUtilities.invokeLater(() -> {
            ctl.setActive(0);
            ctl.copy(null);
        });
        // підтвердження
        dialogAndClick("04_copy_confirm", "Гаразд");
        pause(2500);
        dialogAndClick("05_conflict_dialog", "Перейменувати");
        pause(2500);
        snap(frame, "06_after_copy");

        // пошук
        dialogAndClick("07_search_dialog", null);
        onEdt(() -> {
            ctl.setActive(0);
            ctl.panel(0).navigate(demo.toString());
        });
        pause(800);
        Thread fill = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    Thread.sleep(100);
                    for (Window w : Window.getWindows()) {
                        if (w instanceof JDialog d && d.isVisible() && "Пошук файлів".equals(d.getTitle())) {
                            Thread.sleep(300);
                            SwingUtilities.invokeAndWait(() -> setQuery(d, "ext = txt AND size > 2KB"));
                            Thread.sleep(300);
                            snap(d, "07_search_dialog");
                            SwingUtilities.invokeAndWait(() -> click(d, "Шукати"));
                            return;
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        fill.setDaemon(true);
        fill.start();
        SwingUtilities.invokeLater(ctl::search);
        pause(3000);
        snap(frame, "08_search_results");

        // журнал
        dialogAndClick("09_journal", "Гаразд");
        SwingUtilities.invokeLater(ctl::journal);
        pause(2500);

        // видалення (підтвердження)
        onEdt(() -> ctl.panel(1).navigate(demo.resolve("Завантаження").toString()));
        pause(800);
        onEdt(() -> {
            ctl.setActive(1);
        });
        dialogAndClick("10_delete_confirm", "Скасувати");
        SwingUtilities.invokeLater(() -> ctl.delete(ctl.panel(1).visibleEntries().get(0)));
        pause(2000);
        System.out.println("done");
        System.exit(0);
    }

    static void setQuery(Container c, String q) {
        for (Component k : c.getComponents()) {
            if (k instanceof javax.swing.JComboBox<?> cb) {
                cb.getEditor().setItem(q);
                return;
            }
            if (k instanceof Container cc) {
                setQuery(cc, q);
            }
        }
    }
}
