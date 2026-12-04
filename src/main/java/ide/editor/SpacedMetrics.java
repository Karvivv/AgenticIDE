package ide.editor;

import java.awt.FontMetrics;
import java.awt.font.FontRenderContext;

/**
 * Font metrics with extra space above and below each line (EDT-7): {@link javax.swing.text.PlainView} takes its
 * line height and baseline from these, so wrapping them is enough to space the code lines. Widths are unchanged.
 */
final class SpacedMetrics extends FontMetrics {
  private static final long serialVersionUID = 1L;
  private final FontMetrics base;

  SpacedMetrics(FontMetrics base) {
    super(base.getFont());
    this.base = base;
  }

  static FontMetrics of(FontMetrics m) {
    return m == null || m instanceof SpacedMetrics ? m : new SpacedMetrics(m);
  }

  /** Line height for {@code m} once spaced. */
  static int lineHeight(FontMetrics m) {
    return m.getHeight() + (m instanceof SpacedMetrics ? 0 : Theme.LINE_PAD_TOP + Theme.LINE_PAD_BOTTOM);
  }

  /** Baseline offset from the top of a spaced line. */
  static int ascent(FontMetrics m) {
    return m.getAscent() + (m instanceof SpacedMetrics ? 0 : Theme.LINE_PAD_TOP);
  }

  @Override
  public int getAscent() {
    return base.getAscent() + Theme.LINE_PAD_TOP;
  }

  @Override
  public int getDescent() {
    return base.getDescent() + Theme.LINE_PAD_BOTTOM;
  }

  @Override
  public int getLeading() {
    return base.getLeading();
  }

  @Override
  public int getMaxAdvance() {
    return base.getMaxAdvance();
  }

  @Override
  public int charWidth(char ch) {
    return base.charWidth(ch);
  }

  @Override
  public int charWidth(int codePoint) {
    return base.charWidth(codePoint);
  }

  @Override
  public int charsWidth(char[] data, int off, int len) {
    return base.charsWidth(data, off, len);
  }

  @Override
  public int stringWidth(String str) {
    return base.stringWidth(str);
  }

  @Override
  public int[] getWidths() {
    return base.getWidths();
  }

  @Override
  public FontRenderContext getFontRenderContext() {
    return base.getFontRenderContext();
  }

  /** Equal to the metrics it wraps, so PlainView doesn't re-measure the longest line on every update. */
  @Override
  public boolean equals(Object o) {
    return o == this || base.equals(o instanceof SpacedMetrics s ? s.base : o);
  }

  @Override
  public int hashCode() {
    return base.hashCode();
  }
}
