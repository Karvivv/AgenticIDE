package ide.markdown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ide.editor.Language;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MarkdownTest {
  @TempDir Path dir;

  private static String html(String md) {
    return MarkdownRenderer.render(md, null);
  }

  @Test
  @DisplayName("MDV-1.1 Markdown opens split with the preview; Java shows source only")
  void viewModes() {
    assertEquals(ViewMode.SPLIT, ViewMode.defaultFor(Language.of(Path.of("README.md"), 10)));
    assertEquals(ViewMode.SOURCE, ViewMode.defaultFor(Language.of(Path.of("A.java"), 10)));
    assertEquals(ViewMode.PREVIEW, ViewMode.SPLIT.next());
    assertEquals(ViewMode.SOURCE, ViewMode.PREVIEW.next());
    assertEquals(ViewMode.SPLIT, ViewMode.SOURCE.next());
  }

  @Test
  @DisplayName("MDV-1.2 common Markdown and GFM are rendered")
  void blocksAndInlines() {
    assertTrue(html("# Title").contains("<h1><a name=\"title\"></a>Title</h1>"));
    assertTrue(html("Sub\n---").contains("<h2>"), "setext h2");
    assertTrue(html("Top\n===").contains("<h1>"), "setext h1");
    assertEquals("<p>a <b>bold</b> <i>it</i> <strike>gone</strike> <code>x &lt; y</code></p>",
        html("a **bold** *it* ~~gone~~ `x < y`"));
    assertEquals("<p>snake_case_name</p>", html("snake_case_name"), "no intraword _ emphasis");
    assertEquals("<pre><code>int a = 1;\n&lt;b&gt;</code></pre>", html("```java\nint a = 1;\n<b>\n```"));
    String list = html("- one\n- two\n  - nested\n- [ ] todo\n- [x] done");
    assertTrue(list.startsWith("<ul><li>one</li><li>two<ul><li>nested</li></ul></li>"), list);
    assertTrue(list.contains("<li>☐ todo</li><li>☑ done</li>"), list);
    assertTrue(html("3. c\n4. d").startsWith("<ol start=\"3\"><li>c</li>"));
    assertEquals("<blockquote><p>quoted <b>text</b></p></blockquote>", html("> quoted **text**"));
    String table = html("| Name | Qty |\n|:-----|----:|\n| a | 1 |");
    assertTrue(table.contains("<th align=\"left\">Name</th><th align=\"right\">Qty</th>"), table);
    assertTrue(table.contains("<td align=\"left\">a</td><td align=\"right\">1</td>"), table);
    assertEquals("<p><a href=\"https://x.org/a\">site</a> and <a href=\"https://y.org\">https://y.org</a>.</p>",
        html("[site](https://x.org/a \"t\") and https://y.org."));
    assertEquals("<hr>", html("***"));
    assertEquals("<p>line one<br>line two</p>", html("line one  \nline two"));
    assertEquals("<p>*not emphasis*</p>", html("\\*not emphasis\\*"));
  }

  @Test
  @DisplayName("MDV-1.3 raw HTML is shown as text")
  void rawHtmlEscaped() {
    String out = html("<script>alert(1)</script>\n\n<img src=x>");
    assertFalse(out.contains("<script"), out);
    assertFalse(out.contains("<img"), out);
    assertTrue(out.contains("&lt;script&gt;alert(1)&lt;/script&gt;"), out);
  }

  @Test
  @DisplayName("MDV-1.4 remote images are not downloaded; local images are shown")
  void images() throws IOException {
    Files.createDirectories(dir.resolve("img"));
    Path png = Files.write(dir.resolve("img/b.png"), new byte[] {1});
    String out = MarkdownRenderer.render("![logo](https://example.com/a.png) ![local](img/b.png)", dir);
    assertTrue(out.contains("<a href=\"https://example.com/a.png\">logo</a>"), out);
    assertFalse(out.contains("<img src=\"https"), out);
    assertTrue(out.contains("<img src=\"" + png.toUri() + "\" alt=\"local\">"), out);
    assertTrue(MarkdownRenderer.render("![gone](missing.png)", dir).contains("[gone]"));
  }

  @Test
  @DisplayName("MDV-1.5 the preview follows edits after a short pause")
  void previewFollowsEdits() throws Exception {
    MarkdownPreview[] preview = new MarkdownPreview[1];
    SwingUtilities.invokeAndWait(
        () -> {
          preview[0] = new MarkdownPreview(dir, (f, a) -> {});
          preview[0].renderNow("# First");
        });
    assertTrue(preview[0].renderedText().contains("First"));
    CountDownLatch rendered = new CountDownLatch(1);
    long[] elapsed = new long[1];
    long t0 = System.nanoTime();
    SwingUtilities.invokeAndWait(
        () -> {
          preview[0].onRendered(
              () -> {
                elapsed[0] = (System.nanoTime() - t0) / 1_000_000;
                rendered.countDown();
              });
          preview[0].scheduleUpdate("# Second **edit**");
        });
    assertTrue(rendered.await(2, TimeUnit.SECONDS), "preview did not update");
    assertTrue(preview[0].renderedText().contains("Second edit"), preview[0].renderedText());
    assertTrue(elapsed[0] <= 300 + 150, "updated after " + elapsed[0] + " ms");
  }

  @Test
  @DisplayName("MDV-1.6 links open files in the IDE, the browser, or scroll to an anchor")
  void links() {
    Links.Target file = Links.resolve(dir, "docs/spec.md#intro");
    Links.OpenFile f = assertInstanceOf(Links.OpenFile.class, file);
    assertEquals(dir.resolve("docs/spec.md").normalize(), f.file());
    assertEquals("intro", f.anchor());
    assertInstanceOf(Links.Browse.class, Links.resolve(dir, "https://example.com/x"));
    assertEquals(new Links.Anchor("setup"), Links.resolve(dir, "#setup"));
    assertInstanceOf(Links.Ignore.class, Links.resolve(dir, "javascript:alert(1)"));
    assertEquals(dir.resolve("my file.md").normalize(),
        ((Links.OpenFile) Links.resolve(dir, "my%20file.md")).file());
  }
}
