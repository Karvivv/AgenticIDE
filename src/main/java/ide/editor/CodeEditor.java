package ide.editor;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.JEditorPane;
import javax.swing.KeyStroke;
import javax.swing.ToolTipManager;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.Highlighter;
import javax.swing.text.JTextComponent;

/** The code text component: coloured views, problem underlines with tooltips, indent-aware Enter and Tab. */
public final class CodeEditor extends JEditorPane {
  /** An underlined range (a problem) with its hover message. */
  public record Marker(int start, int end, Color color, boolean dotted, String message) {}

  private static final String INDENT = "    ";

  private final EditorBuffer buffer;
  private final List<Object> markerTags = new ArrayList<>();
  private List<Marker> markers = List.of();

  public CodeEditor(EditorBuffer buffer) {
    this.buffer = buffer;
    setEditorKit(new SyntaxKit(buffer.language().lexer()));
    setDocument(buffer.document());
    setFont(Theme.codeFont());
    setBackground(Theme.BACKGROUND);
    setForeground(Theme.FOREGROUND);
    setCaretColor(Theme.FOREGROUND);
    setSelectionColor(Theme.SELECTION);
    setSelectedTextColor(Theme.FOREGROUND);
    setMargin(new Insets(2, 8, 2, 8));
    setEditable(!buffer.isReadOnly());
    setOpaque(false); // paintComponent fills the background and the current line first
    setFocusTraversalKeysEnabled(false);
    DefaultCaret caret = new DefaultCaret();
    caret.setBlinkRate(600);
    setCaret(caret);
    ToolTipManager.sharedInstance().registerComponent(this);
    addCaretListener(e -> repaintCurrentLine());
    bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "ide-newline", this::newline);
    bind(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0), "ide-indent", () -> indent(true));
    bind(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK), "ide-outdent", () -> indent(false));
  }

  public EditorBuffer buffer() {
    return buffer;
  }

  private Rectangle currentLine;

  /** The current-line band (EDT-7): repaint only the old and the new line. */
  private void repaintCurrentLine() {
    Rectangle now = lineBand();
    if (currentLine != null) repaint(currentLine);
    if (now != null) repaint(now);
    currentLine = now;
  }

  private Rectangle lineBand() {
    try {
      Rectangle2D r = modelToView2D(getCaretPosition());
      return r == null ? null : new Rectangle(0, (int) r.getY(), getWidth(), (int) Math.ceil(r.getHeight()));
    } catch (BadLocationException e) {
      return null;
    }
  }

  @Override
  protected void paintComponent(Graphics g) {
    Rectangle clip = g.getClipBounds();
    g.setColor(getBackground());
    g.fillRect(clip.x, clip.y, clip.width, clip.height);
    if (getSelectionStart() == getSelectionEnd()) {
      Rectangle band = lineBand();
      if (band != null && band.intersects(clip)) {
        g.setColor(Theme.CURRENT_LINE);
        g.fillRect(clip.x, band.y, clip.width, band.height);
      }
    }
    super.paintComponent(g);
  }

  private void bind(KeyStroke key, String name, Runnable r) {
    getInputMap().put(key, name);
    getActionMap()
        .put(
            name,
            new AbstractAction(name) {
              @Override
              public void actionPerformed(ActionEvent e) {
                if (isEditable()) r.run();
              }
            });
  }

  /** Enter keeps the current line's indentation, one level deeper after '{'. */
  private void newline() {
    Document doc = getDocument();
    int pos = getSelectionStart();
    Element line = doc.getDefaultRootElement().getElement(doc.getDefaultRootElement().getElementIndex(pos));
    try {
      String before = doc.getText(line.getStartOffset(), pos - line.getStartOffset());
      int ws = 0;
      while (ws < before.length() && (before.charAt(ws) == ' ' || before.charAt(ws) == '\t')) ws++;
      String extra = before.stripTrailing().endsWith("{") ? INDENT : "";
      replaceSelection("\n" + before.substring(0, ws) + extra);
    } catch (BadLocationException e) {
      replaceSelection("\n");
    }
  }

  /** Tab inserts spaces, or indents/outdents every selected line. */
  private void indent(boolean in) {
    Document doc = getDocument();
    Element root = doc.getDefaultRootElement();
    int s = getSelectionStart();
    int e = getSelectionEnd();
    int first = root.getElementIndex(s);
    int last = root.getElementIndex(e > s ? e - 1 : e);
    if (in && first == last && s == e) {
      replaceSelection(INDENT);
      return;
    }
    buffer.history().breakGroup();
    try {
      for (int l = last; l >= first; l--) {
        int ls = root.getElement(l).getStartOffset();
        if (in) {
          doc.insertString(ls, INDENT, null);
        } else {
          int n = 0;
          while (n < INDENT.length() && ls + n < doc.getLength() && doc.getText(ls + n, 1).charAt(0) == ' ') n++;
          if (n == 0 && ls < doc.getLength() && doc.getText(ls, 1).charAt(0) == '\t') n = 1;
          if (n > 0) doc.remove(ls, n);
        }
      }
      select(root.getElement(first).getStartOffset(), root.getElement(last).getEndOffset() - 1);
    } catch (BadLocationException ignored) {
      // Lines changed underneath: nothing to fix.
    }
    buffer.history().breakGroup();
  }

  /** Replaces the problem underlines. Offsets past the end are clamped. */
  public void setMarkers(List<Marker> newMarkers) {
    Highlighter h = getHighlighter();
    for (Object tag : markerTags) h.removeHighlight(tag);
    markerTags.clear();
    int len = getDocument().getLength();
    List<Marker> kept = new ArrayList<>();
    for (Marker m : newMarkers) {
      int s = Math.min(m.start(), len);
      int e = Math.min(Math.max(m.end(), s + 1), len);
      if (e <= s) {
        if (s == 0) continue;
        s = e - 1;
      }
      try {
        markerTags.add(h.addHighlight(s, e, new MarkerPainter(m.color(), m.dotted())));
        kept.add(new Marker(s, e, m.color(), m.dotted(), m.message()));
      } catch (BadLocationException ignored) {
        // Out of range after an edit; the next analysis fixes it.
      }
    }
    markers = kept;
  }

  @Override
  public String getToolTipText(MouseEvent event) {
    int pos = viewToModel2D(event.getPoint());
    StringBuilder tip = new StringBuilder();
    for (Marker m : markers) {
      if (pos >= m.start() && pos <= m.end()) {
        if (!tip.isEmpty()) tip.append("<hr>");
        tip.append(escape(m.message()).replace("\n", "<br>"));
      }
    }
    return tip.isEmpty() ? null : "<html><div style='font-family:monospaced;'>" + tip + "</div></html>";
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  /** Lexer state at the start of a line (0-based), from the colouring cache. */
  public int lexerStateAt(int line) {
    LineStates states = SyntaxKit.statesOf(getDocument());
    return states == null ? Lexer.NORMAL : states.stateAt(line);
  }

  /** "Ln 12, Col 5" for the status bar. */
  public String caretPosition() {
    int pos = getCaretPosition();
    Element root = getDocument().getDefaultRootElement();
    int line = root.getElementIndex(pos);
    return "Ln " + (line + 1) + ", Col " + (pos - root.getElement(line).getStartOffset() + 1);
  }

  /** Moves the caret to {@code offset} and scrolls it to the upper third of the view. */
  public void reveal(int offset) {
    int pos = Math.max(0, Math.min(offset, getDocument().getLength()));
    setCaretPosition(pos);
    try {
      Rectangle2D r = modelToView2D(pos);
      if (r != null && getParent() != null) {
        Rectangle visible = getVisibleRect();
        int y = (int) r.getY() - visible.height / 3;
        scrollRectToVisible(new Rectangle(0, Math.max(0, y), 1, visible.height));
      }
    } catch (BadLocationException ignored) {
      // Offset vanished; caret is set anyway.
    }
  }

  private static final class MarkerPainter implements Highlighter.HighlightPainter {
    private final Color color;
    private final boolean dotted;

    MarkerPainter(Color color, boolean dotted) {
      this.color = color;
      this.dotted = dotted;
    }

    @Override
    public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) {
      try {
        Rectangle2D r0 = c.modelToView2D(p0);
        Rectangle2D r1 = c.modelToView2D(p1);
        if (r0 == null || r1 == null) return;
        int x0 = (int) r0.getX();
        int x1 = r0.getY() == r1.getY() ? (int) r1.getX() : x0 + 40;
        if (x1 - x0 < 4) x1 = x0 + 4;
        int y = (int) (r0.getY() + r0.getHeight()) - Theme.LINE_PAD_BOTTOM;
        Graphics2D g2 = (Graphics2D) g;
        g2.setColor(color);
        if (dotted) {
          for (int x = x0; x < x1; x += 3) g2.fillRect(x, y, 1, 1);
        } else {
          for (int x = x0; x < x1; x += 2) {
            int dy = ((x - x0) / 2) % 2 == 0 ? 0 : 1;
            g2.drawLine(x, y + dy, Math.min(x + 2, x1), y + 1 - dy);
          }
        }
      } catch (BadLocationException ignored) {
        // Stale range: skip.
      }
    }
  }
}
