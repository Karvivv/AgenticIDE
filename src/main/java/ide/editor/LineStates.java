package ide.editor;

import java.util.Arrays;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.Segment;

/**
 * Lexer start state of each line, computed lazily and invalidated from the edited line onward, so painting a
 * visible line never re-lexes the whole file (EDT-3.2, overview: painting).
 */
public final class LineStates implements DocumentListener {
  /** Lines longer than this are not coloured (minified files). */
  public static final int MAX_LINE = 10_000;

  private final Document doc;
  private final Lexer lexer;
  private final Segment segment = new Segment();
  private int[] states = new int[1024];
  private int valid = 1; // states[0, valid) are correct; states[0] is always NORMAL

  public LineStates(Document doc, Lexer lexer) {
    this.doc = doc;
    this.lexer = lexer;
    doc.addDocumentListener(this);
  }

  public Lexer lexer() {
    return lexer;
  }

  /** The state at the start of {@code line} (0-based). */
  public int stateAt(int line) {
    if (line < valid) return states[line];
    Element root = doc.getDefaultRootElement();
    if (line >= states.length) states = Arrays.copyOf(states, Math.max(line + 1, states.length * 2));
    for (int l = valid; l <= line; l++) {
      states[l] = l - 1 < root.getElementCount() ? lexLine(root, l - 1, states[l - 1], Lexer.IGNORE) : Lexer.NORMAL;
    }
    valid = line + 1;
    return states[line];
  }

  /** Lexes one line with its correct start state, reporting tokens to {@code sink}. */
  public void tokens(int line, Lexer.Sink sink) {
    lexLine(doc.getDefaultRootElement(), line, stateAt(line), sink);
  }

  private int lexLine(Element root, int line, int state, Lexer.Sink sink) {
    Element e = root.getElement(line);
    int start = e.getStartOffset();
    int end = Math.min(e.getEndOffset() - 1, doc.getLength());
    int len = Math.max(0, end - start);
    if (len > MAX_LINE) return state;
    try {
      doc.getText(start, len, segment);
    } catch (BadLocationException ex) {
      return state;
    }
    return lexer.lex(segment, state, sink);
  }

  private void invalidateFrom(int offset) {
    int line = doc.getDefaultRootElement().getElementIndex(offset);
    valid = Math.min(valid, line + 1);
  }

  @Override
  public void insertUpdate(DocumentEvent e) {
    invalidateFrom(e.getOffset());
  }

  @Override
  public void removeUpdate(DocumentEvent e) {
    invalidateFrom(e.getOffset());
  }

  @Override
  public void changedUpdate(DocumentEvent e) {}
}
