package ide.markdown;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Markdown (CommonMark core + GFM tables, task lists, strikethrough, autolinks) to the HTML 3.2 subset Swing
 * renders (MDV-1.2). All text is escaped: raw HTML shows as text (MDV-1.3). Only local images are embedded;
 * remote ones become links, so rendering never touches the network (MDV-1.4).
 */
public final class MarkdownRenderer {
  private static final Pattern ATX = Pattern.compile("^ {0,3}(#{1,6})(?:[ \\t]+(.*?))?(?:[ \\t]+#+)?[ \\t]*$");
  private static final Pattern HR = Pattern.compile("^ {0,3}([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$");
  private static final Pattern FENCE = Pattern.compile("^( {0,3})(`{3,}|~{3,})\\s*([^`]*)$");
  private static final Pattern LIST_ITEM = Pattern.compile("^( *)([-*+]|\\d{1,9}[.)])( +|$)(.*)$");
  private static final Pattern QUOTE = Pattern.compile("^ {0,3}> ?(.*)$");
  private static final Pattern SETEXT_1 = Pattern.compile("^ {0,3}=+[ \\t]*$");
  private static final Pattern SETEXT_2 = Pattern.compile("^ {0,3}-+[ \\t]*$");
  private static final Pattern TABLE_DELIM =
      Pattern.compile("^ *\\|? *:?-+:? *(\\| *:?-+:? *)*\\|? *$");
  private static final Pattern TASK = Pattern.compile("^\\[([ xX])\\][ \\t]+(.*)$", Pattern.DOTALL);

  private final Path baseDir;

  private MarkdownRenderer(Path baseDir) {
    this.baseDir = baseDir;
  }

  /** HTML body content for {@code markdown}; {@code baseDir} resolves relative image paths (may be null). */
  public static String render(String markdown, Path baseDir) {
    String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
    List<String> lines = new ArrayList<>();
    for (String l : normalized.split("\n", -1)) lines.add(expandTabs(l));
    StringBuilder out = new StringBuilder(normalized.length() + normalized.length() / 2);
    new MarkdownRenderer(baseDir).blocks(lines, out, false);
    return out.toString();
  }

  /** A full HTML page with the preview stylesheet (Swing's CSS subset). */
  public static String page(String markdown, Path baseDir) {
    return "<html><head><style>" + CSS + "</style></head><body>" + render(markdown, baseDir) + "</body></html>";
  }

  static final String CSS = css(ide.editor.Theme.ACTIVE.dark());

  /** The preview stylesheet in the active palette's colours (EDT-7). */
  static String css(boolean dark) {
    String text = dark ? "#bcbec4" : "#1f2328";
    String codeBg = dark ? "#2b2d30" : "#eff1f3";
    String preBg = dark ? "#2b2d30" : "#f6f8fa";
    String quote = dark ? "#9da0a8" : "#57606a";
    String rule = dark ? "#43454a" : "#d0d7de";
    String link = dark ? "#6ea2f7" : "#0969da";
    return "body{font-family:SansSerif;font-size:13pt;color:" + text + ";margin:14px 18px;}"
          + "h1{font-size:22pt;margin-top:10px;margin-bottom:6px;}h2{font-size:18pt;margin-top:10px;margin-bottom:6px;}"
          + "h3{font-size:15pt;margin-top:8px;margin-bottom:4px;}h4,h5,h6{font-size:13pt;margin-top:8px;margin-bottom:4px;}"
          + "p{margin-top:4px;margin-bottom:8px;}code{font-family:Monospaced;font-size:12pt;background-color:" + codeBg + ";}"
          + "pre{font-family:Monospaced;font-size:12pt;background-color:" + preBg + ";padding:8px;margin-top:4px;margin-bottom:8px;}"
          + "blockquote{color:" + quote + ";margin-left:6px;padding-left:10px;border-left-width:3px;border-left-style:solid;"
          + "border-left-color:" + rule + ";}"
          + "a{color:" + link + ";}th{background-color:" + preBg + ";}td,th{padding:4px 8px;}"
          + "ul,ol{margin-top:2px;margin-bottom:6px;margin-left-ltr:22px;}li{margin-top:1px;}";
  }

