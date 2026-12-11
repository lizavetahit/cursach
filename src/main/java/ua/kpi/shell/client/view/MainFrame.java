package ua.kpi.shell.client.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import ua.kpi.shell.client.controller.MainController;
import ua.kpi.shell.client.controller.UserInterface;
import ua.kpi.shell.client.net.ShellApi;
import ua.kpi.shell.common.EntryInfo;

/** Головне вікно: дві панелі, меню, панель кнопок дій; реалізує діалоги для контролера. */
public final class MainFrame extends JFrame implements UserInterface {
    static {
        javax.swing.UIManager.put("OptionPane.okButtonText", "Гаразд");
        javax.swing.UIManager.put("OptionPane.cancelButtonText", "Скасувати");
        javax.swing.UIManager.put("OptionPane.yesButtonText", "Так");
        javax.swing.UIManager.put("OptionPane.noButtonText", "Ні");
        javax.swing.UIManager.put("OptionPane.titleText", "Повідомлення");
    }

    private final MainController controller;
    private final PanelView[] views = new PanelView[2];

    public MainFrame(ShellApi api, String modeDescription) {
        super("Shell — файловий менеджер");
        controller = new MainController(api, SwingUtilities::invokeLater, this);
        views[0] = new PanelView(0, controller.panel(0), this::activate);
        views[1] = new PanelView(1, controller.panel(1), this::activate);
        views[0].setDrivesAction(() -> controller.switchDrive(0));
        views[1].setDrivesAction(() -> controller.switchDrive(1));
        views[0].setContextMenu(buildPopup());
        views[1].setContextMenu(buildPopup());
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, views[0], views[1]);
        split.setResizeWeight(0.5);
        split.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        getContentPane().setBackground(Color.WHITE);
        getContentPane().add(split, BorderLayout.CENTER);
        getContentPane().add(buildKeyBar(modeDescription), BorderLayout.SOUTH);
        setJMenuBar(buildMenu());
        bindKeys();
        setSize(1200, 650);
        setMinimumSize(new Dimension(800, 420));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exit();
            }
        });
        split.setDividerLocation(600);
        activate(0);
    }

    /** Запускає завантаження стану панелей. */
    public void start() {
        controller.start();
        views[0].table().requestFocusInWindow();
    }

    private void exit() {
        controller.saveSettings();
        dispose();
        System.exit(0);
    }

    private void activate(int i) {
        controller.setActive(i);
        views[0].setActiveLook(i == 0);
        views[1].setActiveLook(i == 1);
    }

    private PanelView activeView() {
        return views[controller.activeIndex()];
    }

    private void focusActive() {
        activeView().table().requestFocusInWindow();
    }

    // ---- меню та клавіші ----

    private JMenuBar buildMenu() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("Файл");
        file.add(item("Копіювати", () -> controller.copy(activeView().current())));
        file.add(item("Перемістити", () -> controller.move(activeView().current())));
        file.add(item("Перейменувати", () -> controller.rename(activeView().current())));
        file.add(item("Новий каталог", controller::makeDirectory));
        file.add(item("Видалити", () -> controller.delete(activeView().current())));
        file.addSeparator();
        file.add(item("Вихід", this::exit));
        JMenu nav = new JMenu("Навігація");
        nav.add(item("Диск у лівій панелі", () -> controller.switchDrive(0)));
        nav.add(item("Диск у правій панелі", () -> controller.switchDrive(1)));
        nav.add(item("Назад", () -> controller.active().goBack()));
        nav.add(item("Вперед", () -> controller.active().goForward()));
        nav.add(item("На рівень вище", () -> controller.active().goUp()));
        nav.add(item("Перейти до шляху", controller::goToPath));
        nav.add(item("Пошук", controller::search));
        nav.add(item("Оновити", () -> controller.active().refresh()));
        nav.add(item("Дзеркалити панель", controller::mirrorPanel));
        JMenu fav = new JMenu("Обране");
        fav.add(item("Відкрити обране", controller::favorites));
        fav.add(item("Додати поточний каталог", controller::addFavorite));
        fav.add(item("Видалити з обраного", controller::removeFavorite));
        JMenu view = new JMenu("Вигляд");
        view.add(item("Приховані файли", () -> controller.active().toggleHidden()));
        view.add(item("Вибрати все", () -> activeView().selectAll()));
        view.add(item("Журнал операцій", controller::journal));
        JMenu help = new JMenu("Довідка");
        help.add(item("Про програму", () -> info("Про програму",
                "Shell — двопанельний файловий менеджер\nТехнології розроблення програмного забезпечення, варіант 18")));
        bar.add(file);
        bar.add(nav);
        bar.add(fav);
        bar.add(view);
        bar.add(help);
        return bar;
    }

    private javax.swing.JPopupMenu buildPopup() {
        javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
        m.add(item("Відкрити", () -> {
            EntryInfo e = activeView().current();
            if (e != null) {
                controller.active().open(e);
            }
        }));
        m.addSeparator();
        m.add(item("Копіювати у іншу панель", () -> controller.copy(activeView().current())));
        m.add(item("Перемістити у іншу панель", () -> controller.move(activeView().current())));
        m.add(item("Перейменувати", () -> controller.rename(activeView().current())));
        m.add(item("Видалити", () -> controller.delete(activeView().current())));
        m.addSeparator();
        m.add(item("Новий каталог", controller::makeDirectory));
        m.add(item("Додати каталог до обраного", controller::addFavorite));
        m.addSeparator();
        m.add(item("Вибрати все", () -> activeView().selectAll()));
        m.add(item("Оновити", () -> controller.active().refresh()));
        return m;
    }

    private JMenuItem item(String text, Runnable r) {
        int tab = text.indexOf('\t');
        JMenuItem mi = new JMenuItem(tab < 0 ? text : text.substring(0, tab));
        mi.addActionListener(e -> {
            r.run();
            focusActive();
        });
        return mi;
    }

    private void bindKeys() {
        JComponent root = getRootPane();
        bind(root, KeyEvent.VK_F5, 0, () -> controller.copy(activeView().current()));
        bind(root, KeyEvent.VK_F6, 0, () -> controller.move(activeView().current()));
        bind(root, KeyEvent.VK_F6, KeyEvent.SHIFT_DOWN_MASK, () -> controller.rename(activeView().current()));
        bind(root, KeyEvent.VK_G, KeyEvent.CTRL_DOWN_MASK, controller::goToPath);
        bind(root, KeyEvent.VK_LEFT, KeyEvent.ALT_DOWN_MASK, () -> controller.active().goBack());
        bind(root, KeyEvent.VK_RIGHT, KeyEvent.ALT_DOWN_MASK, () -> controller.active().goForward());
        bind(root, KeyEvent.VK_F7, 0, controller::makeDirectory);
        bind(root, KeyEvent.VK_F8, 0, () -> controller.delete(activeView().current()));
        bind(root, KeyEvent.VK_DELETE, 0, () -> controller.delete(activeView().current()));
        bind(root, KeyEvent.VK_F1, KeyEvent.ALT_DOWN_MASK, () -> controller.switchDrive(0));
        bind(root, KeyEvent.VK_F2, KeyEvent.ALT_DOWN_MASK, () -> controller.switchDrive(1));
        bind(root, KeyEvent.VK_F7, KeyEvent.ALT_DOWN_MASK, controller::search);
        bind(root, KeyEvent.VK_R, KeyEvent.CTRL_DOWN_MASK, () -> controller.active().refresh());
        bind(root, KeyEvent.VK_H, KeyEvent.CTRL_DOWN_MASK, () -> controller.active().toggleHidden());
        bind(root, KeyEvent.VK_M, KeyEvent.CTRL_DOWN_MASK, controller::mirrorPanel);
        bind(root, KeyEvent.VK_B, KeyEvent.CTRL_DOWN_MASK, controller::favorites);
        bind(root, KeyEvent.VK_D, KeyEvent.CTRL_DOWN_MASK, controller::addFavorite);
        bind(root, KeyEvent.VK_J, KeyEvent.CTRL_DOWN_MASK, controller::journal);
        bind(root, KeyEvent.VK_TAB, 0, () -> {
            activate(1 - controller.activeIndex());
            focusActive();
        });
    }

    private void bind(JComponent c, int key, int mods, Runnable r) {
        String name = "cmd-" + key + "-" + mods;
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, mods), name);
        c.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                r.run();
            }
        });
    }

    private JPanel buildKeyBar(String mode) {
        JPanel p = new JPanel(new BorderLayout());
        JPanel keys = new JPanel(new GridLayout(1, 0, 3, 0));
        keys.setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
        String[] names = {"Копіювати", "Перемістити", "Перейменувати", "Новий каталог", "Видалити", "Пошук", "Обране", "Журнал"};
        String[] tips = {"Копіювати вибране в іншу панель", "Перемістити вибране в іншу панель", "Перейменувати вибраний елемент",
                "Створити каталог у поточному", "Видалити вибране", "Знайти файли за запитом", "Список обраних каталогів", "Журнал виконаних операцій"};
        Runnable[] actions = {() -> controller.copy(activeView().current()), () -> controller.move(activeView().current()),
                () -> controller.rename(activeView().current()), controller::makeDirectory,
                () -> controller.delete(activeView().current()), controller::search, controller::favorites, controller::journal};
        for (int i = 0; i < names.length; i++) {
            JButton b = new JButton(names[i]);
            b.setToolTipText(tips[i]);
            b.setFocusable(false);
            b.setFont(b.getFont().deriveFont(Font.PLAIN, 12f));
            b.setMargin(new java.awt.Insets(4, 2, 4, 2));
            Runnable r = actions[i];
            b.addActionListener(e -> {
                r.run();
                focusActive();
            });
            keys.add(b);
        }
        JPanel st = new JPanel(new BorderLayout());
        st.setBorder(BorderFactory.createEmptyBorder(0, 8, 3, 8));
        javax.swing.JLabel l = new javax.swing.JLabel(mode);
        l.setFont(l.getFont().deriveFont(Font.PLAIN, 12f));
        st.add(l, BorderLayout.WEST);
        p.add(keys, BorderLayout.CENTER);
        p.add(st, BorderLayout.SOUTH);
        return p;
    }

    // ---- UserInterface ----

    @Override
    public void error(String message) {
        JOptionPane.showMessageDialog(this, message, "Помилка", JOptionPane.ERROR_MESSAGE);
        focusActive();
    }

    @Override
    public void info(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
        focusActive();
    }

    @Override
    public boolean confirm(String title, String message) {
        int r = JOptionPane.showConfirmDialog(this, message, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE);
        focusActive();
        return r == JOptionPane.OK_OPTION;
    }

    @Override
    public String prompt(String title, String label, String initial) {
        Object r = JOptionPane.showInputDialog(this, label, title, JOptionPane.QUESTION_MESSAGE, null, null, initial);
        focusActive();
        return r == null ? null : r.toString();
    }

    @Override
    public String chooseConflictPolicy(String message) {
        String[] options = {"Перезаписати", "Пропустити", "Перейменувати", "Скасувати"};
        int r = JOptionPane.showOptionDialog(this, message + "\nЩо робити з такими елементами?", "Конфлікт імен",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1]);
        focusActive();
        return switch (r) {
            case 0 -> "OVERWRITE";
            case 1 -> "SKIP";
            case 2 -> "RENAME";
            default -> null;
        };
    }

    @Override
    public String chooseFromList(String title, List<String> items) {
        JList<String> list = new JList<>(items.toArray(new String[0]));
        list.setSelectedIndex(0);
        list.setFont(list.getFont().deriveFont(Font.PLAIN, 14f));
        JScrollPane sp = new JScrollPane(list);
        sp.setPreferredSize(new Dimension(520, Math.min(300, 40 + items.size() * 22)));
        int r = JOptionPane.showConfirmDialog(this, sp, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        focusActive();
        return r == JOptionPane.OK_OPTION ? list.getSelectedValue() : null;
    }

    @Override
    public SearchRequest askSearch(String defaultRoot, List<String> history) {
        return new SearchDialog(this, defaultRoot, history).showDialog();
    }

    @Override
    public ProgressHandle openProgress(String title, Runnable onCancel) {
        ProgressDialog d = new ProgressDialog(this, title, onCancel);
        d.setVisible(true);
        return d;
    }

    @Override
    public void showText(String title, String text) {
        JTextArea area = new JTextArea(text, 18, 80);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBackground(Color.WHITE);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), title, JOptionPane.PLAIN_MESSAGE);
        focusActive();
    }
}
