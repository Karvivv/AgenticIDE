package ide.editor;

import java.awt.Color;
import java.awt.Font;
import java.io.File;

/**
 * The palette (EDT-7) and the fonts. Two palettes, a vivid light one and a vivid dark one; the active one follows
 * the macOS appearance at launch. Colour only, never bold/italic in code, so every glyph
 * keeps the plain font's width. EDT-7.1 checks that text colours stay readable on their backgrounds.
 */
public final class Theme {
  /** Every colour the UI uses. */
  public record Palette(
      String name, boolean dark,
      // editor
      Color background, Color foreground, Color currentLine, Color selection, Color gutterFg,
      Color error, Color warning, Color unresolved, Color findMatch,
      // chrome
      Color sidebar, Color border, Color accent, Color muted, Color treeSelection, Color treeSelectionInactive,
      Color hover, Color scrollThumb,
      // syntax
      Color keyword, Color string, Color number, Color comment, Color annotation, Color type, Color method,
      Color constant,
      // icons
      Color icon, Color iconJava, Color iconMarkdown, Color iconBazel) {}

  /** GitHub Light style: red keywords, purple methods, orange types, navy strings. */
  public static final Palette LIGHT =
      new Palette(
          "light", false,
          c(0xFFFFFF), c(0x1F2328), c(0xF3F6FC), c(0xCCE0FF), c(0x868C99),
          c(0xD1242F), c(0xBF8700), c(0x8C959F), c(0xFFE58F),
          c(0xF7F8FA), c(0xE4E6EB), c(0x3574F0), c(0x5F6370), c(0xD5E1FF), c(0xE3E5EA),
          c(0xEBEDF2), c(0xC9CCD6),
          c(0xCF222E), c(0x0A3069), c(0x0550AE), c(0x6E7781), c(0x116329), c(0x953800), c(0x8250DF),
          c(0x0550AE),
          c(0x6C707E), c(0xE07A1F), c(0x3574F0), c(0x2DA44E));

  /** One Dark style on IntelliJ New UI greys: purple keywords, blue methods, yellow types, green strings. */
  public static final Palette DARK =
      new Palette(
          "dark", true,
          c(0x1E1F22), c(0xBCBEC4), c(0x26282E), c(0x214283), c(0x6F737A),
          c(0xF75464), c(0xE5C07B), c(0x7A7E85), c(0x5A4A1A),
          c(0x2B2D30), c(0x393B40), c(0x3574F0), c(0x9DA0A8), c(0x2E436E), c(0x393B40),
          c(0x35373C), c(0x4E5157),
          c(0xC678DD), c(0x98C379), c(0xD19A66), c(0x7F848E), c(0xE06C75), c(0xE5C07B), c(0x61AFEF),
          c(0x56B6C2),
          c(0x9DA0A8), c(0xF0A35E), c(0x6EA2F7), c(0x5FB865));

  /** {@code -Dide.theme=dark|light} if given, else the macOS appearance at launch (EDT-7.2, founder 2026-12-04). */
  public static final Palette ACTIVE = choose(System.getProperty("ide.theme"));

  static Palette choose(String override) {
    if ("dark".equalsIgnoreCase(override)) return DARK;
    if ("light".equalsIgnoreCase(override)) return LIGHT;
    return Appearance.systemIsDark() ? DARK : LIGHT;
  }

  // Editor
  public static final Color BACKGROUND = ACTIVE.background();
  public static final Color FOREGROUND = ACTIVE.foreground();
  public static final Color CURRENT_LINE = ACTIVE.currentLine();
  public static final Color SELECTION = ACTIVE.selection();
  public static final Color GUTTER_BG = BACKGROUND;
  public static final Color GUTTER_FG = ACTIVE.gutterFg();
  public static final Color ERROR = ACTIVE.error();
  public static final Color WARNING = ACTIVE.warning();
  public static final Color UNRESOLVED = ACTIVE.unresolved();
  public static final Color FIND_MATCH = ACTIVE.findMatch();

  // Window chrome: sidebar, tabs, status bar, panels
  public static final Color SIDEBAR = ACTIVE.sidebar();
  public static final Color BORDER = ACTIVE.border();
  public static final Color ACCENT = ACTIVE.accent();
  public static final Color MUTED = ACTIVE.muted();
  public static final Color TREE_SELECTION = ACTIVE.treeSelection();
  public static final Color TREE_SELECTION_INACTIVE = ACTIVE.treeSelectionInactive();
  public static final Color HOVER = ACTIVE.hover();
  public static final Color SCROLL_THUMB = ACTIVE.scrollThumb();

