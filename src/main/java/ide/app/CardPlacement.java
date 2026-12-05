package ide.app;

import java.awt.Dimension;
import java.awt.Rectangle;

/**
 * Where the inline comment card goes (REV-1.4): just below the selected lines, or just above them when there is no
 * room below, always inside the visible part of the editor. Pure geometry, so it is tested headless.
 */
final class CardPlacement {
  static final int GAP = 4;
  static final int INDENT = 28;
  static final int MARGIN = 12;

  private CardPlacement() {}

  /**
   * @param lines the selected lines' bounds, in the same coordinates as {@code view}
   * @param view the visible rectangle of the editor
   * @param card the card's preferred size
   */
  static Rectangle place(Rectangle lines, Rectangle view, Dimension card) {
    int w = Math.max(200, Math.min(card.width, view.width - INDENT - MARGIN));
    int h = card.height;
    int x = view.x + INDENT;
    if (x + w > view.x + view.width - MARGIN) x = Math.max(view.x, view.x + view.width - MARGIN - w);
    int bottom = view.y + view.height;
    int below = lines.y + lines.height + GAP;
    int above = lines.y - GAP - h;
    int y;
    if (below >= view.y && below + h <= bottom) y = below;
    else if (above >= view.y && above + h <= bottom) y = above;
    else y = Math.max(view.y, Math.min(below, bottom - h - MARGIN)); // no room either side: stay in view
    return new Rectangle(x, y, w, h);
  }
}
