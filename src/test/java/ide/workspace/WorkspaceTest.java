package ide.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorkspaceTest {
  @TempDir Path dir;

  private void touch(String rel) throws IOException {
    Path p = dir.resolve(rel);
    Files.createDirectories(p.getParent());
    Files.writeString(p, "x");
  }

  private static List<String> names(List<FileNode> nodes) {
    return nodes.stream().map(FileNode::name).toList();
  }

  @Test
  @DisplayName("WSP-1.1 folders are listed before files, by name, ignoring case")
  void order() throws IOException {
    touch("b.txt");
    touch("A.java");
    Files.createDirectories(dir.resolve("src"));
    Files.createDirectories(dir.resolve("docs"));
    assertEquals(List.of("docs", "src", "A.java", "b.txt"), names(FileNode.root(dir).children()));
  }

  @Test
  @DisplayName("WSP-1.2 VCS metadata and Bazel output links are hidden")
  void hidden() throws IOException {
    Files.createDirectories(dir.resolve(".git"));
    touch(".DS_Store");
    Files.createDirectories(dir.resolve("bazel-out"));
    touch("README.md");
    assertEquals(List.of("README.md"), names(FileNode.root(dir).children()));
  }

  @Test
  @DisplayName("WSP-1.3 a folder is read only when expanded")
  void lazy() throws IOException {
    touch("a/b/c/deep.txt");
    touch("x/y.txt");
    List<Path> listed = new ArrayList<>();
    FileNode root = FileNode.root(dir, d -> {
      listed.add(d);
      return FileNode.DISK.list(d);
    });
    assertTrue(listed.isEmpty(), "nothing read before the tree asks");
    List<FileNode> top = root.children();
    assertEquals(List.of(dir.toAbsolutePath().normalize()), listed);
    for (FileNode n : top) assertFalse(n.isLoaded(), n.name() + " must not be read yet");
  }

  @Test
  @DisplayName("WSP-3.1 new and deleted files appear after refresh, expansion kept")
  void refresh() throws IOException {
    touch("keep/inner.txt");
    touch("gone.txt");
    FileNode root = FileNode.root(dir);
    FileNode keep = root.children().get(0);
    keep.children(); // expanded
    Files.delete(dir.resolve("gone.txt"));
    touch("new.txt");
    assertTrue(root.refresh());
    assertEquals(List.of("keep", "new.txt"), names(root.children()));
    assertSame(keep, root.children().get(0), "existing folder keeps its node");
    assertTrue(keep.isLoaded(), "and its loaded children");
  }

  @Test
  @DisplayName("WSP-2.1 file-name matches rank above path matches")
  void fuzzy() {
    List<FuzzyMatcher.Match> ranked =
        FuzzyMatcher.rank("edit", List.of("editor/docs/notes.md", "src/main/Editor.java"), 10);
    assertEquals("src/main/Editor.java", ranked.get(0).path());
    assertEquals(-1, FuzzyMatcher.score("zzz", "src/main/Editor.java"));
  }

  @Test
  @DisplayName("WSP-2.2 generated and dependency folders are not indexed")
  void index() throws IOException {
    touch("node_modules/x/a.js");
    touch("build/out.class");
    touch("target/t.jar");
    touch("src/Main.java");
    touch(".git/config");
    assertEquals(List.of("src/Main.java"), FileIndex.build(dir).relativePaths());
  }
}
