package ide.workspace;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;

/**
 * Back and Forward through the places the user jumped from (EDT-8), like a browser: every jump remembers where
 * it left, Back returns there, Forward undoes a Back, and a new jump drops the Forward list. One per window.
 */
public final class NavigationHistory {
  /** A place in a file: its path and the caret offset. */
  public record Location(Path file, int offset) {
    public Location {
      file = file.toAbsolutePath().normalize();
      offset = Math.max(0, offset);
    }
  }

  public static final int MAX = 100;

  private final Deque<Location> back = new ArrayDeque<>();
  private final Deque<Location> forward = new ArrayDeque<>();

  /** A jump is about to leave {@code from} (null when nothing was open). */
  public void jumped(Location from) {
    if (from == null) return;
    if (!from.equals(back.peek())) {
      back.push(from);
      while (back.size() > MAX) back.removeLast();
    }
    forward.clear();
  }

  /** Where Back goes from {@code current}, skipping places that are no longer {@code valid}; null if none. */
  public Location back(Location current, Predicate<Location> valid) {
    return step(back, forward, current, valid);
  }

  /** Where Forward goes from {@code current}; null if none. */
  public Location forward(Location current, Predicate<Location> valid) {
    return step(forward, back, current, valid);
  }

  private static Location step(Deque<Location> from, Deque<Location> to, Location current, Predicate<Location> valid) {
    while (!from.isEmpty()) {
      Location target = from.pop();
      if (!valid.test(target) || target.equals(current)) continue;
      if (current != null) to.push(current);
      return target;
    }
    return null;
  }

  public boolean canGoBack() {
    return !back.isEmpty();
  }

  public boolean canGoForward() {
    return !forward.isEmpty();
  }

  public void clear() {
    back.clear();
    forward.clear();
  }
}