  // ---- blocks ----

  private void blocks(List<String> lines, StringBuilder out, boolean tight) {
    int i = 0;
    int n = lines.size();
    while (i < n) {
      String line = lines.get(i);
      if (line.isBlank()) {
        i++;
        continue;
      }
      Matcher m;
      if ((m = FENCE.matcher(line)).matches()) {
        i = fencedCode(lines, i, m, out);
      } else if ((m = ATX.matcher(line)).matches()) {
        heading(m.group(1).length(), m.group(2) == null ? "" : m.group(2), out);
        i++;
      } else if (HR.matcher(line).matches()) {
        out.append("<hr>");
        i++;
      } else if (QUOTE.matcher(line).matches()) {
        List<String> inner = new ArrayList<>();
        while (i < n && (m = QUOTE.matcher(lines.get(i))).matches()) {
          inner.add(m.group(1));
          i++;
        }
        out.append("<blockquote>");
        blocks(inner, out, false);
        out.append("</blockquote>");
      } else if (isListStart(line)) {
        i = list(lines, i, out);
      } else if (indent(line) >= 4) {
        i = indentedCode(lines, i, out);
      } else if (i + 1 < n && line.indexOf('|') >= 0 && TABLE_DELIM.matcher(lines.get(i + 1)).matches()
          && cells(lines.get(i + 1)).size() == cells(line).size()) {
        i = table(lines, i, out);
      } else {
        i = paragraph(lines, i, out, tight);
      }
    }
  }

  /** A list item that can start (or interrupt a paragraph with) a list: not a rule, indented less than 4. */
  private static boolean isListStart(String line) {
    Matcher m = LIST_ITEM.matcher(line);
    if (!m.matches() || indent(line) >= 4 || HR.matcher(line).matches()) return false;
    return !m.group(4).isEmpty() || !SETEXT_2.matcher(line).matches();
  }

  private int fencedCode(List<String> lines, int i, Matcher open, StringBuilder out) {
    String fence = open.group(2);
    int fenceIndent = open.group(1).length();
    out.append("<pre><code>");
    i++;
    boolean first = true;
    while (i < lines.size()) {
      String l = lines.get(i);
      String t = l.strip();
      if (t.length() >= fence.length() && t.chars().allMatch(c -> c == fence.charAt(0)) && indent(l) <= 3) {
        i++;
        break;
      }
      if (!first) out.append('\n');
      out.append(escape(stripIndent(l, fenceIndent)));
      first = false;
      i++;
    }
    out.append("</code></pre>");
    return i;
  }

  private int indentedCode(List<String> lines, int i, StringBuilder out) {
    List<String> code = new ArrayList<>();
    while (i < lines.size() && (lines.get(i).isBlank() || indent(lines.get(i)) >= 4)) {
      code.add(lines.get(i).length() >= 4 ? lines.get(i).substring(4) : "");
      i++;
    }
    while (!code.isEmpty() && code.get(code.size() - 1).isBlank()) code.remove(code.size() - 1);
    out.append("<pre><code>").append(escape(String.join("\n", code))).append("</code></pre>");
    return i;
  }

  private void heading(int level, String text, StringBuilder out) {
    out.append("<h").append(level).append("><a name=\"").append(slug(text)).append("\"></a>");
    inline(text, out);
    out.append("</h").append(level).append('>');
  }

  /** GitHub-style anchor: lower case, spaces to '-', punctuation dropped. */
  public static String slug(String heading) {
    StringBuilder s = new StringBuilder();
    for (char c : heading.strip().toLowerCase(Locale.ROOT).toCharArray()) {
      if (Character.isLetterOrDigit(c) || c == '-' || c == '_') s.append(c);
      else if (c == ' ') s.append('-');
    }
    return s.toString();
  }

