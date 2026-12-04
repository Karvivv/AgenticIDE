package ide.java;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.concurrent.Executor;

/**
 * One low-priority background thread for all analysis. Per key, the newest request wins: older ones are skipped
 * if not started and their results dropped if they finish late (JIN-4.3).
 */
public final class AnalysisQueue implements AutoCloseable {
  private final ExecutorService exec =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "java-analysis");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
          });
  private final AtomicLong generation = new AtomicLong();
  private final Map<Object, Long> latest = new ConcurrentHashMap<>();

  /** Runs {@code work} in the background; {@code onResult} runs on {@code deliver} if still the newest for key. */
  public <T> void submit(Object key, Callable<T> work, Consumer<T> onResult, Executor deliver) {
    long g = generation.incrementAndGet();
    latest.put(key, g);
    exec.execute(
        () -> {
          if (latest.get(key) != g) return;
          T result;
          try {
            result = work.call();
          } catch (Throwable t) {
            return;
          }
          deliver.execute(
              () -> {
                if (latest.get(key) == g) onResult.accept(result);
              });
        });
  }

  /** Runs a task on the analysis thread, in order with analyses (used to build the project model first). */
  public void run(Runnable r) {
    exec.execute(r);
  }

  @Override
  public void close() {
    exec.shutdownNow();
    try {
      exec.awaitTermination(1, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
