package ide.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Rectangle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CardPlacementTest {
  private static final Rectangle VIEW = new Rectangle(0, 1000, 900, 600); // scrolled down to y=1000
  private static final Dimension CARD = new Dimension(620, 120);

  @Test
  @DisplayName("REV-1.4 the comment box opens under the selected lines, above them near the bottom, always in view")
  void placement() {
    Rectangle top = CardPlacement.place(new Rectangle(0, 1100, 900, 40), VIEW, CARD);
    assertEquals(1100 + 40 + CardPlacement.GAP, top.y, "just below the selection");
    assertEquals(VIEW.x + CardPlacement.INDENT, top.x);
    assertEquals(620, top.width);

    Rectangle low = CardPlacement.place(new Rectangle(0, 1540, 900, 40), VIEW, CARD);
    assertEquals(1540 - CardPlacement.GAP - 120, low.y, "no room below: just above the selection");

    Rectangle tall = CardPlacement.place(new Rectangle(0, 900, 900, 800), VIEW, CARD);
    assertTrue(VIEW.contains(tall), "a selection taller than the view still gets a visible box: " + tall);

    Rectangle narrow = CardPlacement.place(new Rectangle(0, 1100, 400, 20), new Rectangle(0, 1000, 400, 600), CARD);
    assertTrue(narrow.x + narrow.width <= 400, "fits a narrow editor: " + narrow);
  }
}
