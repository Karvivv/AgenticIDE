package ide.workspace;

import java.io.File;
import java.nio.file.Path;
import javax.swing.text.Element;

/** Paths and {@code path:line} references to copy and paste into other tools such as Claude Code (EDT-6, WSP-4). */
public final class PathRefs {
  private PathRefs() {}

  public static String absolute(Path file) {
    return file.toAbsolutePath().normalize().toString();
  }

  /** Workspace-relative with '/' separators; the absolute path when the file is outside the workspace. */
  public static String relative(Path workspace, Path file) {
    Path f = file.toAbsolutePath().normalize();
    if (workspace == null) return f.toString();
    Path ws = workspace.toAbsolutePath().normalize();
    if (!f.startsWith(ws) || f.equals(ws)) return f.toString();
    return ws.relativize(f).toString().replace(File.separatorChar, '/');
  }

  /** {@code path:line}, or {@code path:first-last} for a selection over several lines (lines are 1-based). */
  public static String reference(Path workspace, Path file, int firstLine, int lastLine) {
    String p = relative(workspace, file);
    return firstLine >= lastLine ? p + ":" + firstLine : p + ":" + firstLine + "-" + lastLine;
  }

  /**
   * The reference for a caret or selection [{@code start}, {@code end}) in a document. A selection that ends at
   * the start of a line doesn't include that line.
   */
  public static String reference(Path workspace, Path file, Element root, int start, int end) {
    int s = Math.min(start, end);
    int e = Math.max(start, end);
    int first = root.getElementIndex(s);
    int last = root.getElementIndex(e);
    if (e > s && last > first && root.getElement(last).getStartOffset() == e) last--;
    return reference(workspace, file, first + 1, last + 1);
  }
}
