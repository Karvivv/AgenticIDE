package ide.markdown;

import java.awt.Desktop;
import java.awt.Point;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import javax.swing.JEditorPane;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.html.HTMLEditorKit;

/** Rendered Markdown that follows the source after a short pause, keeping its scroll position (MDV-1.5). */
public final class MarkdownPreview extends JScrollPane {
  public static final int DEBOUNCE_MILLIS = 250;
  /** Above this, the preview shows a notice instead (Swing's HTML layout gets slow). */
  public static final int MAX_CHARS = 1_000_000;

  private final JEditorPane pane = new JEditorPane();
  private final Path documentDir;
  private final Timer timer;
  private String pending = "";
  private Runnable onRendered = () -> {};

  /** @param openFile opens a linked file in the IDE: (path, anchor) */
  public MarkdownPreview(Path documentDir, BiConsumer<Path, String> openFile) {
    this.documentDir = documentDir;
    pane.setEditable(false);
    pane.setBackground(ide.editor.Theme.BACKGROUND);
    pane.setEditorKit(new HTMLEditorKit());
    pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    pane.addHyperlinkListener(
        e -> {
          if (e.getEventType() != HyperlinkEvent.EventType.ACTIVATED) return;
          switch (Links.resolve(documentDir, e.getDescription())) {
            case Links.Anchor a -> pane.scrollToReference(a.name());
            case Links.Browse b -> browse(b);
            case Links.OpenFile f -> openFile.accept(f.file(), f.anchor());
            case Links.Ignore i -> {}
          }
        });
    setViewportView(pane);
    setBorder(null);
    getVerticalScrollBar().setUnitIncrement(16);
    timer = new Timer(DEBOUNCE_MILLIS, e -> renderNow(pending));
    timer.setRepeats(false);
  }

  private static void browse(Links.Browse b) {
    try {
      if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(b.uri());
    } catch (Exception ignored) {
      // No browser: nothing to do.
    }
  }

  /** Called on every edit; renders once typing pauses. */
  public void scheduleUpdate(String markdown) {
    pending = markdown;
    timer.restart();
  }

  /** Renders immediately, keeping the scroll position. */
  public void renderNow(String markdown) {
    timer.stop();
    JViewport vp = getViewport();
    Point pos = vp.getViewPosition();
    String html =
        markdown.length() > MAX_CHARS
            ? "<html><body><p><i>This file is too large to preview (" + markdown.length() / 1024 + " KB).</i></p></body></html>"
            : MarkdownRenderer.page(markdown, documentDir);
    pane.setText(html);
    SwingUtilities.invokeLater(
        () -> {
          vp.setViewPosition(pos);
          onRendered.run();
        });
  }

  /** Plain text of what is rendered (for tests and the status bar). */
  public String renderedText() {
    try {
      return pane.getDocument().getText(0, pane.getDocument().getLength());
    } catch (javax.swing.text.BadLocationException e) {
      return "";
    }
  }

  public void onRendered(Runnable r) {
    onRendered = r;
  }

  public JEditorPane pane() {
    return pane;
  }
}