  private int paragraph(List<String> lines, int i, StringBuilder out, boolean tight) {
    List<String> para = new ArrayList<>();
    int n = lines.size();
    while (i < n) {
      String l = lines.get(i);
      if (l.isBlank()) break;
      if (!para.isEmpty()) {
        if (SETEXT_1.matcher(l).matches() || SETEXT_2.matcher(l).matches()) {
          heading(SETEXT_1.matcher(l).matches() ? 1 : 2, String.join(" ", para).strip(), out);
          return i + 1;
        }
        if (startsBlock(l)) break;
      }
      para.add(para.isEmpty() ? l.stripLeading() : l);
      i++;
    }
    if (!tight) out.append("<p>");
    inline(String.join("\n", para).stripTrailing(), out);
    if (!tight) out.append("</p>");
    return i;
  }

  private static boolean startsBlock(String l) {
    return ATX.matcher(l).matches() || HR.matcher(l).matches() || FENCE.matcher(l).matches()
        || QUOTE.matcher(l).matches() || isListStart(l);
  }

  private int list(List<String> lines, int i, StringBuilder out) {
    int n = lines.size();
    Matcher first = LIST_ITEM.matcher(lines.get(i));
    first.matches();
    boolean ordered = Character.isDigit(first.group(2).charAt(0));
    char kind = first.group(2).charAt(first.group(2).length() - 1);
    int baseIndent = first.group(1).length();
    List<List<String>> items = new ArrayList<>();
    boolean tight = true;
    while (i < n) {
      Matcher m = LIST_ITEM.matcher(lines.get(i));
      if (!m.matches() || HR.matcher(lines.get(i)).matches()) break;
      int ind = m.group(1).length();
      if (ind < baseIndent || ind > baseIndent + 3) break;
      boolean itemOrdered = Character.isDigit(m.group(2).charAt(0));
      if (itemOrdered != ordered || m.group(2).charAt(m.group(2).length() - 1) != kind) break;
      int contentIndent = ind + m.group(2).length() + Math.max(1, Math.min(m.group(3).length(), 4));
      List<String> item = new ArrayList<>();
      item.add(m.group(4));
      i++;
      while (i < n) {
        String l = lines.get(i);
        if (l.isBlank()) {
          int j = i;
          while (j < n && lines.get(j).isBlank()) j++;
          if (j < n && indent(lines.get(j)) >= contentIndent) {
            for (int k = i; k < j; k++) item.add("");
            tight = false;
            i = j;
            continue;
          }
          break;
        }
        if (indent(l) >= contentIndent) {
          item.add(l.substring(contentIndent));
          i++;
          continue;
        }
        if (LIST_ITEM.matcher(l).matches() || startsBlock(l)) break;
        item.add(l.strip()); // lazy continuation
        i++;
      }
      items.add(item);
      int j = i;
      while (j < n && lines.get(j).isBlank()) j++;
      if (j > i && j < n) {
        Matcher next = LIST_ITEM.matcher(lines.get(j));
        if (next.matches() && next.group(1).length() >= baseIndent && next.group(1).length() <= baseIndent + 3) {
          tight = false;
          i = j;
        }
      }
    }
    if (ordered) {
      int start = Integer.parseInt(first.group(2).substring(0, first.group(2).length() - 1));
      out.append(start == 1 ? "<ol>" : "<ol start=\"" + start + "\">");
    } else {
      out.append("<ul>");
    }
    for (List<String> item : items) {
      out.append("<li>");
      String head = item.isEmpty() ? "" : item.get(0);
      Matcher task = TASK.matcher(head);
      if (task.matches()) {
        out.append(task.group(1).isBlank() ? "☐ " : "☑ ");
        item.set(0, task.group(2));
      }
      blocks(item, out, tight);
      out.append("</li>");
    }
    out.append(ordered ? "</ol>" : "</ul>");
    return i;
  }

  private int table(List<String> lines, int i, StringBuilder out) {
    List<String> header = cells(lines.get(i));
    List<String> delim = cells(lines.get(i + 1));
    String[] align = new String[header.size()];
    for (int c = 0; c < align.length; c++) {
      String d = c < delim.size() ? delim.get(c).strip() : "";
      boolean left = d.startsWith(":");
      boolean right = d.endsWith(":");
      align[c] = left && right ? "center" : right ? "right" : left ? "left" : null;
    }
    out.append("<table border=\"1\" cellspacing=\"0\" cellpadding=\"4\"><tr>");
    for (int c = 0; c < header.size(); c++) cell("th", header.get(c), align[c], out);
    out.append("</tr>");
    i += 2;
    while (i < lines.size() && !lines.get(i).isBlank() && lines.get(i).indexOf('|') >= 0) {
      List<String> row = cells(lines.get(i));
      out.append("<tr>");
      for (int c = 0; c < header.size(); c++) cell("td", c < row.size() ? row.get(c) : "", align[c], out);
      out.append("</tr>");
      i++;
    }
    out.append("</table>");
    return i;
  }

