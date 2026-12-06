package ide.java;

import ide.workspace.Ignore;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Maven, Gradle and Bazel builds found in a project's folders, the classpath file each can write, and the command
 * that writes it (JIN-6, D19). AgenticIDE never runs these commands; the user does, in their terminal (D5).
 */
public final class BuildTools {
  /** Written by the commands into the build's output folder; read by the project scan. */
  public static final String CLASSPATH_FILE = "agenticide-classpath.txt";

  public enum Tool {
    MAVEN("Maven"),
    GRADLE("Gradle"),
    BAZEL("Bazel");

    public final String label;

    Tool(String label) {
      this.label = label;
    }
  }

  /** A build file's folder: a Maven module, a Gradle project or a Bazel workspace. */
  public record Build(Tool tool, Path dir) {
    /** Where its exact-classpath command writes: {@code target/}, {@code build/} or {@code bazel-bin/}. */
    public Path classpathFile() {
      return switch (tool) {
        case MAVEN -> dir.resolve("target").resolve(CLASSPATH_FILE);
        case GRADLE -> dir.resolve("build").resolve(CLASSPATH_FILE);
        case BAZEL -> dir.resolve("bazel-bin").resolve(CLASSPATH_FILE);
      };
    }
  }

  /** A command to copy: run {@code text} in a terminal to write the classpath file(s) of the builds under {@code dir}. */
  public record Command(Tool tool, Path dir, String text) {}

  private BuildTools() {}

