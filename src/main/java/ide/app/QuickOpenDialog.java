package ide.app;

import ide.workspace.FileIndex;
import ide.workspace.FuzzyMatcher;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** ⌘P: type part of a file name, Enter opens it (WSP-2). */
final class QuickOpenDialog extends JDialog {
  private final JTextField query = new JTextField();
  private final DefaultListModel<String> model = new DefaultListModel<>();
  private final JList<String> list = new JList<>(model);
  private final FileIndex index;
  private final Consumer<String> open;

  QuickOpenDialog(Frame owner, FileIndex index, Consumer<String> open) {
    super(owner, "Quick Open", true);
    this.index = index;
    this.open = open;
    ide.editor.Theme.field(query);
    query.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, ide.editor.Theme.BORDER), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    list.setBackground(ide.editor.Theme.BACKGROUND);
    list.setForeground(ide.editor.Theme.FOREGROUND);
    list.setSelectionBackground(ide.editor.Theme.TREE_SELECTION);
    list.setSelectionForeground(ide.editor.Theme.FOREGROUND);
    list.setFixedCellHeight(26);
    getContentPane().setBackground(ide.editor.Theme.BACKGROUND);
    query.setFont(query.getFont().deriveFont(15f));
    list.setFocusable(false);
    list.setFont(list.getFont().deriveFont(13f));
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            if (e.getClickCount() == 2) choose();
          }
        });
    JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(null);
    getContentPane().add(query, BorderLayout.NORTH);
    getContentPane().add(scroll, BorderLayout.CENTER);
    query.getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                refresh();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                refresh();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}
            });
    key(KeyEvent.VK_DOWN, "down", () -> move(1));
    key(KeyEvent.VK_UP, "up", () -> move(-1));
    key(KeyEvent.VK_ENTER, "open", this::choose);
    key(KeyEvent.VK_ESCAPE, "close", this::dispose);
    setPreferredSize(new Dimension(640, 420));
    pack();
    setLocationRelativeTo(owner);
    refresh();
  }

  private void key(int code, String name, Runnable r) {
    query.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(code, 0), name);
    query.getActionMap()
        .put(
            name,
            new AbstractAction() {
              @Override
              public void actionPerformed(ActionEvent e) {
                r.run();
              }
            });
  }

  private void refresh() {
    model.clear();
    for (FuzzyMatcher.Match m : FuzzyMatcher.rank(query.getText().strip(), index.relativePaths(), 60)) {
      model.addElement(m.path());
    }
    if (!model.isEmpty()) list.setSelectedIndex(0);
  }

  private void move(int d) {
    if (model.isEmpty()) return;
    int i = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + d));
    list.setSelectedIndex(i);
    list.ensureIndexIsVisible(i);
  }

  private void choose() {
    String sel = list.getSelectedValue();
    dispose();
    if (sel != null) open.accept(sel);
  }
}
