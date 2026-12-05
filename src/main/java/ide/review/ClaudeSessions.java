package ide.review;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Claude Code sessions whose AgenticIDE channel is listening, and sending a comment to one (REV-2). UI-free. */
public final class ClaudeSessions {
  static final long REPLY_TIMEOUT_MILLIS = 2000;

  /** A running bridge: its process, Claude Code's folder, its socket, when it started. */
  public record Session(long pid, Path cwd, Path socket, long started) {}

  private ClaudeSessions() {}

  /** Where bridges register: {@code ~/Library/Caches/AgenticIDE/channels}, or {@code -Dagenticide.channels}. */
  public static Path defaultRegistry() {
    String p = System.getProperty("agenticide.channels");
    if (p != null && !p.isBlank()) return Path.of(p);
    return Path.of(System.getProperty("user.home"), "Library", "Caches", "AgenticIDE", "channels");
  }

  /**
   * Live sessions for {@code project}: Claude Code runs in the project, inside it, or in a folder that contains
   * it. Closest folder first, then the newest. Registrations of exited processes are deleted (REV-2.3).
   */
  public static List<Session> forProject(Path registry, Path project) {
    Path proj = project.toAbsolutePath().normalize();
    List<Session> out = new ArrayList<>();
    if (!Files.isDirectory(registry)) return out;
    try (DirectoryStream<Path> files = Files.newDirectoryStream(registry, "*.json")) {
      for (Path f : files) {
        Session s = read(f);
        if (s == null) continue;
        if (!alive(s.pid())) {
          Files.deleteIfExists(f);
          Files.deleteIfExists(s.socket());
          continue;
        }
        if (s.cwd().startsWith(proj) || proj.startsWith(s.cwd())) out.add(s);
      }
    } catch (IOException e) {
      return out;
    }
    int depth = proj.getNameCount();
    out.sort(Comparator.<Session>comparingInt(s -> Math.abs(s.cwd().getNameCount() - depth))
        .thenComparing(Comparator.comparingLong(Session::started).reversed()));
    return out;
  }

  /**
   * The newest live session that is not for {@code project}, so the comment box can say where Claude Code is
   * listening instead (REV-2.7); null when there is none.
   */
  public static Session otherProject(Path registry, Path project) {
    Path proj = project.toAbsolutePath().normalize();
    Session best = null;
    if (!Files.isDirectory(registry)) return null;
    try (DirectoryStream<Path> files = Files.newDirectoryStream(registry, "*.json")) {
      for (Path f : files) {
        Session s = read(f);
        if (s == null || !alive(s.pid()) || s.cwd().startsWith(proj) || proj.startsWith(s.cwd())) continue;
        if (best == null || s.started() > best.started()) best = s;
      }
    } catch (IOException e) {
      return best;
    }
    return best;
  }

  private static Session read(Path f) {
    try {
      Map<String, Object> m = Json.object(Json.parse(Files.readString(f, UTF_8)));
      if (m == null || !(m.get("pid") instanceof Long pid) || !(m.get("cwd") instanceof String cwd)
          || !(m.get("socket") instanceof String socket)) {
        return null;
      }
      long started = m.get("started") instanceof Long l ? l : 0L;
      return new Session(pid, Path.of(cwd).normalize(), Path.of(socket), started);
    } catch (IOException | IllegalArgumentException e) {
      return null;
    }
  }

  static boolean alive(long pid) {
    return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
  }

  /** Sends {@code c}; null when Claude Code has it, otherwise why not (REV-2.2, 2.4). Blocks up to 2 s. */
  public static String send(Session s, ReviewComment c) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("content", c.message());
    m.put("meta", new LinkedHashMap<String, Object>(c.meta()));
    byte[] line = (Json.write(m) + "\n").getBytes(UTF_8);
    try (SocketChannel ch = SocketChannel.open(StandardProtocolFamily.UNIX)) {
      ch.connect(UnixDomainSocketAddress.of(s.socket()));
      ByteBuffer b = ByteBuffer.wrap(line);
      while (b.hasRemaining()) ch.write(b);
      ch.configureBlocking(false);
      ByteBuffer in = ByteBuffer.allocate(4096);
      StringBuilder answer = new StringBuilder();
      long deadline = System.currentTimeMillis() + REPLY_TIMEOUT_MILLIS;
      try (Selector sel = Selector.open()) {
        ch.register(sel, SelectionKey.OP_READ);
        while (answer.indexOf("\n") < 0) {
          long left = deadline - System.currentTimeMillis();
          if (left <= 0 || sel.select(left) == 0) return "Claude Code's channel did not answer";
          sel.selectedKeys().clear();
          int n = ch.read(in);
          if (n < 0) break;
          in.flip();
          answer.append(UTF_8.decode(in));
          in.clear();
        }
      }
      String a = answer.toString().strip();
      if (a.equals("ok")) return null;
      return a.startsWith("error: ") ? a.substring(7) : "unexpected answer from the channel";
    } catch (IOException e) {
      return "could not reach Claude Code's channel (" + e.getMessage() + ")";
    }
  }
}
