package ide.workspace;

import java.net.URI;
import java.nio.file.Path;
import java.util.Locale;

/** HTML pages, which are opened in the Mac's browser rather than rendered here (WSP-6, D16). UI-free. */
public final class WebPages {
  private WebPages() {}

  /** Whether {@code file}'s name marks it as an HTML page (WSP-6.1). */
  public static boolean isWebPage(Path file) {
    Path name = file.getFileName();
    if (name == null) return false;
    String n = name.toString().toLowerCase(Locale.ROOT);
    return n.endsWith(".html") || n.endsWith(".htm") || n.endsWith(".xhtml");
  }

  /** The escaped {@code file:} address the browser is given (WSP-6.2). */
  public static URI address(Path file) {
    return file.toAbsolutePath().normalize().toUri();
  }

  /** The status bar text after the page was handed to the browser (WSP-6.3). */
  public static String opened(Path file, boolean unsavedEdits) {
    String name = file.getFileName().toString();
    return unsavedEdits
        ? "Opened " + name + " in the browser as last saved; save (⌘S) to see your edits there"
        : "Opened " + name + " in the browser";
  }
}
