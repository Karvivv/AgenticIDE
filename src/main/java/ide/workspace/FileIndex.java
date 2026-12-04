package ide.workspace;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/** The files quick open searches: everything except ignored, generated and dependency folders (WSP-2.2). */
public final class FileIndex {
  public static final int MAX_FILES = 200_000;

  private final Path root;
  private final List<String> relativePaths;

  private FileIndex(Path root, List<String> relativePaths) {
    this.root = root;
    this.relativePaths = relativePaths;
  }

  public static FileIndex build(Path root) {
    Path base = root.toAbsolutePath().normalize();
    List<String> out = new ArrayList<>();
    try {
      Files.walkFileTree(
          base,
          new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
              if (!dir.equals(base) && Ignore.skippedInIndex(dir.getFileName().toString())) {
                return FileVisitResult.SKIP_SUBTREE;
              }
              return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
              if (!attrs.isRegularFile() || Ignore.skippedInIndex(file.getFileName().toString())) {
                return FileVisitResult.CONTINUE;
              }
              out.add(base.relativize(file).toString().replace('\\', '/'));
              return out.size() >= MAX_FILES ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
              return FileVisitResult.CONTINUE;
            }
          });
    } catch (IOException ignored) {
      // Partial index is fine.
    }
    return new FileIndex(base, List.copyOf(out));
  }

  public Path root() {
    return root;
  }

  public List<String> relativePaths() {
    return relativePaths;
  }

  public Path resolve(String relative) {
    return root.resolve(relative);
  }
}
