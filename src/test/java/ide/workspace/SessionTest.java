package ide.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionTest {
  @TempDir Path dir;

  @Test
  @DisplayName("WSP-1.5 recent folders: newest first, no duplicates, at most 10, missing ones hidden")
  void recent() throws IOException {
    Path a = Files.createDirectories(dir.resolve("A"));
    Path b = Files.createDirectories(dir.resolve("B"));
    Path c = Files.createDirectories(dir.resolve("C"));
    List<Path> list = new ArrayList<>();
    for (Path p : List.of(a, b, c, a)) list = RecentFolders.add(list, p);
    assertEquals(List.of(a, c, b), list);
    assertEquals(list, RecentFolders.decode(RecentFolders.encode(list)), "survives storing");

    for (int i = 0; i < 15; i++) list = RecentFolders.add(list, dir.resolve("f" + i));
    assertEquals(RecentFolders.MAX, list.size());
    assertEquals(dir.resolve("f14"), list.get(0));

    Files.delete(b);
    assertEquals(List.of(a, c), RecentFolders.existing(List.of(a, b, c)));
    assertEquals(List.of(), RecentFolders.decode(null));
  }

  @Test
  @DisplayName("WSP-1.6 the last session comes back: tabs in order, carets, selection; deleted files skipped")
  void session() throws IOException {
    Path a = Files.writeString(dir.resolve("A.java"), "class A {}");
    Path readme = Files.writeString(dir.resolve("README.md"), "# hi");
    Path gone = Files.writeString(dir.resolve("Gone.java"), "class Gone {}");
    Session saved = new Session(
        List.of(new Session.Tab(a, 120), new Session.Tab(gone, 5), new Session.Tab(readme, 0)), 2);
    String stored = saved.encode();
    Files.delete(gone);

    Session back = Session.decode(stored).existing();
    assertEquals(List.of(new Session.Tab(a, 120), new Session.Tab(readme, 0)), back.tabs());
    assertEquals(1, back.selected(), "README.md is still the selected tab");

    assertEquals(0, Session.decode(new Session(List.of(new Session.Tab(a, 1), new Session.Tab(gone, 2)), 1)
        .encode()).existing().selected(), "selected file gone: the first tab is selected");
    assertEquals(Session.EMPTY, Session.decode(null));
    assertEquals(Session.EMPTY, Session.decode("garbage"));

    List<Session.Tab> many = new ArrayList<>();
    for (int i = 0; i < 100; i++) many.add(new Session.Tab(dir.resolve("x".repeat(150) + i), 0));
    String big = new Session(many, 0).encode();
    assertEquals(true, big.length() <= 8192, "fits a preferences value: " + big.length());
  }
}
