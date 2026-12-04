package ide.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * What to open at launch (WSP-1.4): a folder, or a file and its folder. Without arguments, the last folder; null
 * means "ask", because a Finder launch has no useful current directory.
 */
public record LaunchTarget(Path workspace, Path file) {
  public static LaunchTarget parse(List<String> args, Path cwd, Path lastWorkspace) {
    for (String a : args) {
      if (a.startsWith("-")) continue;
      Path p = cwd.resolve(a).toAbsolutePath().normalize();
      if (Files.isRegularFile(p)) return new LaunchTarget(p.getParent(), p);
      if (Files.isDirectory(p)) return new LaunchTarget(p, null);
    }
    if (lastWorkspace != null && Files.isDirectory(lastWorkspace)) return new LaunchTarget(lastWorkspace, null);
    return new LaunchTarget(null, null);
  }
}
