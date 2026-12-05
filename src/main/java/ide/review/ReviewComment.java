package ide.review;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;

/**
 * A reviewer's comment on lines of a file, as one text for the clipboard and for Claude Code (REV-1, REV-2, D17).
 *
 * @param file the path relative to the project, as in Copy Reference
 * @param firstLine 1-based, inclusive
 * @param lastLine 1-based, inclusive
 * @param code the quoted lines (at most {@link #MAX_QUOTED})
 * @param text what the reviewer wrote
 */
public record ReviewComment(String file, int firstLine, int lastLine, List<String> code, String text) {
  public static final int MAX_QUOTED = 20;

  public ReviewComment {
    code = List.copyOf(code);
    text = text.strip();
  }

  /**
   * The comment on the caret or selection [{@code start}, {@code end}) of {@code doc}. A selection that ends at
   * the start of a line doesn't include that line (REV-1.3, like Copy Reference).
   */
  public static ReviewComment of(String file, Document doc, int start, int end, String text) {
    Element root = doc.getDefaultRootElement();
    int s = Math.min(start, end);
    int e = Math.max(start, end);
    int first = root.getElementIndex(s);
    int last = root.getElementIndex(e);
    if (e > s && last > first && root.getElement(last).getStartOffset() == e) last--;
    List<String> code = new ArrayList<>();
    for (int k = first; k <= last && code.size() < MAX_QUOTED; k++) {
      Element line = root.getElement(k);
      try {
        String t = doc.getText(line.getStartOffset(), line.getEndOffset() - line.getStartOffset());
        code.add(t.replaceAll("[\\r\\n]+$", "").stripTrailing());
      } catch (BadLocationException ex) {
        throw new IllegalStateException(ex);
      }
    }
    return new ReviewComment(file, first + 1, last + 1, code, text);
  }

  /** {@code src/A.java:42} or {@code src/A.java:42-44}. */
  public String reference() {
    return file + ":" + lines();
  }

  public String lines() {
    return firstLine >= lastLine ? Integer.toString(firstLine) : firstLine + "-" + lastLine;
  }

  /** The text that is copied, and sent to Claude Code as the channel event's content (REV-1.1, 1.2). */
  public String message() {
    StringBuilder b = new StringBuilder("Review comment on ").append(reference()).append("\n\n");
    int width = Integer.toString(firstLine + code.size() - 1).length();
    for (int k = 0; k < code.size(); k++) {
      String n = Integer.toString(firstLine + k);
      b.append("    ").append(" ".repeat(width - n.length())).append(n).append("  ").append(code.get(k)).append('\n');
    }
    int more = lastLine - firstLine + 1 - code.size();
    if (more > 0) b.append("    … ").append(more).append(more == 1 ? " more line\n" : " more lines\n");
    return b.append('\n').append(text).toString();
  }

  /** The channel event's attributes; keys are identifiers, as Claude Code requires. */
  public Map<String, String> meta() {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("file", file);
    m.put("lines", lines());
    return m;
  }
}
