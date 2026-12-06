package ide.app;

import ide.editor.EditorBuffer;
import ide.editor.OpenFiles;
import ide.editor.TextFiles;
import ide.editor.Theme;
import ide.java.JavaService;
import ide.java.LibrarySources;
import ide.workspace.NavigationHistory;
import ide.workspace.PathRefs;
import ide.workspace.RecentFolders;
import ide.workspace.WebPages;
import ide.workspace.Session;
import ide.workspace.FileIndex;
import ide.workspace.FileNode;
import ide.workspace.FileTreeModel;
import java.awt.BorderLayout;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/** The window: file tree, tabs, status bar, menus. */
final class MainWindow extends JFrame implements EditorTab.Host {
  private static final Preferences PREFS = Preferences.userNodeForPackage(MainWindow.class);
  private static final int MENU = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
  private static final int INDEX_DELAY_MILLIS = 500;
  static final KeyStroke COPY_PATH = KeyStroke.getKeyStroke(KeyEvent.VK_C, MENU | InputEvent.SHIFT_DOWN_MASK);
  static final KeyStroke COPY_RELATIVE_PATH = null;
  static final KeyStroke COPY_REFERENCE =
      KeyStroke.getKeyStroke(KeyEvent.VK_C, MENU | InputEvent.SHIFT_DOWN_MASK | InputEvent.ALT_DOWN_MASK);
  static final KeyStroke OPEN_IN_BROWSER = KeyStroke.getKeyStroke(KeyEvent.VK_B, MENU | InputEvent.ALT_DOWN_MASK);
  static final KeyStroke COMMENT_FOR_AGENT = KeyStroke.getKeyStroke(KeyEvent.VK_M, MENU | InputEvent.SHIFT_DOWN_MASK);
  static final KeyStroke FIND_USAGES = KeyStroke.getKeyStroke(KeyEvent.VK_F7, InputEvent.ALT_DOWN_MASK);

  private final JTabbedPane tabs = new JTabbedPane();
  private final OpenFiles<EditorTab> open = new OpenFiles<>();
  private final JLabel status = new JLabel(" ");
  private final JLabel position = new JLabel(" ");
  private final JTree tree = new JTree(new Object[0]);
  private final JScrollPane treeScroll = new JScrollPane(tree);
  private final JSplitPane split;
  private final JSplitPane editorSplit;
  private final UsagesPanel usages;
  private Path workspace;
  private FileTreeModel model;
  private volatile FileIndex index;
  private JavaService java;
  private Runnable onFirstProblems;
  private final JMenu recentMenu = new JMenu("Open Recent");
  /** Back/Forward through this window's jumps (EDT-8). */
  private final NavigationHistory nav = new NavigationHistory();
  private boolean navigating;
  private final JMenu windowMenu = new JMenu("Window");
  private final javax.swing.JCheckBoxMenuItem askWhere = new javax.swing.JCheckBoxMenuItem("Ask Where to Open Folders");
  private long lastActive = System.currentTimeMillis();
  /** Releases this window's Java analysis after 10 idle minutes (PRF-1.5). */
  private final javax.swing.Timer idleCheck = new javax.swing.Timer(60_000, e -> releaseIfIdle());
  private static final boolean BENCH = Boolean.getBoolean("ide.bench");
  /** Restore runs after the window is on screen (PRF-1.2); suppresses session saves while it runs. */
  private Runnable pendingRestore;
  private boolean restoring;
  private boolean closingAll;
  private final javax.swing.Timer sessionSaver = new javax.swing.Timer(800, e -> saveSession());

  MainWindow() {
    super("AgenticIDE");
    setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
    tabs.addChangeListener(
        e -> {
          EditorTab t = current();
          if (t != null) {
            t.checkDisk();
            t.focusEditor();
          }
          updateStatus();
          sessionSaver.restart();
        });
    sessionSaver.setRepeats(false);
    tree.setRootVisible(false);
    tree.setShowsRootHandles(true);
    tree.setToggleClickCount(1);
    tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
    Styles.tree(tree);
    Styles.tabs(tabs);
    tree.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            treePopup(e);
          }

          @Override
          public void mouseReleased(MouseEvent e) {
            treePopup(e);
          }

