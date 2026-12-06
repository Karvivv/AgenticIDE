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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Source roots and jars found on disk; nothing is built or downloaded (JIN-1, D5). Library jars come from a
 * classpath file the user's build wrote, or are guessed from Maven's or Gradle's cache by import (JIN-6, D19).
 */
public final class JavaProject {
  public static final int MAX_JARS = 5000;
  private static final Pattern PACKAGE = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");
  private static final Pattern COMMENTS = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\n]*");

  private final Path root;
  private final List<Path> sourceRoots;
  private final List<Path> classpath;
  private List<BuildTools.Build> builds = List.of();
  private Map<Path, Long> classpathFiles = Map.of();
  private String classpathSource;

  JavaProject(Path root, List<Path> sourceRoots, List<Path> classpath) {
    this.root = root;
    this.sourceRoots = List.copyOf(sourceRoots);
    this.classpath = List.copyOf(classpath);
  }

  /** The Maven, Gradle and Bazel builds in the project (JIN-6.1). */
  public List<BuildTools.Build> builds() {
    return builds;
  }

  /** Where the library jars came from, for the status bar; null when no build was found. */
  public String classpathSource() {
    return classpathSource;
  }

  /** True when a build's classpath file appeared, changed or went away since the scan (JIN-6.6). */
  public boolean classpathFilesChanged() {
    for (Map.Entry<Path, Long> e : classpathFiles.entrySet()) {
      if (stamp(e.getKey()) != e.getValue()) return true;
    }
    return false;
  }

  private static long stamp(Path f) {
    try {
      return Files.getLastModifiedTime(f).toMillis();
    } catch (IOException e) {
      return -1;
    }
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
    return scan(workspace, JarCache.Roots.defaults());
  }

  static JavaProject scan(Path workspace, JarCache.Roots caches) {
    Path base = workspace.toAbsolutePath().normalize();
    Set<Path> roots = new TreeSet<>();
    Set<Path> jars = new LinkedHashSet<>();
    Set<Path> seenDirs = new HashSet<>();
    Set<String> ownPackages = new HashSet<>();
    List<Path> javaFiles = new ArrayList<>();
    List<BuildTools.Build> builds = new ArrayList<>();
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
              BuildTools.Tool tool = BuildTools.toolOf(name);
              if (tool != null) builds.add(new BuildTools.Build(tool, file.getParent()));
              if (name.endsWith(".java") && !name.equals("module-info.java")) {
                Path dir = file.getParent();
                javaFiles.add(file);
                if (seenDirs.add(dir)) {
                  String pkg = readPackage(file);
                  if (pkg != null) ownPackages.add(pkg);
                  roots.add(rootFor(dir, pkg));
                }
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
    builds.sort(Comparator.comparing((BuildTools.Build b) -> b.dir()).thenComparing(BuildTools.Build::tool));
    Map<Path, Long> files = new LinkedHashMap<>();
    List<Path> listed = new ArrayList<>();
    for (BuildTools.Build b : builds) {
      Path f = b.classpathFile();
      if (files.containsKey(f)) continue;
      files.put(f, stamp(f));
      if (files.get(f) >= 0) listed.addAll(BuildTools.readClasspathFile(f, b.dir()));
    }
    String source = null;
    if (!roots.isEmpty()) {
      if (files.values().stream().anyMatch(t -> t >= 0)) {
        // The build's own list is exact (JIN-6.4): no guessing.
        for (Path j : listed) if (jars.size() < MAX_JARS) jars.add(j);
        source = "from the build's classpath file";
      } else {
        addBazelExternalJars(base, jars);
        source = guess(builds, javaFiles, ownPackages, caches, jars);
      }
    }
    JavaProject p = new JavaProject(base, new ArrayList<>(roots), new ArrayList<>(jars));
    p.builds = List.copyOf(builds);
    p.classpathFiles = files;
    p.classpathSource = source;
    return p;
  }

  /** Adds jars from Maven's and Gradle's caches for the packages the project imports (JIN-6.2, 6.3). */
  private static String guess(
      List<BuildTools.Build> builds, List<Path> javaFiles, Set<String> own, JarCache.Roots caches, Set<Path> jars) {
    boolean maven = builds.stream().anyMatch(b -> b.tool() == BuildTools.Tool.MAVEN);
    boolean gradle = builds.stream().anyMatch(b -> b.tool() == BuildTools.Tool.GRADLE);
    if (!maven && !gradle) return builds.isEmpty() ? null : "from Bazel's external folder";
    Set<String> wanted = new HashSet<>();
    for (Path f : javaFiles) wanted.addAll(JarCache.importedPackages(head(f, 32 * 1024)));
    wanted.removeAll(own);
    wanted.removeAll(JarCache.jdkPackages());
    List<String> from = new ArrayList<>();
    int before = jars.size();
    if (gradle) {
      addGuess(JarCache.gradle(caches), wanted, jars);
      from.add("Gradle's");
    }
    if (maven) {
      addGuess(JarCache.maven(caches), wanted, jars);
      from.add("Maven's");
    }
    return (jars.size() - before) + " guessed from " + String.join(" and ", from) + " cache";
  }

  private static void addGuess(JarCache cache, Set<String> wanted, Set<Path> jars) {
    for (Path j : JarCache.pick(cache.load(), cache.poms, wanted)) if (jars.size() < MAX_JARS) jars.add(j);
  }

  private static String head(Path file, int max) {
    byte[] b = new byte[max];
    try (InputStream in = Files.newInputStream(file)) {
      int n = in.readNBytes(b, 0, max);
      return new String(b, 0, n, StandardCharsets.UTF_8);
    } catch (IOException e) {
      return "";
    }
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