  // File-type accents for the sidebar icons
  public static final Color ICON = ACTIVE.icon();
  public static final Color ICON_JAVA = ACTIVE.iconJava();
  public static final Color ICON_MARKDOWN = ACTIVE.iconMarkdown();
  public static final Color ICON_BAZEL = ACTIVE.iconBazel();

  /** Extra pixels between code lines, split above and below the text (EDT-7). */
  public static final int LINE_PAD_TOP = 3;
  public static final int LINE_PAD_BOTTOM = 3;

  private Theme() {}

  private static Color c(int rgb) {
    return new Color(rgb);
  }

  public static Color color(Lexer.Token t) {
    return color(ACTIVE, t);
  }

  public static Color color(Palette p, Lexer.Token t) {
    return switch (t) {
      case KEYWORD -> p.keyword();
      case STRING -> p.string();
      case NUMBER -> p.number();
      case COMMENT -> p.comment();
      case ANNOTATION -> p.annotation();
      case TYPE -> p.type();
      case METHOD -> p.method();
      case CONSTANT -> p.constant();
      case PLAIN -> p.foreground();
    };
  }

  /** WCAG contrast ratio of two opaque colours (1..21). */
  public static double contrast(Color a, Color b) {
    double la = luminance(a);
    double lb = luminance(b);
    return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
  }

  private static double luminance(Color c) {
    return 0.2126 * channel(c.getRed()) + 0.7152 * channel(c.getGreen()) + 0.0722 * channel(c.getBlue());
  }

  private static double channel(int v) {
    double s = v / 255.0;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  }

  /** A text field in the palette: Aqua would draw it white in dark mode too. */
  public static void field(javax.swing.JTextField f) {
    if (javax.swing.UIManager.getLookAndFeel().getClass().getName().startsWith("com.formdev.flatlaf")) return;
    f.setBackground(BACKGROUND);
    f.setForeground(FOREGROUND);
    f.setCaretColor(FOREGROUND);
    f.setSelectionColor(SELECTION);
    f.setSelectedTextColor(FOREGROUND);
    f.setBorder(javax.swing.BorderFactory.createCompoundBorder(
        javax.swing.BorderFactory.createLineBorder(BORDER), javax.swing.BorderFactory.createEmptyBorder(3, 6, 3, 6)));
  }

  private static Font codeFont;
  private static Font uiFont;

  /**
   * The code font, 13 pt: JetBrains Mono if installed, else SF Mono (the macOS system monospace, loaded from its
   * system file), else Menlo, else the logical monospaced font. {@code -Dide.codeFont=Name} overrides. Fonts are
   * looked up by name, never enumerated (that is slow).
   */
  public static Font codeFont() {
    if (codeFont == null) {
      String wanted = System.getProperty("ide.codeFont");
      for (String name : wanted != null ? new String[] {wanted} : new String[] {"JetBrains Mono", "SF Mono", "Menlo"}) {
        Font f = name.equals("SF Mono") ? sfMono() : new Font(name, Font.PLAIN, 13);
        if (f != null && (name.equals("SF Mono") || name.equals(f.getFamily()))) {
          codeFont = f;
          break;
        }
      }
      if (codeFont == null) codeFont = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    }
    return codeFont;
  }

  private static Font sfMono() {
    File f = new File("/System/Library/Fonts/SFNSMono.ttf");
    if (!f.isFile()) return null;
    try {
      return Font.createFont(Font.TRUETYPE_FONT, f).deriveFont(Font.PLAIN, 13f);
    } catch (Exception e) {
      return null;
    }
  }

  /** The macOS system UI font (SF) at {@code size}; Java's Aqua look still defaults to Lucida Grande. */
  public static Font uiFont(float size) {
    if (uiFont == null) {
      Font sf = new Font(".AppleSystemUIFont", Font.PLAIN, 13);
      uiFont = ".AppleSystemUIFont".equals(sf.getFamily()) ? sf : new Font(Font.DIALOG, Font.PLAIN, 13);
    }
    return uiFont.deriveFont(size);
  }
}