          @Override
          public void mouseClicked(MouseEvent e) {
            if (e.isPopupTrigger() || !SwingUtilities.isLeftMouseButton(e) || e.isControlDown()) return;
            TreePath p = tree.getPathForLocation(e.getX(), e.getY());
            if (p != null && p.getLastPathComponent() instanceof FileNode n && !n.isDirectory()) {
              open(n.path(), -1, "");
            }
          }
        });
    tree.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "ide-open");
    tree.getActionMap()
        .put(
            "ide-open",
            new AbstractAction() {
              @Override
              public void actionPerformed(ActionEvent e) {
                TreePath p = tree.getSelectionPath();
                if (p != null && p.getLastPathComponent() instanceof FileNode n && !n.isDirectory()) {
                  open(n.path(), -1, "");
                }
              }
            });
    treeScroll.setBorder(null);
    treeScroll.setMinimumSize(new Dimension(120, 0));
    treeScroll.getViewport().setBackground(Theme.SIDEBAR);
    Styles.scrollBars(treeScroll, Theme.SIDEBAR);
    usages = new UsagesPanel(() -> workspace, u -> open(u.file(), u.offset(), ""), this::hideUsages);
    editorSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, null);
    Styles.split(editorSplit, Theme.BACKGROUND, Theme.SIDEBAR);
    editorSplit.setResizeWeight(1.0);
    editorSplit.setBackground(Theme.BACKGROUND);
    tabs.setBorder(null);
    split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, treeScroll, editorSplit);
    Styles.split(split, Theme.SIDEBAR, Theme.BACKGROUND);
    split.setDividerLocation(PREFS.getInt("treeWidth", 260));
    JPanel bar = new JPanel(new BorderLayout());
    bar.setBackground(Theme.SIDEBAR);
    bar.setBorder(BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER), BorderFactory.createEmptyBorder(4, 12, 4, 12)));
    status.setFont(status.getFont().deriveFont(12f));
    position.setFont(position.getFont().deriveFont(12f));
    status.setForeground(Theme.MUTED);
    position.setForeground(Theme.MUTED);
    bar.add(status, BorderLayout.CENTER);
    bar.add(position, BorderLayout.EAST);
    getContentPane().setBackground(Theme.SIDEBAR);
    split.setBackground(Theme.SIDEBAR);
    getContentPane().add(split, BorderLayout.CENTER);
    getContentPane().add(bar, BorderLayout.SOUTH);
    setJMenuBar(menus());
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowActivated(WindowEvent e) {
            lastActive = System.currentTimeMillis();
            Windows.activated(MainWindow.this);
            refreshFromDisk();
          }

          @Override
          public void windowOpened(WindowEvent e) {
            Runnable r = pendingRestore;
            pendingRestore = null;
            if (r != null) r.run();
          }

          @Override
          public void windowDeactivated(WindowEvent e) {
            lastActive = System.currentTimeMillis();
            saveSession(); // keeps carets current if the app is killed rather than quit
          }

          @Override
          public void windowClosing(WindowEvent e) {
            Windows.close(MainWindow.this);
          }
        });
    int w = PREFS.getInt("w", 1280);
    int h = PREFS.getInt("h", 820);
    setSize(w, h);
    setLocationByPlatform(true);
    idleCheck.start();
  }

  private void releaseIfIdle() {
    if (java != null && java.isLoaded()
        && JavaService.idleReleaseDue(isActive(), lastActive, System.currentTimeMillis())) {
      java.release();
    }
  }

  // ---------------------------------------------------------------- windows (WSP-5)

  /** Opens a folder the user picked: here, in a new window, or by bringing its window forward (WSP-5.1, 5.2). */
  void openFolder(Path folder) {
    Path f = folder.toAbsolutePath().normalize();
    switch (FolderOpening.decide(f, workspace, Windows.foldersExcept(this), PREFS.get("openFolderIn", null))) {
      case FOCUS -> Windows.bringToFront(Windows.withFolder(f));
      case THIS -> openWorkspace(f);
      case NEW -> Windows.open(f);
      case ASK -> askWhereToOpen(f);
    }
  }

  private void askWhereToOpen(Path f) {
    JCheckBox remember = new JCheckBox("Don't ask again");
    JPanel msg = new JPanel(new GridLayout(0, 1, 0, 4));
    msg.setOpaque(false);
    JLabel q = new JLabel("Open \u201c" + f.getFileName() + "\u201d in this window or in a new one?");
    q.setFont(q.getFont().deriveFont(Font.BOLD));
    JLabel where = new JLabel(home(f));
    where.setForeground(Theme.MUTED);
    msg.add(q);
    msg.add(where);
    msg.add(remember);
    Object[] options = {"New Window", "This Window", "Cancel"};
    JOptionPane pane = new JOptionPane(msg, JOptionPane.QUESTION_MESSAGE, JOptionPane.DEFAULT_OPTION,
        new javax.swing.ImageIcon(new BaseMultiResolutionImage(AppIcon.render(64), AppIcon.render(128))),
        options, "This Window");
    javax.swing.JDialog d = pane.createDialog(this, "Open Folder");
    d.setModalityType(Dialog.ModalityType.DOCUMENT_MODAL);
    d.getRootPane().putClientProperty("apple.awt.documentModalSheet", Boolean.TRUE);
    d.setVisible(true);
    Object choice = pane.getValue();
    d.dispose();
    if ("This Window".equals(choice)) {
      if (remember.isSelected()) rememberWhere(FolderOpening.REMEMBER_THIS);
      openWorkspace(f);
    } else if ("New Window".equals(choice)) {
      if (remember.isSelected()) rememberWhere(FolderOpening.REMEMBER_NEW);
      Windows.open(f);
    }
  }

  private static void rememberWhere(String value) {
    if (value == null) PREFS.remove("openFolderIn");
    else PREFS.put("openFolderIn", value);
    Windows.changed();
  }

  /** The Window menu: every open window, this one ticked (WSP-5). */
  void rebuildWindowMenu() {
    windowMenu.removeAll();
    item(windowMenu, "Minimize", KeyStroke.getKeyStroke(KeyEvent.VK_M, MENU), () -> setExtendedState(ICONIFIED));
    windowMenu.addSeparator();
    for (MainWindow w : Windows.all()) {
      javax.swing.JCheckBoxMenuItem it = new javax.swing.JCheckBoxMenuItem(
          w.workspace() == null ? "Welcome" : w.workspace().getFileName() + "  —  " + home(w.workspace().getParent()));
      it.setSelected(w == this);
      it.addActionListener(e -> Windows.bringToFront(w));
      windowMenu.add(it);
    }
    askWhere.setSelected(PREFS.get("openFolderIn", null) == null);
  }

  /** Closes this window's project and analysis; false if the user cancelled (unsaved edits). */
  boolean prepareClose() {
    saveSession();
    if (!closeAllTabs()) return false;
    PREFS.putInt("w", getWidth());
    PREFS.putInt("h", getHeight());
    PREFS.putInt("treeWidth", split.getDividerLocation());
    sessionSaver.stop();
    idleCheck.stop();
    if (java != null) java.close();
    return true;
  }

  // ---------------------------------------------------------------- workspace (WSP)

  void openWorkspace(Path dir) {
    saveSession(); // the folder being left
    if (!closeAllTabs()) return;
    nav.clear(); // history belongs to a project
    if (java != null) java.close();
    workspace = dir.toAbsolutePath().normalize();
    if (!BENCH) PREFS.put("lastWorkspace", workspace.toString()); // bench runs must not change the user's (PRF-1.6)
    setTitle(workspace.getFileName() + " — AgenticIDE");
    model = new FileTreeModel(FileNode.root(workspace));
    tree.setModel(model);
    java = new JavaService(workspace, SwingUtilities::invokeLater);
    java.onStatus(s -> SwingUtilities.invokeLater(() -> status(s)));
    index = null;
    Path ws = workspace;
    Thread t =
        new Thread(
            () -> {
              try {
                Thread.sleep(INDEX_DELAY_MILLIS); // let the window paint first (PRF-1.2)
              } catch (InterruptedException e) {
                return;
              }
              FileIndex built = FileIndex.build(ws);
              if (ws.equals(workspace)) index = built;
            },
            "file-index");
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);
    t.start();
    status("Opened " + workspace);
    rememberRecent(workspace);
    restoreSession();
    Windows.changed();
  }

  // ---------------------------------------------------------------- recent folders and sessions (WSP-1.5, 1.6)

  private List<Path> recentFolders() {
    return RecentFolders.existing(RecentFolders.decode(PREFS.get("recentFolders", null)));
  }

  private void rememberRecent(Path folder) {
    if (BENCH) return;
    PREFS.put("recentFolders", RecentFolders.encode(RecentFolders.add(recentFolders(), folder)));
    rebuildRecentMenu();
  }

  private void rebuildRecentMenu() {
    recentMenu.removeAll();
    List<Path> recent = recentFolders();
    for (Path p : recent) {
      JMenuItem it = new JMenuItem(p.getFileName() + "  —  " + home(p.getParent()));
      it.addActionListener(e -> openFolder(p));
      recentMenu.add(it);
    }
    if (recent.isEmpty()) {
      JMenuItem none = new JMenuItem("No recent folders");
      none.setEnabled(false);
      recentMenu.add(none);
    }
    recentMenu.addSeparator();
    JMenuItem clear = new JMenuItem("Clear Recently Opened");
    clear.setEnabled(!recent.isEmpty());
    clear.addActionListener(e -> {
      PREFS.remove("recentFolders");
      rebuildRecentMenu();
    });
    recentMenu.add(clear);
  }

  /** "~/git/x" for paths under the home folder. */
  static String home(Path p) {
    if (p == null) return "";
    Path h = Path.of(System.getProperty("user.home"));
    return p.startsWith(h) ? "~/" + h.relativize(p).toString().replace(File.separatorChar, '/') : p.toString();
  }

  private static String sessionKey(Path folder) {
    try {
      byte[] d = MessageDigest.getInstance("SHA-256")
          .digest(folder.toString().getBytes(StandardCharsets.UTF_8));
      return "session." + HexFormat.of().formatHex(d, 0, 16);
    } catch (NoSuchAlgorithmException e) {
      return "session." + Integer.toHexString(folder.toString().hashCode());
    }
  }

  private void saveSession() {
    if (workspace == null || restoring || closingAll || pendingRestore != null || BENCH) return;
    List<Session.Tab> list = new ArrayList<>();
    int selected = -1;
    for (int i = 0; i < tabs.getTabCount(); i++) {
      if (tabs.getComponentAt(i) instanceof EditorTab t) {
        if (t == current()) selected = list.size();
        list.add(new Session.Tab(t.buffer.path(), t.editor.getCaretPosition()));
      }
    }
    PREFS.put(sessionKey(workspace), new Session(list, selected).encode());
  }

  /** Reopens the folder's last tabs (WSP-1.6), once the window is on screen. */
  private void restoreSession() {
    if (BENCH) return;
    Session s = Session.decode(PREFS.get(sessionKey(workspace), null)).existing();
    if (s.tabs().isEmpty()) return;
    Path folder = workspace;
    Runnable r = () -> {
      if (!folder.equals(workspace)) return;
      restoring = true;
      try {
        for (Session.Tab t : s.tabs()) open(t.file(), t.caret(), "");
        if (s.selected() >= 0) open(s.tabs().get(s.selected()).file(), -1, "");
      } finally {
        restoring = false;
      }
    };
    if (isShowing()) SwingUtilities.invokeLater(r);
    else pendingRestore = r;
  }

  /** The macOS folder panel (WSP-1.7); Swing's own chooser elsewhere. */
  private void chooseWorkspace() {
    if (isMac()) {
      System.setProperty("apple.awt.fileDialogForDirectories", "true");
      try {
        FileDialog d = new FileDialog(this, "Open Folder", FileDialog.LOAD);
        if (workspace != null && workspace.getParent() != null) d.setDirectory(workspace.getParent().toString());
        d.setVisible(true);
        if (d.getFile() != null) openFolder(Path.of(d.getDirectory(), d.getFile()));
      } finally {
        System.setProperty("apple.awt.fileDialogForDirectories", "false");
      }
      return;
    }
    JFileChooser chooser = new JFileChooser(workspace == null ? null : workspace.toFile());
    chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
    chooser.setDialogTitle("Open Folder");
    if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) openFolder(chooser.getSelectedFile().toPath());
  }

  void showEmpty() {
    tabs.addTab("Welcome", new WelcomePanel(recentFolders(), this::chooseWorkspace, this::openFolder));
  }

  private void refreshFromDisk() {
    if (model != null) model.refreshLoaded(tree);
    EditorTab t = current();
    if (t != null) t.checkDisk();
    for (EditorTab other : open.all()) if (other != t) other.checkDisk();
  }

  private void quickOpen() {
    FileIndex idx = index;
    if (workspace == null) {
      chooseWorkspace();
      return;
    }
    if (idx == null) {
      status("Still indexing files…");
      return;
    }
    new QuickOpenDialog(this, idx, rel -> open(idx.resolve(rel), -1, "")).setVisible(true);
  }

  // ---------------------------------------------------------------- tabs (EDT)

  @Override
  public void open(Path file, int offset, String anchor) {
    if (Files.isDirectory(file)) {
      openFolder(file);
      return;
    }
    if (!Files.exists(file)) {
      status("Not found: " + file);
      return;
    }
    NavigationHistory.Location from = currentLocation();
    boolean sameFile = from != null && from.file().equals(file.toAbsolutePath().normalize());
    if (!navigating && !restoring && from != null && !(sameFile && (offset < 0 || offset == from.offset()))) {
      nav.jumped(from);
    }
    for (int i = tabs.getTabCount() - 1; i >= 0; i--) {
      if (!(tabs.getComponentAt(i) instanceof EditorTab)) tabs.removeTabAt(i);
    }
    OpenFiles.Opened<EditorTab> o;
    try {
      o = open.openOrFocus(
          file,
          p -> {
            EditorBuffer b = EditorBuffer.open(p);
            b.setReadOnly(LibrarySources.isLibraryFile(LibrarySources.defaultRootPath(), p)); // JIN-3.6
            return new EditorTab(b, this);
          });
    } catch (TextFiles.BinaryFileException e) {
      status(e.getMessage() + " — not opened");
      return;
    } catch (IOException e) {
      JOptionPane.showMessageDialog(this, "Could not open " + file + ":\n" + e.getMessage(), "Open failed",
          JOptionPane.ERROR_MESSAGE);
      return;
    } catch (OutOfMemoryError e) {
      status("File too large to open");
      return;
    }
    EditorTab tab = o.tab();
    if (o.created()) {
      tabs.addTab(tab.title(), tab);
      int i = tabs.indexOfComponent(tab);
      tabs.setTabComponentAt(i, new TabHeader(tab));
      tabs.setToolTipTextAt(i, tab.buffer.path().toString());
    }
    tabs.setSelectedComponent(tab);
    if (offset >= 0) SwingUtilities.invokeLater(() -> tab.editor.reveal(offset));
    tab.scrollPreviewTo(anchor);
    tab.focusEditor();
    showInTree(tab.buffer.path());
  }

  @Override
  public void selectInTree(Path file) {
    if (model == null || !file.startsWith(workspace)) {
      status("Not in this folder: " + file.getFileName());
      return;
    }
    if (!treeScroll.isVisible()) toggleTree();
    showInTree(file);
    tree.requestFocusInWindow();
  }

  private void showInTree(Path file) {
    if (model == null || !file.startsWith(workspace)) return;
    FileNode node = model.getRoot();
    for (Path part : workspace.relativize(file)) {
      FileNode next = null;
      for (FileNode c : node.children()) {
        if (c.name().equals(part.toString())) {
          next = c;
          break;
        }
      }
      if (next == null) return;
      node = next;
    }
    TreePath path = FileTreeModel.pathOf(node);
    tree.setSelectionPath(path);
    tree.scrollPathToVisible(path);
  }

  private final class TabHeader extends JPanel {
    private final JLabel label = new JLabel();

    TabHeader(EditorTab tab) {
      super(new FlowLayout(FlowLayout.LEFT, 4, 0));
      setOpaque(false);
      JButton close = new JButton("✕");
      close.setForeground(Theme.MUTED);
      label.setForeground(Theme.FOREGROUND);
      label.setFont(label.getFont().deriveFont(12.5f));
      close.setToolTipText("Close (⌘W)");
      close.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
      close.setContentAreaFilled(false);
      close.setFocusable(false);
      close.setFont(close.getFont().deriveFont(10f));
      close.addActionListener(e -> closeTab(tab));
      add(label);
      add(close);
      label.setText(tab.title());
    }
  }

  @Override
  public void tabChanged(EditorTab tab) {
    int i = tabs.indexOfComponent(tab);
    if (i >= 0 && tabs.getTabComponentAt(i) instanceof TabHeader h) h.label.setText(tab.title());
    if (tab == current()) updateStatus();
    if (onFirstProblems != null && !tab.problemSummary().isEmpty()) {
      Runnable r = onFirstProblems;
      onFirstProblems = null;
      r.run();
    }
  }

  private EditorTab current() {
    return tabs.getSelectedComponent() instanceof EditorTab t ? t : null;
  }

  private boolean closeTab(EditorTab tab) {
    if (tab.buffer.isDirty()) {
      int c =
          JOptionPane.showConfirmDialog(
              this, "Save changes to " + tab.buffer.path().getFileName() + "?", "Unsaved changes",
              JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
      if (c == JOptionPane.CANCEL_OPTION || c == JOptionPane.CLOSED_OPTION) return false;
      if (c == JOptionPane.YES_OPTION && !tab.save()) return false;
    }
    tab.dispose();
    tabs.remove(tab);
    open.remove(tab.buffer.path());
    updateStatus();
    return true;
  }

  private boolean closeAllTabs() {
    closingAll = true;
    try {
      for (EditorTab t : open.all()) if (!closeTab(t)) return false;
      tabs.removeAll();
      return true;
    } finally {
      closingAll = false;
    }
  }



  // ---------------------------------------------------------------- status

  @Override
  public void status(String message) {
    status.setText(message == null || message.isEmpty() ? " " : message);
  }

  private void updateStatus() {
    EditorTab t = current();
    if (t == null) {
      position.setText(" ");
      return;
    }
    String problems = t.problemSummary();
    position.setText(
        (problems.isEmpty() ? "" : problems + "    ") + t.editor.caretPosition() + "    "
            + t.buffer.language().label() + "    " + t.buffer.charset().displayName()
            + ("\r\n".equals(t.buffer.lineSeparator()) ? "  CRLF" : ""));
  }

  @Override
  public JavaService java() {
    return java;
  }

  // ---------------------------------------------------------------- back and forward (EDT-8)

  private NavigationHistory.Location currentLocation() {
    EditorTab t = current();
    return t == null ? null : new NavigationHistory.Location(t.buffer.path(), t.editor.getCaretPosition());
  }

  @Override
  public void willJump() {
    if (!navigating && !restoring) nav.jumped(currentLocation());
  }

  void goBack() {
    navigate(true);
  }

  void goForward() {
    navigate(false);
  }

  private void navigate(boolean back) {
    NavigationHistory.Location here = currentLocation();
    java.util.function.Predicate<NavigationHistory.Location> exists = l -> Files.isRegularFile(l.file());
    NavigationHistory.Location target = back ? nav.back(here, exists) : nav.forward(here, exists);
    if (target == null) {
      status(back ? "Nothing to go back to" : "Nothing to go forward to");
      return;
    }
    navigating = true;
    try {
      open(target.file(), target.offset(), "");
    } finally {
      navigating = false;
    }
  }

  @Override
  public Path workspace() {
    return workspace;
  }

  @Override
  public void copyToClipboard(String text) {
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
    status("Copied " + text);
  }

  @Override
  public void revealInFinder(Path file) {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
      Desktop.getDesktop().browseFileDirectory(file.toFile());
    } else {
      status("Reveal in Finder is not supported here");
    }
  }

  /** Comment for Agent… (REV-1, REV-2). */
  @Override
  public void commentForAgent(EditorTab tab, ide.review.ReviewComment draft) {
    Path project = workspace != null ? workspace : tab.buffer.path().getParent();
    ReviewCommentCard.show(getRootPane(), tab.editor, tab.scroll(), draft, project, this::status);
  }

  /** Hands an HTML file to the browser macOS uses for web pages (WSP-6, D16); it never saves the file. */
  @Override
  public void openInBrowser(Path file) {
    if (!WebPages.isWebPage(file)) {
      status("Open in Browser works on .html, .htm and .xhtml files");
      return;
    }
    if (!Files.isRegularFile(file)) {
      status(file.getFileName() + " is not on disk");
      return;
    }
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
      status("Opening a browser is not supported here");
      return;
    }
    boolean unsaved = open.all().stream().anyMatch(t -> file.equals(t.buffer.path()) && t.buffer.isDirty());
    Thread.ofVirtual().start(() -> {
      String message;
      try {
        Desktop.getDesktop().browse(WebPages.address(file));
        message = WebPages.opened(file, unsaved);
      } catch (IOException | RuntimeException e) {
        message = "Could not open the browser: " + e.getMessage();
      }
      String m = message;
      SwingUtilities.invokeLater(() -> status(m));
    });
  }

  // ---------------------------------------------------------------- find usages (JIN-5)

  @Override
  public void findUsages(EditorTab tab, int offset) {
    if (java == null) return;
    String text = tab.buffer.text();
    int s = offset;
    int e = offset;
    while (s > 0 && Character.isJavaIdentifierPart(text.charAt(s - 1))) s--;
    while (e < text.length() && Character.isJavaIdentifierPart(text.charAt(e))) e++;
    if (s == e) {
      status("Put the caret on a name to find its usages");
      return;
    }
    usages.searching(text.substring(s, e));
    showUsages();
    java.usages(tab.buffer.path(), text, offset, usages::show);
  }

  private void showUsages() {
    if (editorSplit.getBottomComponent() == usages) return;
    editorSplit.setBottomComponent(usages);
    int h = editorSplit.getHeight();
    editorSplit.setDividerLocation(Math.max(120, h - PREFS.getInt("usagesHeight", 220)));
  }

  private void hideUsages() {
    if (editorSplit.getBottomComponent() != usages) return;
    PREFS.putInt("usagesHeight", editorSplit.getHeight() - editorSplit.getDividerLocation());
    editorSplit.setBottomComponent(null);
    EditorTab t = current();
    if (t != null) t.focusEditor();
  }

  // ---------------------------------------------------------------- tree context menu (WSP-4)

  private void treePopup(MouseEvent e) {
    if (!e.isPopupTrigger()) return;
    TreePath p = tree.getPathForLocation(e.getX(), e.getY());
    if (p == null || !(p.getLastPathComponent() instanceof FileNode n)) return;
    tree.setSelectionPath(p);
    javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
    popupItem(m, "Copy Path", () -> copyToClipboard(PathRefs.absolute(n.path())));
    popupItem(m, "Copy Relative Path", () -> copyToClipboard(PathRefs.relative(workspace, n.path())));
    m.addSeparator();
    if (WebPages.isWebPage(n.path()) && Files.isRegularFile(n.path())) {
      popupItem(m, "Open in Browser", () -> openInBrowser(n.path()));
    }
    popupItem(m, "Reveal in Finder", () -> revealInFinder(n.path()));
    m.show(tree, e.getX(), e.getY());
  }

  private static void popupItem(javax.swing.JPopupMenu m, String name, Runnable r) {
    JMenuItem it = new JMenuItem(name);
    it.addActionListener(e -> r.run());
    m.add(it);
  }

  /** For `make bench`: run once after the first analysis result arrives. */
  void onFirstProblems(Runnable r) {
    onFirstProblems = r;
  }

  // ---------------------------------------------------------------- menus

  private JMenuBar menus() {
    JMenuBar bar = new JMenuBar();
    JMenu file = new JMenu("File");
    item(file, "New Window", KeyStroke.getKeyStroke(KeyEvent.VK_N, MENU | InputEvent.SHIFT_DOWN_MASK), () -> Windows.open(null));
    item(file, "Open Folder…", KeyStroke.getKeyStroke(KeyEvent.VK_O, MENU), this::chooseWorkspace);
    file.add(recentMenu);
    rebuildRecentMenu();
    item(file, "Quick Open…", KeyStroke.getKeyStroke(KeyEvent.VK_P, MENU), this::quickOpen);
    item(file, "Open in Browser", OPEN_IN_BROWSER, () -> withTab(t -> openInBrowser(t.buffer.path())));
    file.addSeparator();
    item(file, "Save", KeyStroke.getKeyStroke(KeyEvent.VK_S, MENU), () -> withTab(EditorTab::save));
    item(file, "Save All", KeyStroke.getKeyStroke(KeyEvent.VK_S, MENU | InputEvent.ALT_DOWN_MASK),
        () -> open.all().stream().filter(t -> t.buffer.isDirty()).forEach(EditorTab::save));
    item(file, "Reload from Disk", null, () -> withTab(EditorTab::reloadFromDisk));
    item(file, "Close Tab", KeyStroke.getKeyStroke(KeyEvent.VK_W, MENU), () -> withTab(this::closeTab));
    item(file, "Close Window", KeyStroke.getKeyStroke(KeyEvent.VK_W, MENU | InputEvent.SHIFT_DOWN_MASK),
        () -> Windows.close(this));
    file.addSeparator();
    askWhere.setToolTipText("When off, folders open in this window");
    askWhere.addActionListener(e -> rememberWhere(askWhere.isSelected() ? null : FolderOpening.REMEMBER_THIS));
    file.add(askWhere);
    if (!isMac()) {
      file.addSeparator();
      item(file, "Quit", KeyStroke.getKeyStroke(KeyEvent.VK_Q, MENU), Windows::quit);
    }
    JMenu edit = new JMenu("Edit");
    item(edit, "Undo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, MENU), () -> withTab(t -> t.buffer.history().undo()));
    item(edit, "Redo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, MENU | InputEvent.SHIFT_DOWN_MASK),
        () -> withTab(t -> t.buffer.history().redo()));
    edit.addSeparator();
    item(edit, "Find…", KeyStroke.getKeyStroke(KeyEvent.VK_F, MENU), () -> withTab(EditorTab::find));
    item(edit, "Find Next", KeyStroke.getKeyStroke(KeyEvent.VK_G, MENU), () -> withTab(t -> t.findNext(true)));
    item(edit, "Find Previous", KeyStroke.getKeyStroke(KeyEvent.VK_G, MENU | InputEvent.SHIFT_DOWN_MASK),
        () -> withTab(t -> t.findNext(false)));
    item(edit, "Go to Line…", KeyStroke.getKeyStroke(KeyEvent.VK_L, MENU), () -> withTab(EditorTab::goToLine));
    edit.addSeparator();
    item(edit, "Copy Path", COPY_PATH, () -> withTab(EditorTab::copyPath));
    item(edit, "Copy Relative Path", COPY_RELATIVE_PATH, () -> withTab(EditorTab::copyRelativePath));
    item(edit, "Copy Reference", COPY_REFERENCE, () -> withTab(EditorTab::copyReference));
    item(edit, "Comment for Agent…", COMMENT_FOR_AGENT, () -> withTab(EditorTab::commentForAgent));
    JMenu view = new JMenu("View");
    item(view, "Cycle Markdown Preview", KeyStroke.getKeyStroke(KeyEvent.VK_V, MENU | InputEvent.SHIFT_DOWN_MASK),
        () -> withTab(EditorTab::cycleView));
    item(view, "Toggle File Tree", KeyStroke.getKeyStroke(KeyEvent.VK_1, MENU), this::toggleTree);
    item(view, "Next Tab", KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, MENU | InputEvent.ALT_DOWN_MASK), () -> cycleTab(1));
    item(view, "Previous Tab", KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, MENU | InputEvent.ALT_DOWN_MASK), () -> cycleTab(-1));
    JMenu go = new JMenu("Go");
    item(go, "Back", KeyStroke.getKeyStroke(KeyEvent.VK_OPEN_BRACKET, MENU), this::goBack);
    item(go, "Forward", KeyStroke.getKeyStroke(KeyEvent.VK_CLOSE_BRACKET, MENU), this::goForward);
    JMenu code = new JMenu("Code");
    item(code, "Complete", KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.CTRL_DOWN_MASK), () -> withTab(EditorTab::complete));
    item(code, "Go to Definition", KeyStroke.getKeyStroke(KeyEvent.VK_F12, 0), () -> withTab(EditorTab::goToDefinition));
    item(code, "Go to Definition (alt)", KeyStroke.getKeyStroke(KeyEvent.VK_B, MENU), () -> withTab(EditorTab::goToDefinition));
    item(code, "Find Usages", FIND_USAGES, () -> withTab(EditorTab::findUsages));
    code.addSeparator();
    item(code, "Exact Java Classpath…", null, () -> {
      if (workspace != null) ExactClasspathDialog.show(this, workspace);
    });
    item(view, "Select Open File in Tree", null, () -> withTab(t -> selectInTree(t.buffer.path())));
    bar.add(file);
    bar.add(edit);
    bar.add(view);
    bar.add(go);
    bar.add(code);
    bar.add(windowMenu);
    JMenu help = new JMenu("Help");
    item(help, "Connect Claude Code…", null, () -> ConnectClaudeDialog.show(this));
    bar.add(help);
    return bar;
  }

  private static void item(JMenu menu, String name, KeyStroke key, Runnable r) {
    JMenuItem it = new JMenuItem(name);
    if (key != null) it.setAccelerator(key);
    it.addActionListener(e -> r.run());
    menu.add(it);
  }

  private void withTab(java.util.function.Consumer<EditorTab> action) {
    EditorTab t = current();
    if (t != null) action.accept(t);
  }

  private void toggleTree() {
    boolean show = !treeScroll.isVisible();
    treeScroll.setVisible(show);
    if (show) split.setDividerLocation(PREFS.getInt("treeWidth", 260));
    split.revalidate();
  }

  private void cycleTab(int d) {
    int n = tabs.getTabCount();
    if (n > 0) tabs.setSelectedIndex((tabs.getSelectedIndex() + d + n) % n);
  }

  private static boolean isMac() {
    return System.getProperty("os.name", "").toLowerCase().contains("mac");
  }

  /** Visible area of the tabs (for tests and the bench). */
  Rectangle tabsBounds() {
    return tabs.getBounds();
  }

  JComponent statusLabel() {
    return status;
  }
}