  /** The builds in {@code workspace}, in folder order, skipping generated and dependency folders (JIN-6.1). */
  public static List<Build> find(Path workspace) {
    Path base = workspace.toAbsolutePath().normalize();
    List<Build> out = new ArrayList<>();
    try {
      Files.walkFileTree(base, new SimpleFileVisitor<>() {
        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) {
          if (!dir.equals(base) && Ignore.skippedInIndex(dir.getFileName().toString())) {
            return FileVisitResult.SKIP_SUBTREE;
          }
          return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes a) {
          Tool t = toolOf(file.getFileName().toString());
          if (t != null) out.add(new Build(t, file.getParent()));
          return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException exc) {
          return FileVisitResult.CONTINUE;
        }
      });
    } catch (IOException ignored) {
      // Partial is fine.
    }
    out.sort(Comparator.comparing(Build::dir).thenComparing(Build::tool));
    return out;
  }

  /** The build a file name marks, or null. */
  static Tool toolOf(String fileName) {
    return switch (fileName) {
      case "pom.xml" -> Tool.MAVEN;
      case "build.gradle", "build.gradle.kts" -> Tool.GRADLE;
      case "MODULE.bazel", "WORKSPACE", "WORKSPACE.bazel" -> Tool.BAZEL;
      default -> null;
    };
  }

  /**
   * The jars a classpath file lists: one per line or {@code :}-separated. Relative paths resolve against
   * {@code dir}, then its {@code bazel-*} links (Bazel prints {@code external/…} relative to its execroot). Only
   * existing jars that are not sources, header jars or the project's own Bazel outputs are kept.
   */
  static List<Path> readClasspathFile(Path file, Path dir) {
    String text;
    try {
      text = Files.readString(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      return List.of();
    }
    List<Path> bazelLinks = new ArrayList<>();
    Set<Path> out = new LinkedHashSet<>();
    for (String entry : text.split("[\\r\\n:]+")) {
      String s = entry.strip();
      if (s.isEmpty() || !s.endsWith(".jar") || s.startsWith("bazel-out/") || s.contains("/bazel-out/")) continue;
      String name = s.substring(s.lastIndexOf('/') + 1);
      if (!JavaProject.isClasspathJar(name) || name.startsWith("header_") || name.endsWith("-hjar.jar")
          || name.endsWith("-ijar.jar")) {
        continue;
      }
      Path p = Path.of(s);
      if (!p.isAbsolute()) {
        if (bazelLinks.isEmpty()) bazelLinks = bazelLinks(dir);
        Path found = dir.resolve(p);
        for (int i = 0; !Files.isRegularFile(found) && i < bazelLinks.size(); i++) found = bazelLinks.get(i).resolve(p);
        p = found;
      }
      if (Files.isRegularFile(p)) out.add(p.normalize());
    }
    return new ArrayList<>(out);
  }

  private static List<Path> bazelLinks(Path dir) {
    List<Path> links = new ArrayList<>();
    try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, "bazel-*")) {
      for (Path p : s) {
        String n = p.getFileName().toString();
        if (!n.equals("bazel-bin") && !n.equals("bazel-out") && !n.equals("bazel-testlogs")) links.add(p);
      }
    } catch (IOException ignored) {
      // No Bazel links.
    }
    links.sort(null);
    return links;
  }

  /** One command per build root (a Maven reactor, a Gradle settings folder, a Bazel workspace), in folder order. */
  public static List<Command> commands(Path workspace, List<Build> builds, Path gradleInitScript) {
    Path ws = workspace.toAbsolutePath().normalize();
    Set<Path> maven = new LinkedHashSet<>();
    Set<Path> gradle = new LinkedHashSet<>();
    Set<Path> bazel = new LinkedHashSet<>();
    List<Path> mavenDirs = builds.stream().filter(b -> b.tool() == Tool.MAVEN).map(Build::dir).toList();
    List<Path> gradleDirs = builds.stream().filter(b -> b.tool() == Tool.GRADLE).map(Build::dir).toList();
    for (Build b : builds) {
      switch (b.tool()) {
        case MAVEN -> maven.add(topmost(b.dir(), mavenDirs));
        case GRADLE -> gradle.add(gradleRoot(ws, b.dir(), gradleDirs));
        case BAZEL -> bazel.add(b.dir());
      }
    }
    List<Command> out = new ArrayList<>();
    // `compile` with the compiler skipped lets sibling modules resolve inside the reactor without building them,
    // so code that doesn't compile still gets its classpath.
    for (Path d : maven) {
      String mvn = Files.isRegularFile(d.resolve("mvnw")) ? "./mvnw" : "mvn";
      out.add(new Command(Tool.MAVEN, d, "cd " + quote(d) + " && " + mvn
          + " -q compile dependency:build-classpath -Dmaven.main.skip=true -Dmdep.includeScope=test"
          + " -Dmdep.outputFile=target/" + CLASSPATH_FILE));
    }
    for (Path d : gradle) {
      String g = Files.isRegularFile(d.resolve("gradlew")) ? "./gradlew" : "gradle";
      out.add(new Command(Tool.GRADLE, d, "cd " + quote(d) + " && " + g + " -q --init-script "
          + quote(gradleInitScript) + " agenticideClasspath"));
    }
    for (Path d : bazel) {
      out.add(new Command(Tool.BAZEL, d, "cd " + quote(d)
          + " && bazel cquery 'deps(//...)' --noimplicit_deps --output=files 2>/dev/null | grep '\\.jar$' > \"$(bazel info"
          + " bazel-bin)/" + CLASSPATH_FILE + "\""));
    }
    return out;
  }

  /** The outermost build folder that contains {@code dir} (Maven runs a multi-module build from its top). */
  private static Path topmost(Path dir, List<Path> dirs) {
    Path best = dir;
    for (Path d : dirs) if (dir.startsWith(d) && d.getNameCount() < best.getNameCount()) best = d;
    return best;
  }

  /** The nearest folder up (within the workspace) with Gradle's settings file or wrapper, as Gradle itself looks. */
  private static Path gradleRoot(Path workspace, Path dir, List<Path> dirs) {
    Path top = topmost(dir, dirs);
    for (Path p = dir; p != null && p.startsWith(workspace); p = p.getParent()) {
      if (Files.isRegularFile(p.resolve("settings.gradle")) || Files.isRegularFile(p.resolve("settings.gradle.kts"))
          || Files.isRegularFile(p.resolve("gradlew"))) {
        return p;
      }
    }
    return top;
  }

  static String quote(Path p) {
    String s = p.toString();
    return s.matches("[\\w@%+=:,./-]+") ? s : "'" + s.replace("'", "'\\''") + "'";
  }

  /** Adds a task to every Java project that writes its compile and test-compile jars; the build files are untouched. */
  static final String GRADLE_INIT_SCRIPT = """
      // Written by AgenticIDE (Code > Exact Java Classpath). Adds the task `agenticideClasspath` to every project:
      // in Java projects it writes the jars the project compiles against to build/agenticide-classpath.txt, which
      // AgenticIDE reads for Java intellisense; elsewhere (Android, Kotlin-only) it does nothing. It changes
      // nothing else.
      allprojects {
          def jars = files()
          def out = layout.buildDirectory.file("agenticide-classpath.txt")
          def java = false
          pluginManager.withPlugin("java") {
              java = true
              jars.from(configurations.named("compileClasspath"), configurations.named("testCompileClasspath"))
          }
          tasks.register("agenticideClasspath") {
              inputs.files(jars)
              outputs.file(out)
              doLast {
                  if (!java) return
                  def f = out.get().asFile
                  f.parentFile.mkdirs()
                  f.text = jars.files.findAll { it.name.endsWith(".jar") }.collect { it.absolutePath }.join("\\n") + "\\n"
              }
          }
      }
      """;

  /** Writes the Gradle init script into {@code dir} (AgenticIDE's cache) and returns its path. */
  public static Path writeGradleInitScript(Path dir) throws IOException {
    Files.createDirectories(dir);
    Path script = dir.resolve("classpath.gradle");
    Path tmp = Files.createTempFile(dir, "classpath", ".tmp");
    Files.writeString(tmp, GRADLE_INIT_SCRIPT, StandardCharsets.UTF_8);
    Files.move(tmp, script, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    return script;
  }
}
