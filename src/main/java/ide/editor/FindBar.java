package ide.editor;

import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;

/** ⌘F bar above the editor (EDT-4.1): incremental, case-insensitive by default, wraps around. */
public final class FindBar extends JPanel {
  private final CodeEditor editor;
  private final JTextField query = new JTextField(28);
  private final JCheckBox matchCase = new JCheckBox("Match case");
  private final JLabel result = new JLabel(" ");
  private Object highlight;
  private int matchStart = -1;

  private static final java.awt.Color FOREGROUND_TEXT = Theme.FOREGROUND;

  public FindBar(CodeEditor editor) {
    super(new FlowLayout(FlowLayout.LEFT, 6, 2));
    this.editor = editor;
    setBackground(Theme.SIDEBAR);
    setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER), BorderFactory.createEmptyBorder(2, 6, 2, 6)));
    JButton prev = new JButton("↑");
    JButton next = new JButton("↓");
    JButton close = new JButton("✕");
    for (JButton b : new JButton[] {prev, next, close}) {
      b.setFocusable(false);
      // Borderless toolbar buttons: Aqua and FlatLaf name the style differently.
      b.putClientProperty("JButton.buttonType",
          javax.swing.UIManager.getLookAndFeel().getClass().getName().startsWith("com.formdev") ? "toolBarButton" : "toolbar");
    }
    prev.addActionListener(e -> find(false, false));
    next.addActionListener(e -> find(true, false));
    close.addActionListener(e -> close());
    matchCase.setFocusable(false);
    matchCase.addActionListener(e -> find(true, true));
    Theme.field(query);
    matchCase.setOpaque(false);
    matchCase.setForeground(FOREGROUND_TEXT);
    result.setForeground(Theme.MUTED);
    for (JButton b : new JButton[] {prev, next, close}) b.setForeground(FOREGROUND_TEXT);
    JLabel label = new JLabel("Find");
    label.setForeground(FOREGROUND_TEXT);
    add(label);
    add(query);
    add(matchCase);
    add(prev);
    add(next);
    add(result);
    add(close);
    query.getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                find(true, true);
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                find(true, true);
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}
            });
    key(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "next", () -> find(true, false));
    key(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "prev", () -> find(false, false));
    key(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close", this::close);
    setVisible(false);
  }

  private void key(KeyStroke k, String name, Runnable r) {
    query.getInputMap(JComponent.WHEN_FOCUSED).put(k, name);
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

  public void open() {
    String sel = editor.getSelectedText();
    if (sel != null && !sel.isEmpty() && sel.indexOf('\n') < 0) query.setText(sel);
    setVisible(true);
    revalidate();
    query.requestFocusInWindow();
    query.selectAll();
  }

  public void close() {
    clearHighlight();
    setVisible(false);
    if (matchStart >= 0) editor.select(matchStart, matchStart + query.getText().length());
    editor.requestFocusInWindow();
  }

  /** Find next/previous; {@code incremental} restarts from the current match while typing. */
  public void find(boolean forward, boolean incremental) {
    String q = query.getText();
    clearHighlight();
    if (q.isEmpty()) {
      result.setText(" ");
      matchStart = -1;
      return;
    }
    String text = editor.buffer().text();
    int from;
    if (incremental) from = matchStart >= 0 ? matchStart : editor.getSelectionStart();
    else if (forward) from = matchStart >= 0 ? matchStart + 1 : editor.getSelectionEnd();
    else from = (matchStart >= 0 ? matchStart : editor.getSelectionStart()) - 1;
    int at = Finder.find(text, q, from, forward, matchCase.isSelected());
    matchStart = at;
    if (at < 0) {
      result.setText("No results");
      return;
    }
    result.setText(" ");
    try {
      highlight =
          editor.getHighlighter()
              .addHighlight(at, at + q.length(), new DefaultHighlighter.DefaultHighlightPainter(Theme.FIND_MATCH));
    } catch (BadLocationException ignored) {
      // Text changed meanwhile.
    }
    editor.reveal(at);
  }

  public void findNext(boolean forward) {
    if (!isVisible() || query.getText().isEmpty()) {
      open();
      return;
    }
    find(forward, false);
  }

  private void clearHighlight() {
    if (highlight != null) editor.getHighlighter().removeHighlight(highlight);
    highlight = null;
  }
}
