package ide.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ide.workspace.NavigationHistory.Location;
import java.nio.file.Path;
import java.util.function.Predicate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NavigationHistoryTest {
  private static final Path A = Path.of("/p/A.java");
  private static final Path B = Path.of("/p/B.java");
  private static final Predicate<Location> ALL = l -> true;

  @Test
  @DisplayName("EDT-8.1 Back and Forward retrace jumps")
  void retrace() {
    NavigationHistory h = new NavigationHistory();
    h.jumped(new Location(A, 10)); // go to definition: A:10 -> B:50
    h.jumped(new Location(B, 50)); // go to line: B:50 -> B:80
    Location here = new Location(B, 80);
    here = h.back(here, ALL);
    assertEquals(new Location(B, 50), here);
    here = h.back(here, ALL);
    assertEquals(new Location(A, 10), here);
    assertFalse(h.canGoBack());
    assertNull(h.back(here, ALL), "nothing further back");
    here = h.forward(here, ALL);
    assertEquals(new Location(B, 50), here);
    assertEquals(new Location(B, 80), h.forward(here, ALL));
    assertNull(h.forward(new Location(B, 80), ALL));
  }

  @Test
  @DisplayName("EDT-8.2 a new jump clears Forward")
  void newJumpClearsForward() {
    NavigationHistory h = new NavigationHistory();
    h.jumped(new Location(A, 10));
    Location here = h.back(new Location(B, 50), ALL);
    assertTrue(h.canGoForward());
    h.jumped(here); // jump somewhere else from A:10
    assertFalse(h.canGoForward());
    h.jumped(new Location(A, 10));
    h.jumped(new Location(A, 10));
    assertEquals(new Location(A, 10), h.back(new Location(B, 1), ALL));
    assertFalse(h.canGoBack(), "the same place twice in a row is kept once");
  }

  @Test
  @DisplayName("EDT-8.3 deleted files are skipped and the history is bounded")
  void skipsAndBounds() {
    NavigationHistory h = new NavigationHistory();
    Path gone = Path.of("/p/Gone.java");
    h.jumped(new Location(A, 10));
    h.jumped(new Location(gone, 5));
    assertEquals(new Location(A, 10), h.back(new Location(B, 0), l -> !l.file().equals(gone)));

    NavigationHistory big = new NavigationHistory();
    for (int i = 0; i < 250; i++) big.jumped(new Location(A, i));
    int steps = 0;
    Location here = new Location(B, 0);
    while ((here = big.back(here, ALL)) != null) steps++;
    assertEquals(NavigationHistory.MAX, steps);
  }
}
