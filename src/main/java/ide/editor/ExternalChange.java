package ide.editor;

import java.nio.file.attribute.FileTime;

/** What to do when an open file changed outside the IDE (EDT-5). */
public enum ExternalChange {
  NONE,
  /** Clean buffer, file changed: reload silently. */
  RELOAD,
  /** Unsaved edits and the file changed: ask the user. */
  ASK,
  /** The file is gone: keep the text, mark the tab. */
  DELETED;

  /**
   * @param known modification time the buffer last loaded or saved
   * @param onDisk current modification time, or null if the file no longer exists
   */
  public static ExternalChange decide(boolean dirty, FileTime known, FileTime onDisk, boolean markedDeleted) {
    if (onDisk == null) return markedDeleted ? NONE : DELETED;
    if (onDisk.equals(known) && !markedDeleted) return NONE;
    return dirty ? ASK : RELOAD;
  }
}
