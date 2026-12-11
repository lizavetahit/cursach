package ua.kpi.shell.client.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import ua.kpi.shell.client.controller.SizeFormat;
import ua.kpi.shell.client.model.PanelModel;
import ua.kpi.shell.client.model.PanelSettings;
import ua.kpi.shell.common.EntryInfo;

/** Представлення однієї панелі: заголовок зі шляхом, таблиця елементів, рядок стану. */
final class PanelView extends JPanel implements PanelModel.Listener {
    private static final Color ACTIVE = new Color(0x1F5FBF);
    private static final Color INACTIVE = new Color(0x8A8A8A);
    private static final Color MARK = new Color(0xB00020);

    private final PanelModel model;
    private final EntryTableModel tableModel;
    private final JTable table = new JTable();
    private final JLabel title = new JLabel(" ");
    private final JLabel status = new JLabel(" ");
    private final IntConsumer onActivate;
    private final int index;
    private boolean updating;
    private Runnable drivesAction = () -> { };
    private javax.swing.JPopupMenu popup;

    private JButton navButton(String text, String tip, Runnable action) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(0, 6, 0, 6));
        b.addActionListener(e -> {
            onActivate.accept(index);
            action.run();
            table.requestFocusInWindow();
        });
        return b;
    }

    PanelView(int index, PanelModel model, IntConsumer onActivate) {
        super(new BorderLayout(0, 2));
        this.index = index;
        this.model = model;
        this.onActivate = onActivate;
        this.tableModel = new EntryTableModel(model);
        model.addListener(this);

        title.setOpaque(true);
        title.setForeground(Color.WHITE);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        title.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        status.setFont(status.getFont().deriveFont(Font.PLAIN, 13f));
        status.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        table.setModel(tableModel);
        table.setBackground(Color.WHITE);
        table.setForeground(Color.BLACK);
        table.setFont(table.getFont().deriveFont(Font.PLAIN, 14f));
        table.setRowHeight(22);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setSelectionBackground(new Color(0xCFE2FA));
        table.setSelectionForeground(Color.BLACK);
        table.getColumnModel().getColumn(0).setPreferredWidth(175);
        table.getColumnModel().getColumn(1).setPreferredWidth(70);
        table.getColumnModel().getColumn(2).setPreferredWidth(100);
        table.getColumnModel().getColumn(3).setPreferredWidth(155);
        table.getColumnModel().getColumn(4).setPreferredWidth(75);
        table.setDefaultRenderer(Object.class, new Renderer());
        table.getSelectionModel().addListSelectionListener(ev -> {
            if (ev.getValueIsAdjusting() || updating) {
                return;
            }
            syncMarks();
            showStatus();
        });
        JTableHeader h = table.getTableHeader();
        h.setReorderingAllowed(false);
        h.setFont(h.getFont().deriveFont(Font.BOLD, 13f));
        h.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int c = table.columnAtPoint(e.getPoint());
                PanelSettings.SortColumn[] cols = {PanelSettings.SortColumn.NAME, PanelSettings.SortColumn.EXT,
                        PanelSettings.SortColumn.SIZE, PanelSettings.SortColumn.DATE};
                if (c >= 0 && c < cols.length) {
                    model.sortBy(cols[c]);
                }
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                onActivate.accept(index);
                showPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                showPopup(e);
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openCurrent();
                }
            }
        });
        table.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                onActivate.accept(index);
            }
        });
        table.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_ENTER -> {
                        openCurrent();
                        e.consume();
                    }
                    case KeyEvent.VK_BACK_SPACE -> model.goUp();
                    default -> { }
                }
            }
        });
        // Enter у JTable за замовчуванням переходить до наступного рядка – вимикаємо
        table.getInputMap(WHEN_FOCUSED).put(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "none");

        JScrollPane sp = new JScrollPane(table);
        sp.getViewport().setBackground(Color.WHITE);
        JPanel head = new JPanel(new BorderLayout(2, 0));
        JPanel buttons = new JPanel(new java.awt.GridLayout(1, 3, 2, 0));
        buttons.add(navButton("\u25C0", "Назад", model::goBack));
        buttons.add(navButton("\u25B6", "Вперед", model::goForward));
        buttons.add(navButton("\u25B2", "На рівень вище", model::goUp));
        JButton drives = navButton("Диски", "Вибрати диск для цієї панелі", () -> drivesAction.run());
        drives.setMargin(new java.awt.Insets(0, 8, 0, 8));
        JPanel left = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        left.setOpaque(false);
        left.add(buttons);
        left.add(drives);
        head.add(left, BorderLayout.WEST);
        head.add(title, BorderLayout.CENTER);
        add(head, BorderLayout.NORTH);
        add(sp, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setActiveLook(false);
        panelChanged(model);
    }

    void setDrivesAction(Runnable r) {
        this.drivesAction = r;
    }

    void setContextMenu(javax.swing.JPopupMenu menu) {
        this.popup = menu;
    }

    /** Вибрані користувачем елементи (мишею або клавіатурою). */
    EntryInfo current() {
        return tableModel.entryAt(table.getSelectedRow());
    }

    JTable table() {
        return table;
    }

    private void showPopup(MouseEvent e) {
        if (!e.isPopupTrigger() || popup == null) {
            return;
        }
        int row = table.rowAtPoint(e.getPoint());
        if (row >= 0 && !table.isRowSelected(row)) {
            table.setRowSelectionInterval(row, row);
        }
        popup.show(table, e.getX(), e.getY());
    }

    void selectAll() {
        table.requestFocusInWindow();
        table.selectAll();
    }

    private void openCurrent() {
        EntryInfo e = current();
        if (e != null) {
            model.open(e);
        }
    }

    void setActiveLook(boolean active) {
        title.setBackground(active ? ACTIVE : INACTIVE);
    }

    @Override
    public void panelChanged(PanelModel m) {
        String prev = null;
        EntryInfo cur = current();
        if (cur != null) {
            prev = cur.path();
        }
        updating = true;
        tableModel.reload();
        title.setText(m.state().title());
        int sel = 0;
        if (prev != null) {
            for (int i = 0; i < tableModel.getRowCount(); i++) {
                if (tableModel.entryAt(i).path().equals(prev)) {
                    sel = i;
                    break;
                }
            }
        }
        if (tableModel.getRowCount() > 0) {
            table.setRowSelectionInterval(sel, sel);
        }
        updating = false;
        syncMarks();
        showStatus();
    }

    private void syncMarks() {
        java.util.List<String> sel = new java.util.ArrayList<>();
        for (int r : table.getSelectedRows()) {
            EntryInfo en = tableModel.entryAt(r);
            if (en != null) {
                sel.add(en.path());
            }
        }
        model.setMarked(sel);
    }

    private void showStatus() {
        PanelModel m = model;
        long marked = table.getSelectedRowCount();
        long size = 0;
        for (int i = 0; i < tableModel.getRowCount(); i++) {
            if (table.isRowSelected(i)) {
                size += tableModel.entryAt(i).size();
            }
        }
        status.setText(tableModel.getRowCount() + " елементів"
                + (marked > 1 ? "  |  вибрано: " + marked + " (" + SizeFormat.bytes(size) + ")" : ""));
    }

    private final class Renderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, sel, false, row, col);
            setHorizontalAlignment(col == 2 ? SwingConstants.RIGHT : SwingConstants.LEFT);
            EntryInfo e = tableModel.entryAt(row);
            boolean marked = false;
            Color fg = Color.BLACK;
            if (marked) {
                fg = MARK;
            } else if (e != null && e.hidden()) {
                fg = new Color(0x707070);
            } else if (e != null && e.directory()) {
                fg = new Color(0x0B3D91);
            }
            setForeground(fg);
            int style = marked || (e != null && e.directory()) ? Font.BOLD : Font.PLAIN;
            if (e != null && e.readOnly()) {
                style |= Font.ITALIC;
            }
            setFont(t.getFont().deriveFont(style));
            return this;
        }
    }

    int index() {
        return index;
    }
}