  private void cell(String tag, String text, String align, StringBuilder out) {
    out.append('<').append(tag);
    if (align != null) out.append(" align=\"").append(align).append('"');
    out.append('>');
    inline(text.strip(), out);
    out.append("</").append(tag).append('>');
  }

  /** Splits a table row on unescaped pipes, ignoring the outer ones. */
  static List<String> cells(String row) {
    String r = row.strip();
    if (r.startsWith("|")) r = r.substring(1);
    if (r.endsWith("|") && !r.endsWith("\\|")) r = r.substring(0, r.length() - 1);
    List<String> out = new ArrayList<>();
    StringBuilder cur = new StringBuilder();
    boolean inCode = false;
    for (int k = 0; k < r.length(); k++) {
      char c = r.charAt(k);
      if (c == '\\' && k + 1 < r.length() && r.charAt(k + 1) == '|') {
        cur.append('|');
        k++;
      } else if (c == '`') {
        inCode = !inCode;
        cur.append(c);
      } else if (c == '|' && !inCode) {
        out.add(cur.toString());
        cur.setLength(0);
      } else {
        cur.append(c);
      }
    }
    out.add(cur.toString());
    return out;
  }

  // ---- inlines ----

  private void inline(String text, StringBuilder out) {
    int n = text.length();
    int i = 0;
    while (i < n) {
      char c = text.charAt(i);
      switch (c) {
        case '\\' -> {
          if (i + 1 < n && text.charAt(i + 1) == '\n') {
            out.append("<br>");
            i += 2;
          } else if (i + 1 < n && isPunctuation(text.charAt(i + 1))) {
            escapeChar(text.charAt(i + 1), out);
            i += 2;
          } else {
            out.append('\\');
            i++;
          }
        }
        case '`' -> i = codeSpan(text, i, out);
        case '!' -> {
          int end = i + 1 < n && text.charAt(i + 1) == '[' ? link(text, i + 1, out, true) : -1;
          if (end < 0) {
            out.append('!');
            i++;
          } else {
            i = end;
          }
        }
        case '[' -> {
          int end = link(text, i, out, false);
          if (end < 0) {
            out.append('[');
            i++;
          } else {
            i = end;
          }
        }
        case '<' -> {
          int close = text.indexOf('>', i);
          String inner = close > 0 ? text.substring(i + 1, close) : "";
          if (close > 0 && (inner.startsWith("http://") || inner.startsWith("https://") || inner.startsWith("mailto:"))
              && inner.indexOf(' ') < 0) {
            anchor(inner, escape(inner), out);
            i = close + 1;
          } else {
            out.append("&lt;");
            i++;
          }
        }
        case '*', '_', '~' -> i = emphasis(text, i, out);
        case '\n' -> {
          int len = out.length();
          int spaces = 0;
          while (spaces < len && out.charAt(len - 1 - spaces) == ' ') spaces++;
          if (spaces >= 2) {
            out.setLength(len - spaces);
            out.append("<br>");
          } else {
            out.append('\n');
          }
          i++;
        }
        case 'h' -> {
          int end = bareUrl(text, i);
          if (end > i) {
            String url = text.substring(i, end);
            anchor(url, escape(url), out);
            i = end;
          } else {
            out.append('h');
            i++;
          }
        }
        default -> {
          escapeChar(c, out);
          i++;
        }
      }
    }
  }

  private static int bareUrl(String text, int i) {
    if (!(text.startsWith("https://", i) || text.startsWith("http://", i))) return -1;
    if (i > 0 && (Character.isLetterOrDigit(text.charAt(i - 1)) || text.charAt(i - 1) == '(')) return -1;
    int j = i;
    while (j < text.length() && !Character.isWhitespace(text.charAt(j)) && text.charAt(j) != '<') j++;
    while (j > i && ".,;:!?)'\"*_".indexOf(text.charAt(j - 1)) >= 0) j--;
    return j;
  }

