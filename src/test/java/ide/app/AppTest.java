package ide.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppTest {
  @TempDir Path dir;

  @Test
  @DisplayName("WSP-1.4 launching with a file opens its folder and the file; folder; nothing")
  void launchTarget() throws IOException {
    Path file = Files.writeString(dir.resolve("A.java"), "class A {}");
    Path other = Files.createDirectories(dir.resolve("other"));

    LaunchTarget withFile = LaunchTarget.parse(List.of("A.java"), dir, null);
    assertEquals(dir.toAbsolutePath().normalize(), withFile.workspace());
    assertEquals(file.toAbsolutePath().normalize(), withFile.file());

    LaunchTarget withDir = LaunchTarget.parse(List.of("--flag", other.toString()), dir, null);
    assertEquals(other.toAbsolutePath().normalize(), withDir.workspace());
    assertNull(withDir.file());

    assertEquals(other, LaunchTarget.parse(List.of(), dir, other).workspace(), "nothing: last folder");
    assertNull(LaunchTarget.parse(List.of(), dir, dir.resolve("missing")).workspace(), "nothing and no last: ask");
  }

  @Test
  @DisplayName("PRF-1.1 the launcher keeps the JVM small")
  void launcherFlags() throws IOException {
    String installer = Files.readString(Path.of("packaging/install.sh"));
    for (String flag :
        List.of("-XX:+UseSerialGC", "-Xmx512m", "-XX:MaxHeapFreeRatio=30", "-XX:MinHeapFreeRatio=10",
            "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=")) {
      assertTrue(installer.contains(flag), "launcher is missing " + flag);
    }
  }

  @Test
  @DisplayName("PLT-3.1 the icon is drawn at every size macOS needs")
  void icon() throws IOException {
    Path set = dir.resolve("AgenticIDE.iconset");
    AppIcon.writeIconset(set.toFile());
    try (var files = Files.list(set)) {
      List<String> names = files.map(p -> p.getFileName().toString()).sorted().toList();
      assertEquals(10, names.size(), names.toString());
      assertTrue(names.contains("icon_16x16.png") && names.contains("icon_512x512@2x.png"), names.toString());
    }
    for (int size : new int[] {16, 64, 1024}) {
      java.awt.image.BufferedImage img = AppIcon.render(size);
      assertEquals(size, img.getWidth());
      assertEquals(size, img.getHeight());
      assertEquals(0, img.getRGB(0, 0) >>> 24, "transparent corner at " + size);
      assertEquals(255, img.getRGB(size / 2, size / 2) >>> 24, "opaque middle at " + size);
    }
    java.awt.image.BufferedImage read = javax.imageio.ImageIO.read(set.resolve("icon_512x512@2x.png").toFile());
    assertEquals(1024, read.getWidth());
  }

  @Test
  @DisplayName("WSP-1.7 launching without a path reopens the last folder; the CLI passes no path then")
  void reopenLast() throws IOException {
    Path last = Files.createDirectories(dir.resolve("last"));
    assertEquals(last, LaunchTarget.parse(List.of(), Path.of("/"), last).workspace(), "Finder/Spotlight/Dock launch");
    String installer = Files.readString(Path.of("packaging/install.sh"));
    String cli = installer.substring(installer.indexOf("# Opens AgenticIDE: agenticide [path]"));
    assertTrue(cli.contains("if [ \\$# -eq 0 ]; then\n  nohup \"$APP/Contents/MacOS/AgenticIDE\" >/dev/null"),
        "agenticide with no argument starts the app without a path");
    assertTrue(!cli.contains("${1:-.}"), "no longer defaults to the current folder");
  }

  @Test
  @DisplayName("WSP-5.1 opening a folder while a project is open asks where, unless remembered")
  void whereToOpen() {
    Path a = dir.resolve("A").toAbsolutePath().normalize();
    Path b = dir.resolve("B").toAbsolutePath().normalize();
    assertEquals(FolderOpening.Where.ASK, FolderOpening.decide(b, a, java.util.Set.of(), null));
    assertEquals(FolderOpening.Where.THIS, FolderOpening.decide(b, a, java.util.Set.of(), FolderOpening.REMEMBER_THIS));
    assertEquals(FolderOpening.Where.NEW, FolderOpening.decide(b, a, java.util.Set.of(), FolderOpening.REMEMBER_NEW));
    assertEquals(FolderOpening.Where.THIS, FolderOpening.decide(b, null, java.util.Set.of(), null),
        "no project open: this window, no question");
    assertEquals(FolderOpening.Where.THIS, FolderOpening.decide(a, a, java.util.Set.of(), FolderOpening.REMEMBER_NEW),
        "the same folder again stays here");
  }

  @Test
  @DisplayName("WSP-5.2 a folder already open in another window is brought forward")
  void alreadyOpen() {
    Path a = dir.resolve("A").toAbsolutePath().normalize();
    Path b = dir.resolve("B").toAbsolutePath().normalize();
    assertEquals(FolderOpening.Where.FOCUS, FolderOpening.decide(b, a, java.util.Set.of(b), null));
    assertEquals(FolderOpening.Where.FOCUS, FolderOpening.decide(dir.resolve("x/../B"), null, java.util.Set.of(b),
        FolderOpening.REMEMBER_NEW), "even with a remembered choice, and for a non-normalised path");
  }

  @Test
  @DisplayName("WSP-5.3 every window open at quit comes back, the last used in front; a path opens just that")
  void windowsComeBack() throws IOException {
    Path a = Files.createDirectories(dir.resolve("A"));
    Path b = Files.createDirectories(dir.resolve("B"));
    Path gone = dir.resolve("Gone");
    LaunchTarget t = LaunchTarget.parse(List.of(), Path.of("/"), List.of(a, gone, b), a);
    assertEquals(List.of(a, b), t.workspaces(), "deleted folders are skipped");
    assertEquals(b, t.workspace(), "the last used is in front");
    LaunchTarget withPath = LaunchTarget.parse(List.of(a.toString()), Path.of("/"), List.of(a, b), b);
    assertEquals(List.of(a.toAbsolutePath().normalize()), withPath.workspaces());
    assertEquals(List.of(b), LaunchTarget.parse(List.of(), Path.of("/"), List.of(), b).workspaces(),
        "nothing remembered: the last folder");
  }

  @Test
  @DisplayName("EDT-7.4 the whole UI follows the theme: FlatLaf's macOS theme in the palette's colours")
  void flatLaf() throws Exception {
    javax.swing.LookAndFeel before = javax.swing.UIManager.getLookAndFeel();
    try {
      Styles.lookAndFeel();
      assertTrue(Styles.flat(), "FlatLaf is active");
      String laf = javax.swing.UIManager.getLookAndFeel().getClass().getSimpleName();
      assertEquals(ide.editor.Theme.ACTIVE.dark() ? "FlatMacDarkLaf" : "FlatMacLightLaf", laf);
      assertEquals(ide.editor.Theme.TREE_SELECTION, javax.swing.UIManager.getColor("Tree.selectionBackground"));
      assertEquals(ide.editor.Theme.SIDEBAR, javax.swing.UIManager.getColor("TabbedPane.background"));
      assertEquals(ide.editor.Theme.ACCENT, javax.swing.UIManager.getColor("TabbedPane.underlineColor"));
    } finally {
      javax.swing.UIManager.setLookAndFeel(before);
    }
  }

  @Test
  @DisplayName("PLT-3.3 the Dock shows the app icon from the first moment: the launcher passes it to the JVM")
  void dockIconAtLaunch() throws IOException {
    String installer = Files.readString(Path.of("packaging/install.sh"));
    String launcher = installer.substring(installer.indexOf("cat > \"$APP/Contents/MacOS/AgenticIDE\""));
    launcher = launcher.substring(0, launcher.indexOf("LAUNCHER\n", launcher.indexOf("exec ")));
    assertTrue(launcher.contains("-Xdock:icon=\"$CONTENTS/Resources/AgenticIDE.icns\""), "launcher passes the icon");
    assertTrue(launcher.contains("-Dagenticide.bundled=true"), "the app knows not to replace the icon later");
  }
}
