package ua.kpi.shell.client.view;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import ua.kpi.shell.client.controller.UserInterface;

/** Діалог пошуку: каталог, запит і підказка з історії запитів. */
final class SearchDialog extends JDialog {
    private final JTextField root = new JTextField(36);
    private final JComboBox<String> query = new JComboBox<>();
    private UserInterface.SearchRequest result;

    SearchDialog(Window owner, String defaultRoot, List<String> history) {
        super(owner, "Пошук файлів", ModalityType.APPLICATION_MODAL);
        root.setText(defaultRoot);
        query.setEditable(true);
        for (String h : history) {
            query.addItem(h);
        }
        query.setSelectedItem("");
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        c.gridy = 0;
        p.add(new JLabel("Де шукати:"), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        p.add(root, c);
        c.gridx = 0;
        c.gridy = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        p.add(new JLabel("Запит:"), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        p.add(query, c);
        JLabel hint = new JLabel("<html><small>Приклади: <b>*.txt</b> · <b>name LIKE report* AND size &gt; 1MB</b> · "
                + "<b>ext = java OR ext = xml</b> · <b>NOT type = dir AND modified &gt; 2026-01-01</b></small></html>");
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        p.add(hint, c);

        JButton ok = new JButton("Шукати");
        JButton cancel = new JButton("Скасувати");
        ok.addActionListener(e -> {
            Object q = query.getEditor().getItem();
            result = new UserInterface.SearchRequest(root.getText().trim(), q == null ? "" : q.toString().trim());
            dispose();
        });
        cancel.addActionListener(e -> dispose());
        getRootPane().setDefaultButton(ok);
        JPanel b = new JPanel();
        b.add(ok);
        b.add(cancel);
        getContentPane().add(p, BorderLayout.CENTER);
        getContentPane().add(b, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }

    UserInterface.SearchRequest showDialog() {
        setVisible(true);
        return result;
    }
}
