package ide.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.util.Base64;
import java.util.Map;
import javax.swing.JEditorPane;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ThemeTest {
  private static void readable(Theme.Palette p, String what, Color fg, Color bg, double min) {
    double c = Theme.contrast(fg, bg);
    assertTrue(c >= min, p.name() + " " + what + ": contrast " + String.format("%.2f", c) + " < " + min);
  }

  @Test
  @DisplayName("EDT-7.1 text colours are readable on their backgrounds, in the light and the dark palette")
  void contrast() {
    for (Theme.Palette p : new Theme.Palette[] {Theme.LIGHT, Theme.DARK}) {
      for (Lexer.Token t : Lexer.Token.values()) {
        double min = t == Lexer.Token.COMMENT ? 3.0 : 4.5;
        readable(p, "token " + t, Theme.color(p, t), p.background(), min);
        readable(p, "token " + t + " on current line", Theme.color(p, t), p.currentLine(), min);
        if (t != Lexer.Token.COMMENT) readable(p, "token " + t + " selected", Theme.color(p, t), p.selection(), 3.0);
      }
      readable(p, "comment selected", p.comment(), p.selection(), 2.0);
      readable(p, "line numbers", p.gutterFg(), p.background(), 3.0);
      for (Map.Entry<String, Color> bg :
          Map.of("sidebar", p.sidebar(), "tree selection", p.treeSelection(),
              "inactive selection", p.treeSelectionInactive(), "hover", p.hover()).entrySet()) {
        readable(p, "text on " + bg.getKey(), p.foreground(), bg.getValue(), 4.5);
      }
      readable(p, "status text", p.muted(), p.sidebar(), 4.5);
      readable(p, "muted text on a selected row", p.muted(), p.treeSelection(), 3.0);
    }
  }

  /** Binary plists made with `plutil -convert binary1` from XML holding the keys named in each test. */
  private static final String DARK_PLIST =
      "YnBsaXN0MDDTAQIDBAYHXkFwcGxlTGFuZ3VhZ2VzXxATQXBwbGVJbnRlcmZhY2VTdHlsZV8QKEFwcGxlSW50ZXJmYWNlU3R5bGVTd2l0Y2hl"
          + "c0F1dG9tYXRpY2FsbHmhBVVlbi1VU1REYXJrCQgPHjRfYWdsAAAAAAAAAQEAAAAAAAAACAAAAAAAAAAAAAAAAAAAAG0=";
  private static final String AUTO_LIGHT_PLIST =
      "YnBsaXN0MDDSAQIDBF8QKEFwcGxlSW50ZXJmYWNlU3R5bGVTd2l0Y2hlc0F1dG9tYXRpY2FsbHleQXBwbGVMYW5ndWFnZXMJoQVVZW4tVVMI"
          + "DThHSEoAAAAAAAABAQAAAAAAAAAGAAAAAAAAAAAAAAAAAAAAUA==";

  @Test
  @DisplayName("EDT-7.2 the theme follows the macOS appearance at launch")
  void appearance() {
    assertTrue(Appearance.isDark(Base64.getDecoder().decode(DARK_PLIST)), "AppleInterfaceStyle=Dark");
    assertFalse(Appearance.isDark(Base64.getDecoder().decode(AUTO_LIGHT_PLIST)),
        "only AppleInterfaceStyleSwitchesAutomatically (Auto, currently light)");
    assertTrue(Appearance.isDark(
        "<plist><dict><key>AppleInterfaceStyle</key><string>Dark</string></dict></plist>".getBytes()), "XML plist");
    assertFalse(Appearance.isDark(new byte[0]));
    assertSame(Theme.DARK, Theme.choose("dark"), "-Dide.theme overrides");
    assertSame(Theme.LIGHT, Theme.choose("light"));
  }

  @Test
  @DisplayName("EDT-7.3 code lines get extra spacing; the gutter uses the same line height")
  void lineSpacing() {
    JEditorPane pane = new JEditorPane();
    FontMetrics plain = pane.getFontMetrics(new Font(Font.MONOSPACED, Font.PLAIN, 13));
    FontMetrics spaced = SpacedMetrics.of(plain);
    int pad = Theme.LINE_PAD_TOP + Theme.LINE_PAD_BOTTOM;
    assertEquals(plain.getHeight() + pad, spaced.getHeight());
    assertEquals(plain.getAscent() + Theme.LINE_PAD_TOP, spaced.getAscent(), "text sits in the middle of the line");
    assertEquals(plain.stringWidth("hello()"), spaced.stringWidth("hello()"), "widths are unchanged");
    assertEquals(spaced.getHeight(), SpacedMetrics.lineHeight(plain), "the gutter's line height");
    assertTrue(spaced.equals(plain), "equal to the plain metrics, so PlainView doesn't re-measure");

    CodeEditor editor = new CodeEditor(new EditorBuffer(java.nio.file.Path.of("A.java"),
        new TextFiles.Loaded("class A {}\nint b;\n", "\n", java.nio.charset.StandardCharsets.UTF_8, false,
            java.nio.file.attribute.FileTime.fromMillis(0), 20)));
    editor.setSize(400, 200);
    try {
      double line2 = editor.modelToView2D(11).getY() - editor.modelToView2D(0).getY();
      assertEquals(SpacedMetrics.lineHeight(editor.getFontMetrics(editor.getFont())), line2, 0.01,
          "the editor's lines are spaced");
    } catch (javax.swing.text.BadLocationException e) {
      throw new AssertionError(e);
    }
  }
}
