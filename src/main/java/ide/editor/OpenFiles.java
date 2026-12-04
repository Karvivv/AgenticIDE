package ide.editor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Open tabs by file, so opening an open file focuses its tab instead of making another (EDT-1.4). */
public final class OpenFiles<T> {
  private final Map<Path, T> byPath = new LinkedHashMap<>();

  public static Path key(Path p) {
    return p.toAbsolutePath().normalize();
  }

  public record Opened<T>(T tab, boolean created) {}

  public <E extends Exception> Opened<T> openOrFocus(Path path, ThrowingFunction<Path, T, E> create) throws E {
    Path k = key(path);
    T existing = byPath.get(k);
    if (existing != null) return new Opened<>(existing, false);
    T tab = create.apply(k);
    byPath.put(k, tab);
    return new Opened<>(tab, true);
  }

  public Optional<T> get(Path path) {
    return Optional.ofNullable(byPath.get(key(path)));
  }

  public void remove(Path path) {
    byPath.remove(key(path));
  }

  public List<T> all() {
    return new ArrayList<>(byPath.values());
  }

  public int size() {
    return byPath.size();
  }

  @FunctionalInterface
  public interface ThrowingFunction<A, R, E extends Exception> {
    R apply(A a) throws E;
  }

}
