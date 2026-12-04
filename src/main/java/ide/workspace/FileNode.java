package ide.workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** A file or folder in the tree. A folder reads its children from disk only when first asked (WSP-1.3). */
public final class FileNode {
  /** Lists a folder's entries; replaceable in tests to count disk reads. */
  public interface Lister {
    List<Path> list(Path dir) throws IOException;
  }

  public static final Lister DISK =
      dir -> {
        try (Stream<Path> s = Files.list(dir)) {
          return s.toList();
        }
      };

  static final Comparator<FileNode> ORDER =
      Comparator.comparing((FileNode n) -> !n.directory)
          .thenComparing(n -> n.name, String.CASE_INSENSITIVE_ORDER)
          .thenComparing(n -> n.name);

  private final FileNode parent;
  private final Path path;
  private final String name;
  private final boolean directory;
  private final Lister lister;
  private List<FileNode> children; // null until loaded

  private FileNode(FileNode parent, Path path, boolean directory, Lister lister) {
    this.parent = parent;
    this.path = path;
    Path fileName = path.getFileName();
    this.name = fileName == null ? path.toString() : fileName.toString();
    this.directory = directory;
    this.lister = lister;
  }

  public static FileNode root(Path dir) {
    return root(dir, DISK);
  }

  public static FileNode root(Path dir, Lister lister) {
    return new FileNode(null, dir.toAbsolutePath().normalize(), true, lister);
  }

  public List<FileNode> children() {
    if (!directory) return List.of();
    if (children == null) children = load();
    return children;
  }

  public boolean isLoaded() {
    return children != null;
  }

  /**
   * Re-reads a loaded folder (WSP-3.1). Children that still exist keep their node, so their loaded state and the
   * tree's expansion survive. Returns true if the listing changed.
   */
  public boolean refresh() {
    if (children == null) return false;
    Map<Path, FileNode> old = new HashMap<>();
    for (FileNode c : children) old.put(c.path, c);
    List<FileNode> fresh = load();
    boolean changed = fresh.size() != children.size();
    List<FileNode> merged = new ArrayList<>(fresh.size());
    for (FileNode f : fresh) {
      FileNode kept = old.get(f.path);
      if (kept != null && kept.directory == f.directory) {
        merged.add(kept);
      } else {
        merged.add(f);
        changed = true;
      }
    }
    children = merged;
    return changed;
  }

  /** Visits this node and every loaded descendant folder, parents first. */
  public void forEachLoadedFolder(Consumer<FileNode> action) {
    if (children == null) return;
    action.accept(this);
    for (FileNode c : List.copyOf(children)) c.forEachLoadedFolder(action);
  }

  private List<FileNode> load() {
    List<Path> entries;
    try {
      entries = lister.list(path);
    } catch (IOException | RuntimeException e) {
      return new ArrayList<>();
    }
    List<FileNode> out = new ArrayList<>(entries.size());
    for (Path p : entries) {
      Path fn = p.getFileName();
      if (fn == null || Ignore.hiddenInTree(fn.toString())) continue;
      out.add(new FileNode(this, p, Files.isDirectory(p), lister));
    }
    out.sort(ORDER);
    return out;
  }

  public FileNode parent() {
    return parent;
  }

  public Path path() {
    return path;
  }

  public String name() {
    return name;
  }

  public boolean isDirectory() {
    return directory;
  }

  @Override
  public String toString() {
    return name;
  }
}
