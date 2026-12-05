package ide.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PipedReader;
import java.io.PipedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReviewTest {
  private Path base;
  private Path registry;
  private Path project;

  /** Unix socket paths must be short (104 bytes on macOS), so not under Bazel's long test temp folder. */
  @BeforeEach
  void dirs() throws IOException {
    base = Files.createTempDirectory(Path.of("/tmp"), "rv");
    registry = base.resolve("ch");
    project = Files.createDirectories(base.resolve("proj"));
  }

  @AfterEach
  void clean() throws IOException {
    try (var s = Files.walk(base)) {
      s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
    }
  }

  private static PlainDocument doc(int lines) throws BadLocationException {
    PlainDocument d = new PlainDocument();
    StringBuilder b = new StringBuilder();
    for (int i = 1; i <= lines; i++) b.append("  line ").append(i).append("   \n");
    d.insertString(0, b.toString(), null);
    return d;
  }

  private static int start(PlainDocument d, int line) {
    return d.getDefaultRootElement().getElement(line - 1).getStartOffset();
  }

  // ---------------------------------------------------------------- REV-1

  @Test
  @DisplayName("REV-1.1 the comment carries the reference, the quoted lines and the text")
  void message() throws BadLocationException {
    PlainDocument d = doc(60);
    ReviewComment c = ReviewComment.of("src/Parser.java", d, start(d, 42) + 2, start(d, 44) + 4,
        "  Don't swallow this exception\n");
    assertEquals("src/Parser.java:42-44", c.reference());
    assertEquals("""
        Review comment on src/Parser.java:42-44

            42    line 42
            43    line 43
            44    line 44

        Don't swallow this exception""", c.message());
    assertEquals(Map.of("file", "src/Parser.java", "lines", "42-44"), c.meta());
  }

  @Test
  @DisplayName("REV-1.2 long selections quote the first 20 lines and say how many more")
  void longSelection() throws BadLocationException {
    PlainDocument d = doc(60);
    ReviewComment c = ReviewComment.of("A.java", d, start(d, 5), start(d, 39) + 3, "too long");
    assertEquals("A.java:5-39", c.reference());
    assertEquals(20, c.code().size());
    String m = c.message();
    assertTrue(m.contains("    24    line 24\n    … 15 more lines\n\ntoo long"), m);
    assertFalse(m.contains("line 25"), m);
  }

  @Test
  @DisplayName("REV-1.3 a caret comments on its line; a selection ending at a line start stops before it")
  void caretAndLineEnd() throws BadLocationException {
    PlainDocument d = doc(20);
    ReviewComment caret = ReviewComment.of("A.java", d, start(d, 7) + 3, start(d, 7) + 3, "x");
    assertEquals("A.java:7", caret.reference());
    assertEquals(List.of("  line 7"), caret.code());
    ReviewComment sel = ReviewComment.of("A.java", d, start(d, 8), start(d, 10), "x");
    assertEquals("A.java:8-9", sel.reference());
  }

  // ---------------------------------------------------------------- REV-2: a bridge run in-process

  /** A bridge on pipes, as Claude Code would run it. */
  private final class Running implements AutoCloseable {
    final PipedWriter stdin = new PipedWriter();
    final BufferedReader stdout;
    final Thread thread;
    final ChannelBridge bridge;

    Running(Path cwd) throws IOException {
      PipedReader bridgeIn = new PipedReader(stdin, 1 << 16);
      PipedWriter bridgeOut = new PipedWriter();
      stdout = new BufferedReader(new PipedReader(bridgeOut, 1 << 16));
      bridge = new ChannelBridge(bridgeIn, bridgeOut, registry, cwd, ProcessHandle.current().pid());
      thread = new Thread(() -> {
        try {
          bridge.run();
        } catch (IOException e) {
          throw new java.io.UncheckedIOException(e);
        }
      });
      thread.setDaemon(true);
      thread.start();
    }

    void send(String json) throws IOException {
      stdin.write(json + "\n");
      stdin.flush();
    }

    Map<String, Object> read() throws IOException {
      return Json.object(Json.parse(stdout.readLine()));
    }

    void awaitRegistered() throws InterruptedException {
      Path info = registry.resolve(ProcessHandle.current().pid() + ".json");
      for (int i = 0; i < 100 && !Files.exists(info); i++) Thread.sleep(20);
    }

    @Override
    public void close() throws Exception {
      stdin.close();
      thread.join(TimeUnit.SECONDS.toMillis(5));
    }
  }

  @Test
  @DisplayName("REV-2.1 the bridge declares itself a Claude Code channel and speaks MCP")
  void handshake() throws Exception {
    try (Running b = new Running(project)) {
      b.send("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2026-07-28\","
          + "\"capabilities\":{},\"clientInfo\":{\"name\":\"claude-code\",\"version\":\"2.1.336\"}}}");
      Map<String, Object> init = b.read();
      assertEquals(1L, init.get("id"));
      Map<String, Object> result = Json.object(init.get("result"));
      assertEquals("2025-06-18", result.get("protocolVersion"), "never 2026-07-28, which doesn't register");
      Map<String, Object> experimental = Json.object(Json.object(result.get("capabilities")).get("experimental"));
      assertEquals(Map.of(), experimental.get("claude/channel"));
      assertFalse(Json.object(result.get("capabilities")).containsKey("tools"), "one-way: no tools");
      assertTrue(((String) result.get("instructions")).contains("<channel source=\"agenticide\""));
      assertEquals("agenticide", Json.object(result.get("serverInfo")).get("name"));

      b.send("{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-03-26\"}}");
      assertEquals("2025-03-26", Json.object(b.read().get("result")).get("protocolVersion"), "a known revision is echoed");
      b.send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
      b.send("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"ping\"}");
      Map<String, Object> pong = b.read();
      assertEquals(2L, pong.get("id"));
      assertEquals(Map.of(), pong.get("result"));
      b.send("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{}}");
      assertEquals(-32601L, Json.object(b.read().get("error")).get("code"));
    }
  }

  @Test
  @DisplayName("REV-2.2 a sent comment reaches the session as a channel event with file and lines")
  void sendReachesSession() throws Exception {
    try (Running b = new Running(project.resolve("src"))) {
      b.awaitRegistered();
      b.send("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}");
      b.read();
      b.send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
      Thread.sleep(100);
      List<ClaudeSessions.Session> sessions = ClaudeSessions.forProject(registry, project);
      assertEquals(1, sessions.size(), sessions.toString());
      ReviewComment c = new ReviewComment("src/Parser.java", 42, 44, List.of("a", "b \"q\"", "c"), "Don't swallow it");
      assertNull(ClaudeSessions.send(sessions.get(0), c));
      Map<String, Object> event = b.read();
      assertFalse(event.containsKey("id"), "a notification");
      assertEquals("notifications/claude/channel", event.get("method"));
      Map<String, Object> params = Json.object(event.get("params"));
      assertEquals(c.message(), params.get("content"));
      assertEquals(Map.of("file", "src/Parser.java", "lines", "42-44"), params.get("meta"));
    }
  }

  @Test
  @DisplayName("REV-2.3 only this project's live sessions are offered, closest first; exited ones are removed")
  void projectSessions() throws Exception {
    Files.createDirectories(registry);
    long live = ProcessHandle.current().pid();
    long gone = Integer.MAX_VALUE; // no such process
    register("1", live, project, 1000);
    register("2", live, project.resolve("src/main"), 2000);
    register("3", live, project.resolveSibling("other"), 3000);
    register("4", gone, project, 4000);
    Files.writeString(registry.resolve("4.sock"), "");
    List<ClaudeSessions.Session> s = ClaudeSessions.forProject(registry, project);
    assertEquals(List.of(project, project.resolve("src/main")), s.stream().map(ClaudeSessions.Session::cwd).toList());
    assertFalse(Files.exists(registry.resolve("4.json")));
    assertFalse(Files.exists(registry.resolve("4.sock")));
    assertEquals(1, ClaudeSessions.forProject(registry, project.resolve("src/main/java")).stream()
        .filter(x -> x.cwd().equals(project.resolve("src/main"))).count(), "a parent session serves a sub-project too");
  }

  @Test
  @DisplayName("REV-2.7 with no session for this project, it names the folder Claude Code is listening in")
  void otherProject() throws Exception {
    Files.createDirectories(registry);
    long live = ProcessHandle.current().pid();
    assertNull(ClaudeSessions.otherProject(registry, project), "nothing registered");
    register("1", live, project.resolveSibling("secondbrain"), 1000);
    register("2", live, project.resolveSibling("notes"), 2000);
    register("3", Integer.MAX_VALUE, project.resolveSibling("gone"), 3000);
    assertTrue(ClaudeSessions.forProject(registry, project).isEmpty());
    assertEquals(project.resolveSibling("notes"), ClaudeSessions.otherProject(registry, project).cwd(), "the newest live one");
    register("4", live, project, 500);
    assertEquals(project, ClaudeSessions.forProject(registry, project).get(0).cwd(), "this project's own session is used");
  }

  private void register(String name, long pid, Path cwd, long started) throws IOException {
    Files.writeString(registry.resolve(name + ".json"), Json.write(Map.of("pid", pid, "cwd", cwd.toString(),
        "socket", registry.resolve(name + ".sock").toString(), "started", started)));
  }

  @Test
  @DisplayName("REV-2.4 without a connected session, Send is unavailable or says so")
  void noSession() throws Exception {
    assertTrue(ClaudeSessions.forProject(registry, project).isEmpty(), "no registry yet");
    try (Running b = new Running(project)) {
      b.awaitRegistered();
      ClaudeSessions.Session s = ClaudeSessions.forProject(registry, project).get(0);
      String why = ClaudeSessions.send(s, new ReviewComment("A.java", 1, 1, List.of("x"), "y"));
      assertNotNull(why);
      assertTrue(why.contains("not finished connecting"), why);
    }
  }

  @Test
  @DisplayName("REV-2.5 only the owner can reach the bridge")
  void ownerOnly() throws Exception {
    try (Running b = new Running(project)) {
      b.awaitRegistered();
      Set<PosixFilePermission> dir = Files.getPosixFilePermissions(registry);
      assertEquals(EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
          PosixFilePermission.OWNER_EXECUTE), dir);
      Path sock = registry.resolve(ProcessHandle.current().pid() + ".sock");
      assertEquals(EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
          Files.getPosixFilePermissions(sock));
    }
  }

  @Test
  @DisplayName("REV-2.6 the bridge removes its socket and registration when Claude Code closes stdin")
  void cleanup() throws Exception {
    Running b = new Running(project);
    b.awaitRegistered();
    long pid = ProcessHandle.current().pid();
    assertTrue(Files.exists(registry.resolve(pid + ".sock")));
    b.close();
    assertFalse(b.thread.isAlive(), "run() returned");
    assertFalse(Files.exists(registry.resolve(pid + ".sock")));
    assertFalse(Files.exists(registry.resolve(pid + ".json")));
  }

  @Test
  @DisplayName("the bridge keeps answering Claude Code when its socket can't be opened")
  void socketFailureKeepsMcpUp() throws Exception {
    registry = registry.resolve("x".repeat(120)); // longer than a Unix socket path may be
    try (Running b = new Running(project)) {
      b.send("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}");
      assertEquals(1L, b.read().get("id"));
      b.send("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"ping\"}");
      assertEquals(2L, b.read().get("id"));
    }
    assertTrue(ClaudeSessions.forProject(registry, project).isEmpty());
  }

  @Test
  @DisplayName("JSON round-trips strings with quotes, newlines, unicode and nesting")
  void json() {
    Map<String, Object> m = Map.of("s", "a \"b\"\n\tc\\ é ✓", "n", List.of(1L, -2.5, true, false));
    assertEquals(m, Json.parse(Json.write(m)));
    assertFalse(Json.write(m).contains("\n"), "one line");
    assertEquals("\u00e9", Json.parse("\"\\u00e9\""));
  }
}
