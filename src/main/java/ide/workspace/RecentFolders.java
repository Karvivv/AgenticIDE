package ide.workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Recently opened folders (WSP-1.5): newest first, no duplicates, at most {@link #MAX}; stored as one string. */
public final class RecentFolders {
  public static final int MAX = 10;

  private RecentFolders() {}

  /** {@code list} with {@code folder} moved (or added) to the front, capped at {@link #MAX}. */
  public static List<Path> add(List<Path> list, Path folder) {
    Path f = folder.toAbsolutePath().normalize();
    List<Path> out = new ArrayList<>();
    out.add(f);
    for (Path p : list) if (!p.equals(f) && out.size() < MAX) out.add(p);
    return out;
  }

  /** The folders that still exist, in order. */
  public static List<Path> existing(List<Path> list) {
    return list.stream().filter(Files::isDirectory).toList();
  }

  public static String encode(List<Path> list) {
    StringBuilder s = new StringBuilder();
    for (Path p : list) s.append(p).append('\n');
    return s.toString();
  }

  public static List<Path> decode(String s) {
    List<Path> out = new ArrayList<>();
    if (s == null) return out;
    for (String line : s.split("\n")) {
      if (line.isBlank()) continue;
      try {
        out.add(Path.of(line).toAbsolutePath().normalize());
      } catch (RuntimeException ignored) {
        // Not a path on this system: drop it.
      }
    }
    return out;
  }
}
