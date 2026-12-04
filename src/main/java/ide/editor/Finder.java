package ide.editor;

import javax.swing.text.Document;
import javax.swing.text.Element;

/** Find in file and go to line (EDT-4), as pure functions over the text. */
public final class Finder {
  private Finder() {}

  /**
   * Index of the next match, wrapping around; -1 if none. Forward searches matches starting at or after
   * {@code from}; backward searches matches starting at or before {@code from}.
   */
  public static int find(String text, String query, int from, boolean forward, boolean matchCase) {
    if (query.isEmpty() || query.length() > text.length()) return -1;
    int last = text.length() - query.length();
    if (forward) {
      for (int i = Math.max(0, from); i <= last; i++) if (matches(text, query, i, matchCase)) return i;
      for (int i = 0; i < Math.min(from, last + 1); i++) if (matches(text, query, i, matchCase)) return i;
    } else {
      for (int i = Math.min(from, last); i >= 0; i--) if (matches(text, query, i, matchCase)) return i;
      for (int i = last; i > Math.max(from, -1); i--) if (matches(text, query, i, matchCase)) return i;
    }
    return -1;
  }

  private static boolean matches(String text, String query, int at, boolean matchCase) {
    return text.regionMatches(!matchCase, at, query, 0, query.length());
  }

  /** Offset of the start of 1-based {@code line}, clamped to the first and last line. */
  public static int lineStart(Document doc, int line) {
    Element root = doc.getDefaultRootElement();
    int index = Math.max(0, Math.min(line - 1, root.getElementCount() - 1));
    return root.getElement(index).getStartOffset();
  }
}
