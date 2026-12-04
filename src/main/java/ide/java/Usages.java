package ide.java;

import java.nio.file.Path;
import java.util.List;

/** Find usages result (JIN-5): what was searched and where it is used. {@code target} is null when nothing was at the caret. */
public record Usages(String target, List<Usage> items) {
  /** One usage: the file, the name's offset, its 1-based line and that line's text. */
  public record Usage(Path file, int offset, int line, String lineText) {}

  public static final Usages NONE = new Usages(null, List.of());
}
