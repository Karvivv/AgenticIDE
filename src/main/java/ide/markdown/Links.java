package ide.markdown;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** Where a link clicked in the preview goes (MDV-1.6). */
public final class Links {
  private Links() {}

  public sealed interface Target permits OpenFile, Browse, Anchor, Ignore {}

  /** A file relative to the document, opened in the IDE; {@code anchor} may be empty. */
  public record OpenFile(Path file, String anchor) implements Target {}

  public record Browse(URI uri) implements Target {}

  public record Anchor(String name) implements Target {}

  public record Ignore() implements Target {}

  public static Target resolve(Path documentDir, String href) {
    if (href == null || href.isBlank()) return new Ignore();
    String h = href.strip();
    if (h.startsWith("#")) return new Anchor(h.substring(1));
    String lower = h.toLowerCase(java.util.Locale.ROOT);
    if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:")) {
      try {
        return new Browse(URI.create(h));
      } catch (IllegalArgumentException e) {
        return new Ignore();
      }
    }
    if (lower.startsWith("file:")) {
      try {
        return new OpenFile(Path.of(URI.create(h)), "");
      } catch (RuntimeException e) {
        return new Ignore();
      }
    }
    if (h.contains("://") || lower.startsWith("javascript:") || lower.startsWith("data:")) return new Ignore();
    String anchor = "";
    int hash = h.indexOf('#');
    if (hash >= 0) {
      anchor = h.substring(hash + 1);
      h = h.substring(0, hash);
    }
    int query = h.indexOf('?');
    if (query >= 0) h = h.substring(0, query);
    String decoded = h.indexOf('%') >= 0 ? URLDecoder.decode(h.replace("+", "%2B"), StandardCharsets.UTF_8) : h;
    try {
      Path p = h.startsWith("/") ? Path.of(decoded) : documentDir.resolve(decoded);
      return new OpenFile(p.normalize(), anchor);
    } catch (RuntimeException e) {
      return new Ignore();
    }
  }
}
