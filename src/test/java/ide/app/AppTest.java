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
}
