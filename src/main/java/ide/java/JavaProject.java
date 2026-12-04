package ide.java;

import ide.workspace.Ignore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Source roots and jars found on disk; nothing is built or downloaded (JIN-1, D5). */
public final class JavaProject {
  public static final int MAX_JARS = 5000;
  private static final Pattern PACKAGE = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");
  private static final Pattern COMMENTS = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\n]*");

  private final Path root;
  private final List<Path> sourceRoots;
  private final List<Path> classpath;

  JavaProject(Path root, List<Path> sourceRoots, List<Path> classpath) {
    this.root = root;
    this.sourceRoots = List.copyOf(sourceRoots);
    this.classpath = List.copyOf(classpath);
  }

  public Path root() {
    return root;
  }

  public List<Path> sourceRoots() {
    return sourceRoots;
  }

  public List<Path> classpath() {
    return classpath;
  }

  public boolean hasJava() {
    return !sourceRoots.isEmpty();
  }

  public static JavaProject scan(Path workspace) {
    Path base = workspace.toAbsolutePath().normalize();
    Set<Path> roots = new TreeSet<>();
    Set<Path> jars = new LinkedHashSet<>();
    Set<Path> seenDirs = new HashSet<>();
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
              String name = file.getFileName().toString();
              if (name.endsWith(".java") && !name.equals("module-info.java")) {
                Path dir = file.getParent();
                if (seenDirs.add(dir)) roots.add(rootFor(dir, readPackage(file)));
              } else if (isClasspathJar(name) && jars.size() < MAX_JARS) {
                jars.add(file);
              }
              return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
              return FileVisitResult.CONTINUE;
            }
          });
    } catch (IOException ignored) {
      // Partial project is fine.
    }
    if (!roots.isEmpty()) addBazelExternalJars(base, jars);
    return new JavaProject(base, new ArrayList<>(roots), new ArrayList<>(jars));
  }

  static boolean isClasspathJar(String name) {
    return name.endsWith(".jar") && !name.endsWith("-sources.jar") && !name.endsWith("-src.jar")
        && !name.endsWith("-javadoc.jar");
  }

  /** Jars Bazel already downloaded, via the bazel-<name>/external convenience symlink (design: JIN-1). */
  private static void addBazelExternalJars(Path base, Set<Path> jars) {
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(base, "bazel-*")) {
      for (Path link : entries) {
        Path external = link.resolve("external");
        if (!Files.isDirectory(external)) continue;
        Files.walkFileTree(
            external,
            EnumSet.of(FileVisitOption.FOLLOW_LINKS),
            12,
            new SimpleFileVisitor<>() {
              @Override
              public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                String name = file.getFileName().toString();
                if (attrs.isRegularFile() && isClasspathJar(name) && !name.startsWith("header_")
                    && !name.endsWith("-hjar.jar") && !name.endsWith("-ijar.jar")) {
                  jars.add(file);
                }
                return jars.size() >= MAX_JARS ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
              }

              @Override
              public FileVisitResult visitFileFailed(Path file, IOException exc) {
                return FileVisitResult.CONTINUE;
              }
            });
      }
    } catch (IOException ignored) {
      // No Bazel output yet.
    }
  }

  static Path rootFor(Path dir, String pkg) {
    if (pkg == null || pkg.isEmpty()) return dir;
    String[] parts = pkg.split("\\.");
    Path p = dir;
    for (int i = parts.length - 1; i >= 0; i--) {
      if (p == null || p.getFileName() == null || !p.getFileName().toString().equals(parts[i])) return dir;
      p = p.getParent();
    }
    return p == null ? dir : p;
  }

  static String readPackage(Path file) {
    byte[] head = new byte[8192];
    int n;
    try (InputStream in = Files.newInputStream(file)) {
      n = in.readNBytes(head, 0, head.length);
    } catch (IOException e) {
      return null;
    }
    String text = COMMENTS.matcher(new String(head, 0, n, StandardCharsets.UTF_8)).replaceAll(" ");
    Matcher m = PACKAGE.matcher(text);
    return m.find() ? m.group(1) : null;
  }
}
