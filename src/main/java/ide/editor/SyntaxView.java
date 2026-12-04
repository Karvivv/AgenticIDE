package ide.editor;

import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Shape;
import javax.swing.event.DocumentEvent;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.PlainView;
import javax.swing.text.Segment;
import javax.swing.text.Utilities;
import javax.swing.text.ViewFactory;

/** PlainView that colours the visible lines only, lexing each painted line with its cached start state. */
final class SyntaxView extends PlainView {
  private final LineStates states;
  private final Segment text = new Segment();
  private int[] tokStart = new int[64];
  private int[] tokEnd = new int[64];
  private Lexer.Token[] tokType = new Lexer.Token[64];
  private int count;

  SyntaxView(Element elem, LineStates states) {
    super(elem);
    this.states = states;
  }

  /** Spaced lines (EDT-7): PlainView reads line height and baseline from {@code metrics}. */
  @Override
  protected void updateMetrics() {
    super.updateMetrics();
    metrics = SpacedMetrics.of(metrics);
  }

  @Override
  protected float drawUnselectedText(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
    Document doc = getDocument();
    Element root = doc.getDefaultRootElement();
    int line = root.getElementIndex(p0);
    int lineStart = root.getElement(line).getStartOffset();
    count = 0;
    states.tokens(line, this::collect);
    int pos = p0;
    for (int i = 0; i < count && pos < p1; i++) {
      int s = lineStart + tokStart[i];
      int e = lineStart + tokEnd[i];
      if (e <= pos) continue;
      if (s >= p1) break;
      if (s > pos) x = run(g, x, y, pos, s, Lexer.Token.PLAIN);
      int to = Math.min(e, p1);
      x = run(g, x, y, Math.max(s, pos), to, tokType[i]);
      pos = to;
    }
    if (pos < p1) x = run(g, x, y, pos, p1, Lexer.Token.PLAIN);
    return x;
  }

  // Selected text keeps its colours over the selection background.
  @Override
  protected float drawSelectedText(Graphics2D g, float x, float y, int p0, int p1) throws BadLocationException {
    return drawUnselectedText(g, x, y, p0, p1);
  }

  private void collect(int start, int end, Lexer.Token type) {
    if (count == tokStart.length) {
      tokStart = java.util.Arrays.copyOf(tokStart, count * 2);
      tokEnd = java.util.Arrays.copyOf(tokEnd, count * 2);
      tokType = java.util.Arrays.copyOf(tokType, count * 2);
    }
    tokStart[count] = start;
    tokEnd[count] = end;
    tokType[count] = type;
    count++;
  }

  private float run(Graphics2D g, float x, float y, int p0, int p1, Lexer.Token type) throws BadLocationException {
    getDocument().getText(p0, p1 - p0, text);
    g.setColor(type == Lexer.Token.PLAIN ? getContainer().getForeground() : Theme.color(type));
    return Utilities.drawTabbedText(text, x, y, g, this, p0);
  }

  // A change can alter the colouring of every following line (e.g. typing "/*"), so repaint what is visible.
  @Override
  public void insertUpdate(DocumentEvent changes, Shape a, ViewFactory f) {
    super.insertUpdate(changes, a, f);
    repaintAll();
  }

  @Override
  public void removeUpdate(DocumentEvent changes, Shape a, ViewFactory f) {
    super.removeUpdate(changes, a, f);
    repaintAll();
  }

  private void repaintAll() {
    Container c = getContainer();
    if (c != null) c.repaint();
  }
}
