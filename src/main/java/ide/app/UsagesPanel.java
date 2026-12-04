package ide.app;

import ide.editor.Theme;
import ide.java.Usages;
import ide.workspace.PathRefs;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;

/** The Find Usages results (JIN-5): one row per usage; click or Enter opens it. */
final class UsagesPanel extends JPanel {
  private static final long serialVersionUID = 1L;

  private final JLabel title = new JLabel(" ");
  private final DefaultListModel<Usages.Usage> model = new DefaultListModel<>();
  private final JList<Usages.Usage> list = new JList<>(model);

  UsagesPanel(Supplier<Path> workspace, Consumer<Usages.Usage> open, Runnable close) {
    super(new BorderLayout());
    setBackground(Theme.BACKGROUND);
    JPanel header = new JPanel(new BorderLayout());
    header.setBackground(Theme.SIDEBAR);
    header.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER), BorderFactory.createEmptyBorder(4, 10, 4, 6)));
    title.setForeground(Theme.FOREGROUND);
    title.setFont(title.getFont().deriveFont(12f));
    JButton x = new JButton("✕");
    x.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
    x.setContentAreaFilled(false);
    x.setFocusable(false);
    x.setForeground(Theme.MUTED);
    x.setToolTipText("Close (Esc)");
    x.addActionListener(e -> close.run());
    header.add(title, BorderLayout.CENTER);
    header.add(x, BorderLayout.EAST);
    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setBackground(Theme.BACKGROUND);
    list.setFixedCellHeight(24);
    list.setCellRenderer(new Row(workspace));
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            int i = list.locationToIndex(e.getPoint());
            if (i >= 0 && list.getCellBounds(i, i).contains(e.getPoint())) open.accept(model.get(i));
          }
        });
    list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "ide-open-usage");
    list.getActionMap().put("ide-open-usage", action(() -> {
      if (list.getSelectedValue() != null) open.accept(list.getSelectedValue());
    }));
    list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "ide-close-usages");
    list.getActionMap().put("ide-close-usages", action(close));
    JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(null);
    Styles.scrollBars(scroll, Theme.BACKGROUND);
    add(header, BorderLayout.NORTH);
    add(scroll, BorderLayout.CENTER);
  }

  private static AbstractAction action(Runnable r) {
    return new AbstractAction() {
      private static final long serialVersionUID = 1L;

      @Override
      public void actionPerformed(java.awt.event.ActionEvent e) {
        r.run();
      }
    };
  }

  void searching(String word) {
    model.clear();
    title.setText("Finding usages of " + word + "…");
  }

  void show(Usages u) {
    model.clear();
    if (u.target() == null) {
      title.setText("Nothing to find usages of at the caret");
      return;
    }
    for (Usages.Usage x : u.items()) model.addElement(x);
    int n = u.items().size();
    title.setText("Usages of " + u.target() + ": " + (n == 0 ? "none found" : n == 1 ? "1 result" : n + " results"));
    if (n > 0) {
      list.setSelectedIndex(0);
      list.requestFocusInWindow();
    }
  }

  private static final class Row extends JPanel implements ListCellRenderer<Usages.Usage> {
    private static final long serialVersionUID = 1L;
    private final JLabel where = new JLabel();
    private final JLabel code = new JLabel();
    private final Supplier<Path> workspace;

    Row(Supplier<Path> workspace) {
      super(new BorderLayout(12, 0));
      this.workspace = workspace;
      setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
      where.setForeground(Theme.MUTED);
      where.setFont(where.getFont().deriveFont(12f));
      code.setFont(Theme.codeFont().deriveFont(12f));
      code.setForeground(Theme.FOREGROUND);
      add(where, BorderLayout.WEST);
      add(code, BorderLayout.CENTER);
    }

    @Override
    public Component getListCellRendererComponent(
        JList<? extends Usages.Usage> list, Usages.Usage u, int index, boolean selected, boolean focus) {
      where.setText(PathRefs.reference(workspace.get(), u.file(), u.line(), u.line()));
      code.setText(u.lineText());
      setBackground(selected ? (list.hasFocus() ? Theme.TREE_SELECTION : Theme.TREE_SELECTION_INACTIVE)
          : Theme.BACKGROUND);
      return this;
    }
  }
}
