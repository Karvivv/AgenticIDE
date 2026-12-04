package ide.workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A folder's last session (WSP-1.6): its open files in tab order, each with its caret, and which one was
 * selected. Stored as one short string per folder, so it fits a preferences value.
 */
public record Session(List<Tab> tabs, int selected) {
  public record Tab(Path file, int caret) {}

  /** Preferences values are limited to 8 KB; keep the first tabs that fit. */
  static final int MAX_CHARS = 8000;
  public static final int MAX_TABS = 30;

  public static final Session EMPTY = new Session(List.of(), -1);

  public String encode() {
    StringBuilder s = new StringBuilder().append(selected).append('\n');
    for (int i = 0; i < tabs.size() && i < MAX_TABS; i++) {
      String line = tabs.get(i).caret() + "\t" + tabs.get(i).file().toAbsolutePath().normalize() + "\n";
      if (s.length() + line.length() > MAX_CHARS) break;
      s.append(line);
    }
    return s.toString();
  }

  public static Session decode(String s) {
    if (s == null || s.isBlank()) return EMPTY;
    String[] lines = s.split("\n");
    int selected;
    try {
      selected = Integer.parseInt(lines[0].strip());
    } catch (NumberFormatException e) {
      return EMPTY;
    }
    List<Tab> tabs = new ArrayList<>();
    for (int i = 1; i < lines.length; i++) {
      int tab = lines[i].indexOf('\t');
      if (tab < 0) continue;
      try {
        tabs.add(new Tab(Path.of(lines[i].substring(tab + 1)), Math.max(0, Integer.parseInt(lines[i].substring(0, tab)))));
      } catch (RuntimeException ignored) {
        // A damaged line: skip it.
      }
    }
    return new Session(tabs, selected);
  }

  /**
   * The tabs whose files still exist, with {@code selected} pointing at the same file as before (or the first
   * tab when that one is gone).
   */
  public Session existing() {
    Path sel = selected >= 0 && selected < tabs.size() ? tabs.get(selected).file() : null;
    List<Tab> kept = tabs.stream().filter(t -> Files.isRegularFile(t.file())).toList();
    int idx = -1;
    for (int i = 0; i < kept.size(); i++) if (kept.get(i).file().equals(sel)) idx = i;
    return new Session(kept, idx < 0 && !kept.isEmpty() ? 0 : idx);
  }
}
