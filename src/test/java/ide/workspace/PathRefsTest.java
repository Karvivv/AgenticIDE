package ide.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.PlainDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PathRefsTest {
  private static final Path WS = Path.of("/work/project").toAbsolutePath();
  private static final Path FILE = WS.resolve("src/A.java");

  /** A document of 60 lines; returns its root element. */
  private static Element lines(PlainDocument doc) throws BadLocationException {
    StringBuilder s = new StringBuilder();
    for (int i = 1; i <= 60; i++) s.append("line ").append(i).append('\n');
    doc.insertString(0, s.toString(), null);
    return doc.getDefaultRootElement();
  }

  @Test
  @DisplayName("EDT-6.1 Copy Reference of the caret line gives path:line")
  void caretReference() throws BadLocationException {
    PlainDocument doc = new PlainDocument();
    Element root = lines(doc);
    int caret = root.getElement(41).getStartOffset() + 3; // line 42
    assertEquals("src/A.java:42", PathRefs.reference(WS, FILE, root, caret, caret));
  }

  @Test
  @DisplayName("EDT-6.2 Copy Reference of a multi-line selection gives path:first-last")
  void selectionReference() throws BadLocationException {
    PlainDocument doc = new PlainDocument();
    Element root = lines(doc);
    int start = root.getElement(9).getStartOffset(); // line 10
    int endAtLine15Col0 = root.getElement(14).getStartOffset();
    assertEquals("src/A.java:10-14", PathRefs.reference(WS, FILE, root, start, endAtLine15Col0));
    assertEquals("src/A.java:10-15", PathRefs.reference(WS, FILE, root, start, endAtLine15Col0 + 2));
    assertEquals("src/A.java:10", PathRefs.reference(WS, FILE, root, start, start + 3), "within one line");
  }

  @Test
  @DisplayName("EDT-6.3 Copy Path is absolute; Copy Relative Path falls back to absolute outside the workspace")
  void paths() {
    Path outside = Path.of("/elsewhere/B.java").toAbsolutePath();
    assertEquals(FILE.toString(), PathRefs.absolute(FILE));
    assertEquals("src/A.java", PathRefs.relative(WS, FILE));
    assertEquals(outside.toString(), PathRefs.relative(WS, outside));
    assertEquals(outside.toString() + ":3", PathRefs.reference(WS, outside, 3, 3));
    assertEquals(FILE.toString(), PathRefs.relative(null, FILE), "no folder open");
  }

  @Test
  @DisplayName("WSP-4.1 Copy Relative Path of a tree folder")
  void treeNode() {
    assertEquals("src/main", PathRefs.relative(WS, WS.resolve("src/main")));
  }
}