  private int codeSpan(String text, int i, StringBuilder out) {
    int run = 0;
    while (i + run < text.length() && text.charAt(i + run) == '`') run++;
    String ticks = "`".repeat(run);
    int search = i + run;
    while (true) {
      int close = text.indexOf(ticks, search);
      if (close < 0) {
        out.append(ticks);
        return i + run;
      }
      int after = close + run;
      if (after < text.length() && text.charAt(after) == '`') {
        search = after;
        while (search < text.length() && text.charAt(search) == '`') search++;
        continue;
      }
      String code = text.substring(i + run, close).replace('\n', ' ');
      if (code.length() >= 2 && code.startsWith(" ") && code.endsWith(" ") && !code.isBlank()) {
        code = code.substring(1, code.length() - 1);
      }
      out.append("<code>").append(escape(code)).append("</code>");
      return after;
    }
  }

  /** [text](dest "title") or ![alt](src); returns the index after it, or -1 if this isn't a link. */
  private int link(String text, int open, StringBuilder out, boolean image) {
    int depth = 0;
    int close = -1;
    for (int k = open; k < text.length(); k++) {
      char c = text.charAt(k);
      if (c == '\\') {
        k++;
      } else if (c == '`') {
        int end = text.indexOf('`', k + 1);
        if (end > 0) k = end;
      } else if (c == '[') {
        depth++;
      } else if (c == ']' && --depth == 0) {
        close = k;
        break;
      }
    }
    if (close < 0 || close + 1 >= text.length() || text.charAt(close + 1) != '(') return -1;
    int paren = 0;
    int end = -1;
    for (int k = close + 1; k < text.length(); k++) {
      char c = text.charAt(k);
      if (c == '\\') k++;
      else if (c == '(') paren++;
      else if (c == ')' && --paren == 0) {
        end = k;
        break;
      }
    }
    if (end < 0) return -1;
    String label = text.substring(open + 1, close);
    String target = text.substring(close + 2, end).strip();
    if (target.startsWith("<") && target.indexOf('>') > 0) {
      target = target.substring(1, target.indexOf('>'));
    } else {
      int space = indexOfWhitespace(target);
      if (space > 0) target = target.substring(0, space); // drop "title"
    }
    if (image) {
      image(label, target, out);
    } else {
      StringBuilder inner = new StringBuilder();
      inline(label, inner);
      anchor(target, inner.toString(), out);
    }
    return end + 1;
  }

  private static int indexOfWhitespace(String s) {
    for (int k = 0; k < s.length(); k++) if (Character.isWhitespace(s.charAt(k))) return k;
    return -1;
  }

  private void image(String alt, String src, StringBuilder out) {
    String label = alt.isBlank() ? src : alt;
    boolean remote = src.contains("://") || src.startsWith("data:") || src.startsWith("//");
    if (!remote && baseDir != null) {
      String clean = src;
      int cut = indexOfAny(clean, "?#");
      if (cut >= 0) clean = clean.substring(0, cut);
      try {
        Path file = baseDir.resolve(clean.indexOf('%') >= 0 ? java.net.URLDecoder.decode(clean.replace("+", "%2B"), java.nio.charset.StandardCharsets.UTF_8) : clean).normalize();
        if (Files.isRegularFile(file)) {
          out.append("<img src=\"").append(escape(file.toUri().toString())).append("\" alt=\"").append(escape(label)).append("\">");
          return;
        }
      } catch (RuntimeException ignored) {
        // Bad path: fall through to the label.
      }
      out.append('[').append(escape(label)).append(']');
      return;
    }
    anchor(src, escape(label), out);
  }

  private static int indexOfAny(String s, String chars) {
    for (int k = 0; k < s.length(); k++) if (chars.indexOf(s.charAt(k)) >= 0) return k;
    return -1;
  }

  private static void anchor(String href, String innerHtml, StringBuilder out) {
    out.append("<a href=\"").append(escape(href)).append("\">").append(innerHtml).append("</a>");
  }

