package ide.app;

import java.nio.file.Path;
import java.util.Collection;

/** Where a folder the user opens should go (WSP-5.1, WSP-5.2, D12). UI-free so it can be tested. */
final class FolderOpening {
  enum Where {
    /** Replace the project in the current window. */
    THIS,
    /** Open a new window. */
    NEW,
    /** Ask "This Window / New Window". */
    ASK,
    /** Already open in another window: bring that one forward. */
    FOCUS
  }

  /** Preference values for a remembered answer. */
  static final String REMEMBER_THIS = "this";
  static final String REMEMBER_NEW = "new";

  private FolderOpening() {}

  /**
   * @param current the current window's folder, or null when it has none
   * @param elsewhere the folders open in the other windows
   * @param remembered {@link #REMEMBER_THIS}, {@link #REMEMBER_NEW} or null (ask)
   */
  static Where decide(Path folder, Path current, Collection<Path> elsewhere, String remembered) {
    Path f = folder.toAbsolutePath().normalize();
    if (elsewhere.contains(f)) return Where.FOCUS;
    if (current == null || current.equals(f)) return Where.THIS;
    if (REMEMBER_THIS.equals(remembered)) return Where.THIS;
    if (REMEMBER_NEW.equals(remembered)) return Where.NEW;
    return Where.ASK;
  }
}
