package ide.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * What to open at launch (WSP-1.4, WSP-5.3): with a path argument, that folder (or a file and its folder) in one
 * window. Without one, every window that was open at quit (oldest first, so the last one ends up in front), else
 * the last folder. An empty list means "ask", because a Finder launch has no useful current directory.
 */
public record LaunchTarget(List<Path> workspaces, Path file) {
  /** The folder of the front window, or null. */
  public Path workspace() {
    return workspaces.isEmpty() ? null : workspaces.get(workspaces.size() - 1);
  }

  public static LaunchTarget parse(List<String> args, Path cwd, Path lastWorkspace) {
    return parse(args, cwd, List.of(), lastWorkspace);
  }

  public static LaunchTarget parse(List<String> args, Path cwd, List<Path> openAtQuit, Path lastWorkspace) {
    for (String a : args) {
      if (a.startsWith("-")) continue;
      Path p = cwd.resolve(a).toAbsolutePath().normalize();
      if (Files.isRegularFile(p)) return new LaunchTarget(List.of(p.getParent()), p);
      if (Files.isDirectory(p)) return new LaunchTarget(List.of(p), null);
    }
    List<Path> windows = openAtQuit.stream().filter(Files::isDirectory).distinct().toList();
    if (!windows.isEmpty()) return new LaunchTarget(windows, null);
    if (lastWorkspace != null && Files.isDirectory(lastWorkspace)) return new LaunchTarget(List.of(lastWorkspace), null);
    return new LaunchTarget(List.of(), null);
  }
}
