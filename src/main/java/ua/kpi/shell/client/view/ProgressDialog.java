package ua.kpi.shell.client.view;

import java.awt.BorderLayout;
import java.awt.Window;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import ua.kpi.shell.client.controller.SizeFormat;
import ua.kpi.shell.client.controller.UserInterface;
import ua.kpi.shell.client.net.ProgressInfo;

/** Немодальне вікно прогресу з кнопкою «Скасувати». */
final class ProgressDialog extends JDialog implements UserInterface.ProgressHandle {
    private final JLabel current = new JLabel(" ");
    private final JLabel counts = new JLabel(" ");
    private final JProgressBar bar = new JProgressBar(0, 1000);

    ProgressDialog(Window owner, String title, Runnable onCancel) {
        super(owner, title, ModalityType.MODELESS);
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        JPanel top = new JPanel(new BorderLayout(0, 4));
        top.add(current, BorderLayout.NORTH);
        top.add(bar, BorderLayout.CENTER);
        top.add(counts, BorderLayout.SOUTH);
        bar.setIndeterminate(true);
        JButton cancel = new JButton("Скасувати");
        cancel.addActionListener(e -> {
            cancel.setEnabled(false);
            cancel.setText("Скасовується…");
            onCancel.run();
        });
        JPanel bottom = new JPanel();
        bottom.add(cancel);
        p.add(top, BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        setContentPane(p);
        getRootPane().registerKeyboardAction(e -> cancel.doClick(), javax.swing.KeyStroke.getKeyStroke("ESCAPE"),
                javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(520, 170);
        setLocationRelativeTo(owner);
    }

    @Override
    public void update(ProgressInfo i) {
        double f = i.fraction();
        if (f < 0) {
            bar.setIndeterminate(true);
        } else {
            bar.setIndeterminate(false);
            bar.setValue((int) Math.round(f * 1000));
        }
        String c = i.current() == null ? " " : i.current();
        current.setText(c.length() > 70 ? "…" + c.substring(c.length() - 69) : c);
        StringBuilder sb = new StringBuilder();
        if (i.itemsTotal() > 0) {
            sb.append("Файлів: ").append(i.itemsDone()).append(" з ").append(i.itemsTotal());
        } else if (i.itemsDone() > 0) {
            sb.append("Переглянуто: ").append(i.itemsDone());
        }
        if (i.total() > 0) {
            sb.append("   ").append(SizeFormat.bytes(i.done())).append(" з ").append(SizeFormat.bytes(i.total()));
        }
        counts.setText(sb.length() == 0 ? " " : sb.toString());
    }

    @Override
    public void close() {
        dispose();
    }
}