  private int emphasis(String text, int i, StringBuilder out) {
    char c = text.charAt(i);
    int run = 0;
    while (i + run < text.length() && text.charAt(i + run) == c) run++;
    int n = text.length();
    boolean followedBySpace = i + run >= n || Character.isWhitespace(text.charAt(i + run));
    boolean intraword = c == '_' && i > 0 && Character.isLetterOrDigit(text.charAt(i - 1));
    if (c == '~') {
      if (run == 2 && !followedBySpace) {
        int close = findCloser(text, i + 2, "~~", c);
        if (close > 0) {
          out.append("<strike>");
          inline(text.substring(i + 2, close), out);
          out.append("</strike>");
          return close + 2;
        }
      }
      out.append("~".repeat(run));
      return i + run;
    }
    if (followedBySpace || intraword) {
      out.append(String.valueOf(c).repeat(run));
      return i + run;
    }
    if (run >= 3) {
      int close3 = findCloser(text, i + 3, String.valueOf(c).repeat(3), c);
      if (close3 > 0) {
        out.append("<b><i>");
        inline(text.substring(i + 3, close3), out);
        out.append("</i></b>");
        return close3 + 3;
      }
    }
    int len = run >= 2 ? 2 : 1;
    String delim = String.valueOf(c).repeat(len);
    int close = findCloser(text, i + len, delim, c);
    if (close < 0 && len == 2) {
      len = 1;
      delim = String.valueOf(c);
      close = findCloser(text, i + 1, delim, c);
    }
    if (close < 0) {
      out.append(String.valueOf(c).repeat(run));
      return i + run;
    }
    String tag = len == 2 ? "b" : "i";
    out.append('<').append(tag).append('>');
    inline(text.substring(i + len, close), out);
    out.append("</").append(tag).append('>');
    return close + len;
  }

  /** A closing delimiter: not after whitespace, not part of a longer run (for single delimiters), not intraword '_'. */
  private static int findCloser(String text, int from, String delim, char c) {
    int k = from;
    while (k < text.length()) {
      char ch = text.charAt(k);
      if (ch == '\\') {
        k += 2;
        continue;
      }
      if (ch == '`') {
        int end = text.indexOf('`', k + 1);
        k = end > 0 ? end + 1 : k + 1;
        continue;
      }
      if (text.startsWith(delim, k) && k > from && !Character.isWhitespace(text.charAt(k - 1))) {
        int run = 0;
        while (k + run < text.length() && text.charAt(k + run) == c) run++;
        boolean after = k + run < text.length() && Character.isLetterOrDigit(text.charAt(k + run));
        if (delim.length() == 1 && run > 1) {
          k += run;
          continue;
        }
        if (c == '_' && after) {
          k += run;
          continue;
        }
        return k;
      }
      k++;
    }
    return -1;
  }

  // ---- text helpers ----

  private static boolean isPunctuation(char c) {
    return c < 128 && !Character.isLetterOrDigit(c) && !Character.isWhitespace(c);
  }

  static String escape(String s) {
    StringBuilder b = new StringBuilder(s.length() + 16);
    for (int k = 0; k < s.length(); k++) escapeChar(s.charAt(k), b);
    return b.toString();
  }

  private static void escapeChar(char c, StringBuilder out) {
    switch (c) {
      case '<' -> out.append("&lt;");
      case '>' -> out.append("&gt;");
      case '&' -> out.append("&amp;");
      case '"' -> out.append("&quot;");
      default -> out.append(c);
    }
  }

  private static int indent(String l) {
    int k = 0;
    while (k < l.length() && l.charAt(k) == ' ') k++;
    return k;
  }

  private static String stripIndent(String l, int max) {
    int k = 0;
    while (k < max && k < l.length() && l.charAt(k) == ' ') k++;
    return l.substring(k);
  }

  private static String expandTabs(String l) {
    if (l.indexOf('\t') < 0) return l;
    StringBuilder b = new StringBuilder();
    for (char c : l.toCharArray()) {
      if (c == '\t') b.append(" ".repeat(4 - b.length() % 4));
      else b.append(c);
    }
    return b.toString();
  }
}
