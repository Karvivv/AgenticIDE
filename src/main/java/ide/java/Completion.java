package ide.java;

import java.util.List;

/** One completion item: what the list shows, what is inserted, and where the caret ends up. */
public record Completion(String label, String name, String insert, String detail, Kind kind, int caretBack) {
  public enum Kind {
    LOCAL,
    FIELD,
    METHOD,
    TYPE,
    PACKAGE,
    KEYWORD
  }

  /** Items replace the text from {@code replaceStart} to the caret. */
  public record Result(int replaceStart, List<Completion> items) {
    public static final Result EMPTY = new Result(0, List.of());
  }
}
