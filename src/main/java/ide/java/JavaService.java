package ide.java;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Java intellisense for one workspace. The project scan and javac start only when the first Java file asks
 * (non-Java projects never pay, JIN-1.3). Results are delivered on {@code deliver} (the EDT in the app).
 */
public final class JavaService implements AutoCloseable {
  private final Path workspace;
  private final Executor deliver;
  private final AnalysisQueue queue = new AnalysisQueue();
  private JavaAnalyzer analyzer; // analysis thread only
  private JavaProject project; // analysis thread only
  private long checkedFilesAt; // analysis thread only
  private volatile boolean loaded;
  private volatile String unavailable;
  private volatile Consumer<String> status = s -> {};

  public JavaService(Path workspace, Executor deliver) {
    this.workspace = workspace;
    this.deliver = deliver;
  }

  public void onStatus(Consumer<String> status) {
    this.status = status;
  }

  /** Null when intellisense works; otherwise why not (e.g. running on a JRE). */
  public String unavailableReason() {
    return unavailable;
  }

  /** How often a build's classpath file is checked for changes (JIN-6.6). */
  static final long CLASSPATH_CHECK_MILLIS = 2000;

  private JavaAnalyzer analyzer() {
    long now = System.currentTimeMillis();
    if (analyzer != null && now - checkedFilesAt >= CLASSPATH_CHECK_MILLIS) {
      checkedFilesAt = now;
      if (project.classpathFilesChanged()) {
        closeAnalyzer(); // a build wrote its classpath file: rescan with it
      }
    }
    if (analyzer == null && unavailable == null) {
      if (!JavaAnalyzer.available()) {
        unavailable = "Java intellisense needs a JDK 21+ (this is a JRE)";
        status.accept(unavailable);
        return null;
      }
      status.accept("Indexing Java sources…");
      long t0 = System.nanoTime();
      project = JavaProject.scan(workspace);
      analyzer = new JavaAnalyzer(project);
      checkedFilesAt = now;
      loaded = true;
      status.accept(statusLine(project, (System.nanoTime() - t0) / 1_000_000));
    }
    return analyzer;
  }

  static String statusLine(JavaProject p, long millis) {
    String line = "Java: " + p.sourceRoots().size() + " source roots, " + p.classpath().size() + " jars";
    String source = p.classpathSource();
    if (source != null && source.contains("guessed")) {
      line += " (" + source + "; for exact versions: Code ▸ Exact Java Classpath…)";
    } else if (source != null) {
      line += " " + source;
    }
    return line + " · " + millis + " ms";
  }

  private void closeAnalyzer() {
    if (analyzer != null) {
      try {
        analyzer.close();
      } catch (java.io.IOException ignored) {
        // Closing only drops caches.
      }
      analyzer = null;
      project = null;
    }
  }

  public void problems(Object key, Path file, String text, Consumer<List<Problem>> onResult) {
    queue.submit(
        "problems:" + key,
        () -> {
          JavaAnalyzer a = analyzer();
          return a == null ? List.<Problem>of() : a.problems(file, text);
        },
        onResult,
        deliver);
  }

  public void complete(Object key, Path file, String text, int offset, Consumer<Completion.Result> onResult) {
    queue.submit(
        "complete:" + key,
        () -> {
          JavaAnalyzer a = analyzer();
          return a == null ? Completion.Result.EMPTY : a.complete(file, text, offset);
        },
        onResult,
        deliver);
  }

  public void definition(Object key, Path file, String text, int offset, Consumer<Definition> onResult) {
    queue.submit(
        "definition:" + key,
        () -> {
          JavaAnalyzer a = analyzer();
          return a == null ? new Definition.None() : a.definition(file, text, offset);
        },
        onResult,
        deliver);
  }

  public void usages(Path file, String text, int offset, Consumer<Usages> onResult) {
    queue.submit(
        "usages",
        () -> {
          JavaAnalyzer a = analyzer();
          return a == null ? Usages.NONE : a.usages(file, text, offset);
        },
        onResult,
        deliver);
  }

  /** True while the analyser (javac, the project scan) is loaded. */
  public boolean isLoaded() {
    return loaded;
  }

  /**
   * Releases the analyser to give its memory back (PRF-1.5); the next request rebuilds it. Runs on the analysis
   * thread, after anything already queued.
   */
  public void release() {
    if (!loaded) return;
    queue.submit(
        "release",
        () -> {
          closeAnalyzer();
          loaded = false;
          return Boolean.TRUE;
        },
        r -> {},
        Runnable::run);
  }

  /** When an idle window should release its analyser (PRF-1.5, D12). */
  public static final long IDLE_RELEASE_MILLIS = 10 * 60 * 1000;

  public static boolean idleReleaseDue(boolean active, long lastActiveMillis, long nowMillis) {
    return !active && nowMillis - lastActiveMillis >= IDLE_RELEASE_MILLIS;
  }

  @Override
  public void close() {
    queue.close();
  }
}
