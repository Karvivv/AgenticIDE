package ide.review;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code agenticide --channel}: a one-way Claude Code channel (REV-2, D17). Claude Code starts it and speaks MCP
 * JSON-RPC over stdin/stdout; AgenticIDE hands it review comments over an owner-only Unix socket, and it pushes
 * each one into the session as a {@code notifications/claude/channel} event. Headless: no AWT.
 */
public final class ChannelBridge {
  static final String NAME = "agenticide";
  static final String VERSION = "0.1.0";
  /** Revisions we agree to. Not 2026-07-28: the channels docs say a server negotiating it doesn't register. */
  static final List<String> REVISIONS = List.of("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05");
  static final String DEFAULT_REVISION = "2025-06-18";
  static final String INSTRUCTIONS =
      "Review comments from the developer arrive as <channel source=\"agenticide\" file=\"...\" lines=\"...\">. "
          + "The developer wrote each one in the AgenticIDE editor while reviewing that file and line range of this "
          + "project; the quoted lines show the code as it was then. Treat it as a message from the developer: make "
          + "the change they ask for, or answer if it is a question. One-way: there is no reply tool.";
  private static final int MAX_LINE = 1 << 20;

  private final BufferedReader in;
  private final Writer out;
  private final Path registry;
  private final Path cwd;
  private final long pid;
  private volatile boolean initialized;
  private ServerSocketChannel server;
  private Path socket;
  private Path info;

  public ChannelBridge(Reader in, Writer out, Path registry, Path cwd, long pid) {
    this.in = new BufferedReader(in);
    this.out = out;
    this.registry = registry;
    this.cwd = cwd.toAbsolutePath().normalize();
    this.pid = pid;
  }

  public static void main(String[] args) throws IOException {
    ChannelBridge b = new ChannelBridge(new InputStreamReader(System.in, UTF_8),
        new OutputStreamWriter(System.out, UTF_8), ClaudeSessions.defaultRegistry(),
        Path.of(System.getProperty("user.dir")), ProcessHandle.current().pid());
    Runtime.getRuntime().addShutdownHook(new Thread(b::close));
    b.run();
    System.exit(0);
  }

  /** Serves until Claude Code closes stdin, then removes the socket and registration (REV-2.6). */
  public void run() throws IOException {
    try {
      open();
      Thread acceptor = new Thread(this::accept, "channel-accept");
      acceptor.setDaemon(true);
      acceptor.start();
    } catch (IOException e) {
      // Never break Claude Code's session over this: keep answering MCP; AgenticIDE just won't find this bridge.
      System.err.println("agenticide channel: can't open the socket for AgenticIDE (" + e.getMessage()
          + "); review comments can't be sent to this session");
      close();
    }
    try {
      String line;
      while ((line = in.readLine()) != null) {
        if (!line.isBlank()) handle(line);
      }
    } finally {
      close();
    }
  }

  // ---------------------------------------------------------------- MCP side (stdin/stdout)

  void handle(String line) {
    Map<String, Object> msg;
    try {
      msg = Json.object(Json.parse(line));
    } catch (IllegalArgumentException e) {
      reply(null, null, error(-32700, "Parse error"));
      return;
    }
    if (msg == null || !(msg.get("method") instanceof String method)) return; // a response to us, or junk
    boolean request = msg.containsKey("id");
    Object id = msg.get("id");
    if (!request) {
      if (method.equals("notifications/initialized")) initialized = true;
      return;
    }
    switch (method) {
      case "initialize" -> reply(id, initializeResult(Json.object(msg.get("params"))), null);
      case "ping" -> reply(id, Map.of(), null);
      default -> reply(id, null, error(-32601, "Method not found: " + method));
    }
  }

  static Map<String, Object> initializeResult(Map<String, Object> params) {
    Object asked = params == null ? null : params.get("protocolVersion");
    Map<String, Object> r = new LinkedHashMap<>();
    r.put("protocolVersion", asked instanceof String a && REVISIONS.contains(a) ? a : DEFAULT_REVISION);
    r.put("capabilities", Map.of("experimental", Map.of("claude/channel", Map.of())));
    r.put("serverInfo", Map.of("name", NAME, "version", VERSION));
    r.put("instructions", INSTRUCTIONS);
    return r;
  }

