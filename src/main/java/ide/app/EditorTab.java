package ide.app;

import ide.editor.CodeEditor;
import ide.editor.CompletionPopup;
import ide.editor.EditorBuffer;
import ide.editor.ExternalChange;
import ide.editor.FindBar;
import ide.editor.Finder;
import ide.editor.JavaLexer;
import ide.editor.Language;
import ide.editor.LineGutter;
import ide.editor.Theme;
import ide.java.Completion;
import ide.java.Definition;
import ide.java.JavaService;
import ide.java.Problem;
import ide.markdown.MarkdownPreview;
import ide.markdown.ViewMode;
import java.awt.BorderLayout;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;

/** One open file: editor (+ gutter, find bar), optional Markdown preview, and Java intellisense hooks. */
final class EditorTab extends JPanel {
  /** What the tab needs from the window. */
  interface Host {
    void open(Path file, int offset, String anchor);

    void status(String message);

    void tabChanged(EditorTab tab);

    JavaService java();

    /** The open folder, for relative paths; may be null. */
    Path workspace();

    void selectInTree(Path file);

    void revealInFinder(Path file);

    /** Opens the Comment for Agent dialog for a comment on {@code file} (REV-1). */
    void commentForAgent(EditorTab tab, ide.review.ReviewComment draft);

    /** Opens an HTML file in the Mac's browser (WSP-6). */
    void openInBrowser(Path file);

    void copyToClipboard(String text);

    void findUsages(EditorTab tab, int offset);

    /** A jump inside this tab is about to happen; remember where it leaves (EDT-8). */
    void willJump();
  }

  private static final int PROBLEMS_DELAY = 400;
  private static final int DOT_DELAY = 120;

  final EditorBuffer buffer;
  final CodeEditor editor;
  private final Host host;
  private final JScrollPane scroll;
  private final FindBar findBar;
  private final MarkdownPreview preview;
  private final boolean java;
  private final boolean readOnly;
  private final Timer problemsTimer;
  private final Timer dotTimer;
  private final CompletionPopup popup;
  private ViewMode mode;
  private List<Problem> problems = List.of();

