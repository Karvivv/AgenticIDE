package ide.workspace;

import java.util.Set;

/** Which folder entries the tree hides and which the quick-open index and Java scan skip (design: Ignore rules). */
public final class Ignore {
  private static final Set<String> HIDDEN = Set.of(".git", ".hg", ".svn", ".DS_Store");
  private static final Set<String> GENERATED =
      Set.of("node_modules", "build", "target", "out", "dist", ".gradle", ".idea", "__pycache__");

  private Ignore() {}

  /** VCS metadata and Bazel's output symlinks (bazel-bin, bazel-out, bazel-<name>). */
  public static boolean hiddenInTree(String name) {
    return HIDDEN.contains(name) || name.startsWith("bazel-");
  }

  /** Also generated and dependency folders: not worth indexing or scanning. */
  public static boolean skippedInIndex(String name) {
    return hiddenInTree(name) || GENERATED.contains(name);
  }
}
