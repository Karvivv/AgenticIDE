package ide.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WebPagesTest {
  @TempDir Path dir;

  @Test
  @DisplayName("WSP-6.1 only HTML files offer Open in Browser")
  void onlyHtml() {
    for (String yes : List.of("index.html", "Report.HTM", "page.xhtml", "docs/site/a.Html")) {
      assertTrue(WebPages.isWebPage(Path.of(yes)), yes);
    }
    for (String no : List.of("README.md", "Main.java", "notes.html.txt", "html", "BUILD.bazel")) {
      assertFalse(WebPages.isWebPage(Path.of(no)), no);
    }
    assertFalse(WebPages.isWebPage(Path.of("/")), "the root has no file name");
  }

  @Test
  @DisplayName("WSP-6.2 the browser gets the file's own escaped address")
  void address() throws Exception {
    Path page = Files.createDirectories(dir.resolve("my site")).resolve("résumé #1.html");
    Files.writeString(page, "<h1>hi</h1>");
    URI uri = WebPages.address(dir.resolve("my site/../my site/résumé #1.html"));
    assertEquals("file", uri.getScheme());
    assertFalse(uri.toASCIIString().contains(" "), "spaces are escaped");
    assertTrue(uri.getRawPath().contains("%23"), "# is escaped, not a fragment");
    assertEquals(null, uri.getFragment());
    assertTrue(Files.isSameFile(page, Path.of(uri)), "leads back to the same file");
  }

  @Test
  @DisplayName("WSP-6.3 unsaved edits are not saved; the status says the browser shows the saved version")
  void unsavedEdits() throws Exception {
    Path page = dir.resolve("index.html");
    Files.writeString(page, "<p>saved</p>");
    String dirty = WebPages.opened(page, true);
    assertTrue(dirty.contains("index.html") && dirty.contains("as last saved"), dirty);
    assertEquals("Opened index.html in the browser", WebPages.opened(page, false));
    assertEquals("<p>saved</p>", Files.readString(page), "opening never writes the file");
  }
}