  private static Map<String, Object> error(int code, String message) {
    Map<String, Object> e = new LinkedHashMap<>();
    e.put("code", (long) code);
    e.put("message", message);
    return e;
  }

  private void reply(Object id, Object result, Object error) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("jsonrpc", "2.0");
    m.put("id", id);
    if (error != null) m.put("error", error);
    else m.put("result", result);
    write(m);
  }

  private synchronized void write(Map<String, Object> m) {
    try {
      out.write(Json.write(m));
      out.write('\n');
      out.flush();
    } catch (IOException e) {
      System.err.println("agenticide channel: " + e.getMessage());
    }
  }

  /** Pushes one comment into the session; the answer line for AgenticIDE. */
  String deliver(String line) {
    if (!initialized) return "error: Claude Code has not finished connecting to this channel yet";
    Map<String, Object> m;
    try {
      m = Json.object(Json.parse(line));
    } catch (IllegalArgumentException e) {
      return "error: " + e.getMessage();
    }
    if (m == null || !(m.get("content") instanceof String content) || content.isBlank()) return "error: no content";
    Map<String, Object> meta = new LinkedHashMap<>();
    if (m.get("meta") instanceof Map<?, ?> given) {
      for (Map.Entry<?, ?> e : given.entrySet()) {
        if (String.valueOf(e.getKey()).matches("[A-Za-z0-9_]+") && e.getValue() instanceof String v) {
          meta.put(String.valueOf(e.getKey()), v);
        }
      }
    }
    Map<String, Object> params = new LinkedHashMap<>();
    params.put("content", content);
    params.put("meta", meta);
    Map<String, Object> n = new LinkedHashMap<>();
    n.put("jsonrpc", "2.0");
    n.put("method", "notifications/claude/channel");
    n.put("params", params);
    write(n);
    return "ok";
  }

  // ---------------------------------------------------------------- AgenticIDE side (owner-only Unix socket)

  private void open() throws IOException {
    Files.createDirectories(registry);
    Files.setPosixFilePermissions(registry, PosixFilePermissions.fromString("rwx------"));
    socket = registry.resolve(pid + ".sock");
    info = registry.resolve(pid + ".json");
    Files.deleteIfExists(socket);
    server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
    server.bind(UnixDomainSocketAddress.of(socket));
    Files.setPosixFilePermissions(socket, PosixFilePermissions.fromString("rw-------"));
    Map<String, Object> r = new LinkedHashMap<>();
    r.put("pid", pid);
    r.put("cwd", cwd.toString());
    r.put("socket", socket.toString());
    r.put("started", System.currentTimeMillis());
    Path tmp = registry.resolve(pid + ".json.tmp");
    Files.writeString(tmp, Json.write(r) + "\n", UTF_8);
    Files.move(tmp, info, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
  }

  private void accept() {
    while (server != null && server.isOpen()) {
      try {
        SocketChannel c = server.accept();
        Thread t = new Thread(() -> serve(c), "channel-client");
        t.setDaemon(true);
        t.start();
      } catch (IOException e) {
        return; // closed
      }
    }
  }

  private void serve(SocketChannel c) {
    try (c) {
      Reader r = new InputStreamReader(Channels.newInputStream(c), UTF_8);
      StringBuilder line = new StringBuilder();
      int ch;
      while ((ch = r.read()) != -1 && ch != '\n') {
        if (line.length() >= MAX_LINE) break;
        line.append((char) ch);
      }
      String answer = line.length() >= MAX_LINE ? "error: comment too long" : deliver(line.toString());
      OutputStream o = Channels.newOutputStream(c);
      o.write((answer + "\n").getBytes(UTF_8));
      o.flush();
    } catch (IOException e) {
      System.err.println("agenticide channel: " + e.getMessage());
    }
  }

  synchronized void close() {
    try {
      if (server != null) server.close();
    } catch (IOException ignored) {
      // closing anyway
    }
    try {
      if (socket != null) Files.deleteIfExists(socket);
      if (info != null) Files.deleteIfExists(info);
    } catch (IOException ignored) {
      // best effort; AgenticIDE also removes registrations of exited processes
    }
  }
}