  EditorTab(EditorBuffer buffer, Host host) {
    super(new BorderLayout());
    this.buffer = buffer;
    this.host = host;
    this.editor = new CodeEditor(buffer);
    scroll = new JScrollPane(editor);
    scroll.setRowHeaderView(new LineGutter(editor));
    scroll.setBorder(null);
    scroll.getVerticalScrollBar().setUnitIncrement(18);
    scroll.getViewport().setBackground(Theme.BACKGROUND);
    scroll.setBackground(Theme.BACKGROUND);
    setBackground(Theme.BACKGROUND);
    Styles.scrollBars(scroll, Theme.BACKGROUND);
    findBar = new FindBar(editor);
    add(findBar, BorderLayout.NORTH);

    Path dir = buffer.path().getParent();
    if (buffer.language() == Language.MARKDOWN) {
      preview = new MarkdownPreview(dir, (file, anchor) -> host.open(file, -1, anchor));
      preview.setBorder(null);
      preview.getViewport().setBackground(Theme.BACKGROUND);
      Styles.scrollBars(preview, Theme.BACKGROUND);
      preview.renderNow(buffer.text());
    } else {
      preview = null;
    }
    mode = ViewMode.defaultFor(buffer.language());
    layoutMode();

    java = buffer.language() == Language.JAVA && host.java() != null;
    readOnly = buffer.isReadOnly();
    problemsTimer = new Timer(PROBLEMS_DELAY, e -> analyse());
    problemsTimer.setRepeats(false);
    dotTimer = new Timer(DOT_DELAY, e -> complete());
    dotTimer.setRepeats(false);
    popup = java ? new CompletionPopup(editor) : null;

    buffer.history().onChange(() -> host.tabChanged(this));
    buffer.document()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                edited();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                edited();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}
            });
    editor.addCaretListener(e -> host.tabChanged(this));
    installContextMenu();
    if (readOnly) {
      editor.addKeyListener(
          new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
              if ((e.getModifiersEx() & Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()) == 0) {
                host.status(buffer.path().getFileName() + " is read-only (library source)");
              }
            }
          });
    }
    if (java) installJava();
    editor.setCaretPosition(0);
  }

  private void installJava() {
    editor.addKeyListener(
        new KeyAdapter() {
          @Override
          public void keyTyped(KeyEvent e) {
            if (e.getKeyChar() == '.') dotTimer.restart();
          }
        });
    editor.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.CTRL_DOWN_MASK), "ide-complete");
    editor.getActionMap()
        .put(
            "ide-complete",
            new AbstractAction() {
              @Override
              public void actionPerformed(ActionEvent e) {
                complete();
              }
            });
    int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    editor.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            if ((e.getModifiersEx() & menu) != 0 && SwingUtilities.isLeftMouseButton(e)) {
              int pos = editor.viewToModel2D(e.getPoint());
              if (pos >= 0) definition(pos);
            }
          }
        });
    analyse();
  }

  private void edited() {
    if (preview != null && mode != ViewMode.SOURCE) preview.scheduleUpdate(buffer.text());
    if (java) problemsTimer.restart();
  }

  // ---- view modes (MDV-1.1)

  private void layoutMode() {
    BorderLayout layout = (BorderLayout) getLayout();
    java.awt.Component center = layout.getLayoutComponent(BorderLayout.CENTER);
    if (center != null) remove(center);
    if (preview == null || mode == ViewMode.SOURCE) {
      add(scroll, BorderLayout.CENTER);
    } else if (mode == ViewMode.PREVIEW) {
      preview.renderNow(buffer.text());
      add(preview, BorderLayout.CENTER);
    } else {
      JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, scroll, preview);
      Styles.split(split, Theme.BACKGROUND, Theme.BACKGROUND);
      split.setResizeWeight(0.5);
      preview.renderNow(buffer.text());
      add(split, BorderLayout.CENTER);
      SwingUtilities.invokeLater(() -> split.setDividerLocation(0.5));
    }
    revalidate();
    repaint();
  }

  void cycleView() {
    if (preview == null) {
      host.status("Preview is for Markdown files");
      return;
    }
    mode = mode.next();
    layoutMode();
    host.status("View: " + mode.name().toLowerCase());
  }

  // ---- Java (JIN-2..4)

  private void analyse() {
    if (!java || readOnly) return; // a library file compiled as project source would be all noise
    host.java().problems(this, buffer.path(), buffer.text(), this::showProblems);
  }

  private void showProblems(List<Problem> list) {
    problems = list;
    List<CodeEditor.Marker> markers = new ArrayList<>();
    for (Problem p : list) {
      markers.add(
          new CodeEditor.Marker(
              p.start(), p.end(),
              switch (p.kind()) {
                case ERROR -> Theme.ERROR;
                case WARNING -> Theme.WARNING;
                case UNRESOLVED -> Theme.UNRESOLVED;
              },
              p.kind() == Problem.Kind.UNRESOLVED,
              (p.kind() == Problem.Kind.UNRESOLVED ? "Unresolved (classpath on disk may be incomplete): " : "")
                  + p.message()));
    }
    editor.setMarkers(markers);
    host.tabChanged(this);
  }

  String problemSummary() {
    if (readOnly) return "Read-only";
    if (!java) return "";
    long errors = problems.stream().filter(p -> p.kind() == Problem.Kind.ERROR).count();
    long unresolved = problems.stream().filter(p -> p.kind() == Problem.Kind.UNRESOLVED).count();
    long warnings = problems.size() - errors - unresolved;
    if (problems.isEmpty()) return "No problems";
    StringBuilder s = new StringBuilder();
    if (errors > 0) s.append(errors).append(errors == 1 ? " error" : " errors");
    if (warnings > 0) s.append(s.isEmpty() ? "" : ", ").append(warnings).append(warnings == 1 ? " warning" : " warnings");
    if (unresolved > 0) s.append(s.isEmpty() ? "" : ", ").append(unresolved).append(" unresolved");
    return s.toString();
  }

  void complete() {
    if (!java || readOnly) return;
    int caret = editor.getCaretPosition();
    if (!isCodeAt(caret)) return;
    host.java()
        .complete(
            this, buffer.path(), buffer.text(), caret,
            result -> {
              List<CompletionPopup.Item> items = new ArrayList<>();
              for (Completion c : result.items()) {
                items.add(
                    new CompletionPopup.Item(
                        c.label(), c.name(), c.insert(), c.detail(), kindLabel(c.kind()), c.caretBack()));
              }
              if (editor.isFocusOwner()) popup.show(result.replaceStart(), items);
            });
  }

  private static String kindLabel(Completion.Kind k) {
    return switch (k) {
      case LOCAL -> "v";
      case FIELD -> "f";
      case METHOD -> "m";
      case TYPE -> "T";
      case PACKAGE -> "p";
      case KEYWORD -> "k";
    };
  }

  private boolean isCodeAt(int offset) {
    Element root = buffer.document().getDefaultRootElement();
    int line = root.getElementIndex(offset);
    Element el = root.getElement(line);
    try {
      String text = buffer.document().getText(el.getStartOffset(), offset - el.getStartOffset());
      int state = editor.lexerStateAt(line);
      return JavaLexer.isCodeAt(text, state, text.length());
    } catch (BadLocationException e) {
      return true;
    }
  }

  // ---- context menu (EDT-6) and Find Usages (JIN-5)

  private void installContextMenu() {
    editor.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            popup(e);
          }

          @Override
          public void mouseReleased(MouseEvent e) {
            popup(e);
          }

          private void popup(MouseEvent e) {
            if (!e.isPopupTrigger()) return;
            int pos = editor.viewToModel2D(e.getPoint());
            boolean inSelection = pos >= editor.getSelectionStart() && pos < editor.getSelectionEnd();
            if (pos >= 0 && !inSelection) editor.setCaretPosition(pos);
            contextMenu().show(editor, e.getX(), e.getY());
          }
        });
  }

  private javax.swing.JPopupMenu contextMenu() {
    javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
    int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    boolean selection = editor.getSelectionStart() != editor.getSelectionEnd();
    menuItem(m, "Cut", KeyStroke.getKeyStroke(KeyEvent.VK_X, menu), editor::cut, selection && !readOnly);
    menuItem(m, "Copy", KeyStroke.getKeyStroke(KeyEvent.VK_C, menu), editor::copy, selection);
    menuItem(m, "Paste", KeyStroke.getKeyStroke(KeyEvent.VK_V, menu), editor::paste, !readOnly);
    m.addSeparator();
    menuItem(m, "Copy Path", MainWindow.COPY_PATH, this::copyPath, true);
    menuItem(m, "Copy Relative Path", MainWindow.COPY_RELATIVE_PATH, this::copyRelativePath, true);
    menuItem(m, "Copy Reference", MainWindow.COPY_REFERENCE, this::copyReference, true);
    menuItem(m, "Comment for Agent…", MainWindow.COMMENT_FOR_AGENT, this::commentForAgent, true);
    if (java) {
      m.addSeparator();
      menuItem(m, "Go to Definition", KeyStroke.getKeyStroke(KeyEvent.VK_F12, 0), this::goToDefinition, true);
      menuItem(m, "Find Usages", MainWindow.FIND_USAGES, this::findUsages, true);
    }
    m.addSeparator();
    if (ide.workspace.WebPages.isWebPage(buffer.path())) {
      menuItem(m, "Open in Browser", MainWindow.OPEN_IN_BROWSER, () -> host.openInBrowser(buffer.path()), true);
    }
    menuItem(m, "Select in Tree", null, () -> host.selectInTree(buffer.path()), true);
    menuItem(m, "Reveal in Finder", null, () -> host.revealInFinder(buffer.path()), true);
    return m;
  }

  private static void menuItem(javax.swing.JPopupMenu m, String name, KeyStroke key, Runnable r, boolean enabled) {
    javax.swing.JMenuItem it = new javax.swing.JMenuItem(name);
    if (key != null) it.setAccelerator(key);
    it.setEnabled(enabled);
    it.addActionListener(e -> r.run());
    m.add(it);
  }

  void copyPath() {
    host.copyToClipboard(ide.workspace.PathRefs.absolute(buffer.path()));
  }

  void copyRelativePath() {
    host.copyToClipboard(ide.workspace.PathRefs.relative(host.workspace(), buffer.path()));
  }

  void copyReference() {
    host.copyToClipboard(
        ide.workspace.PathRefs.reference(host.workspace(), buffer.path(), buffer.document().getDefaultRootElement(),
            editor.getSelectionStart(), editor.getSelectionEnd()));
  }

  void commentForAgent() {
    String file = ide.workspace.PathRefs.relative(host.workspace(), buffer.path());
    host.commentForAgent(this, ide.review.ReviewComment.of(file, buffer.document(), editor.getSelectionStart(),
        editor.getSelectionEnd(), ""));
  }

  JScrollPane scroll() {
    return scroll;
  }

  void findUsages() {
    if (!java) {
      host.status("Find usages is for Java files");
      return;
    }
    host.findUsages(this, editor.getCaretPosition());
  }

  void goToDefinition() {
    if (!java) {
      host.status("Go to definition is for Java files");
      return;
    }
    definition(editor.getCaretPosition());
  }

  private void definition(int offset) {
    host.status("Finding definition…");
    host.java()
        .definition(
            this, buffer.path(), buffer.text(), offset,
            d -> {
              switch (d) {
                case Definition.Source s -> {
                  host.status(" ");
                  host.open(s.file(), s.offset(), "");
                }
                case Definition.External ext -> host.status(ext.qualifiedName() + " (no source or class to show)");
                case Definition.None n -> host.status("No definition found");
              }
            });
  }

  // ---- file operations

  String title() {
    String name = buffer.path().getFileName().toString();
    if (readOnly) return name + " (read-only)";
    if (buffer.isDeleted()) return name + " (deleted)";
    return buffer.isDirty() ? name + " ●" : name;
  }

  boolean save() {
    if (readOnly) {
      host.status(buffer.path().getFileName() + " is read-only (library source): not saved");
      return true;
    }
    try {
      buffer.save();
      host.status("Saved " + buffer.path().getFileName());
      host.tabChanged(this);
      return true;
    } catch (IOException e) {
      JOptionPane.showMessageDialog(this, "Could not save " + buffer.path() + ":\n" + e.getMessage(), "Save failed",
          JOptionPane.ERROR_MESSAGE);
      return false;
    }
  }

  /** EDT-5: on focus/tab switch. */
  void checkDisk() {
    int caret = editor.getCaretPosition();
    ExternalChange change = buffer.checkDisk();
    switch (change) {
      case RELOAD -> afterReload(caret);
      case ASK -> {
        int choice =
            JOptionPane.showOptionDialog(
                this,
                buffer.path().getFileName() + " changed on disk, and you have unsaved edits.",
                "File changed",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE,
                null,
                new Object[] {"Reload from disk", "Keep my edits"},
                "Keep my edits");
        if (choice == 0) {
          try {
            buffer.reload();
            afterReload(caret);
          } catch (IOException e) {
            host.status("Could not reload: " + e.getMessage());
          }
        } else {
          buffer.keepMine();
        }
      }
      case DELETED -> host.tabChanged(this);
      case NONE -> {}
    }
  }

  void reloadFromDisk() {
    try {
      int caret = editor.getCaretPosition();
      buffer.reload();
      afterReload(caret);
    } catch (IOException e) {
      host.status("Could not reload: " + e.getMessage());
    }
  }

  private void afterReload(int caret) {
    editor.setCaretPosition(Math.min(caret, buffer.document().getLength()));
    if (preview != null) preview.renderNow(buffer.text());
    analyse();
    host.status("Reloaded " + buffer.path().getFileName() + " (changed on disk)");
    host.tabChanged(this);
  }

  void find() {
    findBar.open();
  }

  void findNext(boolean forward) {
    findBar.findNext(forward);
  }

  void goToLine() {
    String in = JOptionPane.showInputDialog(this, "Go to line:", "Go to Line", JOptionPane.PLAIN_MESSAGE);
    if (in == null) return;
    try {
      int target = Finder.lineStart(buffer.document(), Integer.parseInt(in.strip()));
      host.willJump();
      editor.reveal(target);
    } catch (NumberFormatException e) {
      host.status("Not a line number: " + in);
    }
  }

  void scrollPreviewTo(String anchor) {
    if (preview != null && anchor != null && !anchor.isEmpty()) {
      SwingUtilities.invokeLater(() -> preview.pane().scrollToReference(anchor));
    }
  }

  void focusEditor() {
    SwingUtilities.invokeLater(editor::requestFocusInWindow);
  }

  void dispose() {
    problemsTimer.stop();
    dotTimer.stop();
    if (popup != null) popup.hide();
  }
}
