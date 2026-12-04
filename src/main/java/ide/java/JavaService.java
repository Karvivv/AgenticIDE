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

  private JavaAnalyzer analyzer() {
    if (analyzer == null && unavailable == null) {
      if (!JavaAnalyzer.available()) {
        unavailable = "Java intellisense needs a JDK 21+ (this is a JRE)";
        status.accept(unavailable);
        return null;
      }
      status.accept("Indexing Java sources…");
      long t0 = System.nanoTime();
      JavaProject project = JavaProject.scan(workspace);
      analyzer = new JavaAnalyzer(project);
      status.accept(
          "Java: " + project.sourceRoots().size() + " source roots, " + project.classpath().size() + " jars ("
              + (System.nanoTime() - t0) / 1_000_000 + " ms)");
    }
    return analyzer;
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

  @Override
  public void close() {
    queue.close();
  }
}
