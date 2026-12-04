package ide.editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JWindow;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;

/**
 * The completion list under the caret (JIN-2). It never takes focus: keys are intercepted on the editor, and
 * typing filters the list locally without asking javac again.
 */
public final class CompletionPopup {
  /** One row: what to show and what to insert. */
  public record Item(String label, String name, String insert, String detail, String kind, int caretBack) {}

  private final CodeEditor editor;
  private final DefaultListModel<Item> model = new DefaultListModel<>();
  private final JList<Item> list = new JList<>(model);
  private JWindow window;
  private List<Item> all = List.of();
  private int replaceStart;

  public CompletionPopup(CodeEditor editor) {
    this.editor = editor;
    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setFont(editor.getFont());
    list.setBackground(Theme.BACKGROUND);
    list.setCellRenderer(new Renderer());
    list.setFocusable(false);
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            if (e.getClickCount() == 2) accept();
          }
        });
    editor.addKeyListener(
        new KeyAdapter() {
          @Override
          public void keyPressed(KeyEvent e) {
            if (!isVisible()) return;
            switch (e.getKeyCode()) {
              case KeyEvent.VK_UP -> move(-1);
              case KeyEvent.VK_DOWN -> move(1);
              case KeyEvent.VK_PAGE_UP -> move(-10);
              case KeyEvent.VK_PAGE_DOWN -> move(10);
              case KeyEvent.VK_ENTER, KeyEvent.VK_TAB -> accept();
              case KeyEvent.VK_ESCAPE -> hide();
              default -> {
                return;
              }
            }
            e.consume();
          }
        });
    editor.getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                if (isVisible()) SwingUtilities.invokeLater(CompletionPopup.this::filter);
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                if (isVisible()) SwingUtilities.invokeLater(CompletionPopup.this::filter);
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}
            });
    editor.addFocusListener(
        new java.awt.event.FocusAdapter() {
          @Override
          public void focusLost(java.awt.event.FocusEvent e) {
            hide();
          }
        });
  }

  public boolean isVisible() {
    return window != null && window.isVisible();
  }

  /** Shows items that replace [replaceStart, caret). Hides if there's nothing to show. */
  public void show(int replaceStart, List<Item> items) {
    this.replaceStart = replaceStart;
    this.all = items;
    if (items.isEmpty() || !editor.isShowing()) {
      hide();
      return;
    }
    if (window == null) {
      Window owner = SwingUtilities.getWindowAncestor(editor);
      window = new JWindow(owner);
      window.setFocusableWindowState(false);
      window.setType(Window.Type.POPUP);
      JScrollPane scroll = new JScrollPane(list);
      scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER.darker()));
      window.getContentPane().add(scroll);
    }
    filter();
  }

  private void filter() {
    int caret = editor.getCaretPosition();
    if (caret < replaceStart) {
      hide();
      return;
    }
    String prefix;
    try {
      prefix = editor.getDocument().getText(replaceStart, caret - replaceStart);
    } catch (BadLocationException e) {
      hide();
      return;
    }
    for (int i = 0; i < prefix.length(); i++) {
      if (!Character.isJavaIdentifierPart(prefix.charAt(i))) {
        hide();
        return;
      }
    }
    List<Item> shown = new ArrayList<>();
    for (Item it : all) if (it.name().regionMatches(true, 0, prefix, 0, prefix.length())) shown.add(it);
    if (shown.isEmpty()) {
      hide();
      return;
    }
    model.clear();
    model.addAll(shown);
    list.setSelectedIndex(0);
    list.ensureIndexIsVisible(0);
    place();
  }

  private void place() {
    try {
      Rectangle2D r = editor.modelToView2D(replaceStart);
      if (r == null) return;
      Point p = new Point((int) r.getX(), (int) (r.getY() + r.getHeight()));
      SwingUtilities.convertPointToScreen(p, editor);
      int rows = Math.min(12, model.size());
      int height = rows * (list.getFontMetrics(list.getFont()).getHeight() + 4) + 4;
      window.setSize(new Dimension(520, height));
      window.setLocation(p.x - 4, p.y + 2);
      if (!window.isVisible()) window.setVisible(true);
    } catch (BadLocationException e) {
      hide();
    }
  }

  private void move(int delta) {
    int i = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + delta));
    list.setSelectedIndex(i);
    list.ensureIndexIsVisible(i);
  }

  private void accept() {
    Item it = list.getSelectedValue();
    hide();
    if (it == null) return;
    try {
      Replacement r = replacement(editor.getDocument().getText(0, editor.getDocument().getLength()),
          replaceStart, editor.getCaretPosition(), it);
      editor.getDocument().remove(replaceStart, r.end() - replaceStart);
      editor.getDocument().insertString(replaceStart, r.text(), null);
      editor.setCaretPosition(replaceStart + r.caret());
    } catch (BadLocationException ignored) {
      // Text moved; nothing inserted.
    }
  }

  /** Text to put at [start, end) and the caret offset within it. */
  record Replacement(int end, String text, int caret) {}

  /**
   * The rest of the name after the caret is replaced too (completing "|close()" gives "submit()", not
   * "submit()close()"), and an existing "(" is kept instead of adding another.
   */
  static Replacement replacement(String text, int start, int caret, Item it) {
    int end = caret;
    while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end))) end++;
    if (it.insert().endsWith("()") && end < text.length() && text.charAt(end) == '(') {
      String name = it.insert().substring(0, it.insert().length() - 2);
      return new Replacement(end, name, name.length());
    }
    return new Replacement(end, it.insert(), it.insert().length() - it.caretBack());
  }

  public void hide() {
    if (window != null) window.setVisible(false);
  }

  private static final class Renderer extends JPanel implements ListCellRenderer<Item> {
    private final JLabel kind = new JLabel();
    private final JLabel label = new JLabel();
    private final JLabel detail = new JLabel();

    Renderer() {
      super(new BorderLayout(6, 0));
      setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 10));
      kind.setForeground(Theme.MUTED);
      detail.setForeground(Theme.MUTED);
      add(kind, BorderLayout.WEST);
      add(label, BorderLayout.CENTER);
      add(detail, BorderLayout.EAST);
    }

    @Override
    public Component getListCellRendererComponent(
        JList<? extends Item> list, Item value, int index, boolean selected, boolean focus) {
      kind.setFont(list.getFont());
      label.setFont(list.getFont());
      detail.setFont(list.getFont());
      kind.setText(value.kind());
      label.setText(value.label());
      detail.setText(value.detail());
      setBackground(selected ? Theme.TREE_SELECTION : list.getBackground());
      label.setForeground(Theme.FOREGROUND);
      return this;
    }
  }
}
