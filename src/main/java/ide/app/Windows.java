package ide.app;

import ide.workspace.RecentFolders;
import java.awt.Desktop;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;

/**
 * The open windows, one project each (WSP-5, D12). EDT only. Keeps them in focus order (the last is in front),
 * remembers which folders were open for the next launch (WSP-5.3), and owns the app-wide Finder and Quit handlers.
 */
final class Windows {
  private static final Preferences PREFS = Preferences.userNodeForPackage(MainWindow.class);
  private static final boolean BENCH = Boolean.getBoolean("ide.bench");
  private static final int CASCADE = 28;
  private static final List<MainWindow> windows = new ArrayList<>(); // focus order, front last
  private static boolean handlersInstalled;
  private static boolean quitting;

  private Windows() {}

  /** A new, not yet visible window, placed a little below and right of the front one. */
  static MainWindow create() {
    MainWindow front = front();
    MainWindow w = new MainWindow();
    if (front != null && front.isShowing()) w.setLocation(front.getX() + CASCADE, front.getY() + CASCADE);
    windows.add(w);
    installHandlers();
    return w;
  }

  /** Opens {@code folder} (or the welcome screen for null) in a new window and shows it. */
  static MainWindow open(Path folder) {
    MainWindow w = create();
    if (folder != null) w.openWorkspace(folder);
    else w.showEmpty();
    w.setVisible(true);
    changed();
    return w;
  }

  static MainWindow front() {
    return windows.isEmpty() ? null : windows.get(windows.size() - 1);
  }

  static List<MainWindow> all() {
    return List.copyOf(windows);
  }

  static void activated(MainWindow w) {
    if (windows.remove(w)) windows.add(w);
    remember();
  }

  static MainWindow withFolder(Path folder) {
    for (MainWindow w : windows) if (folder.equals(w.workspace())) return w;
    return null;
  }

  static Set<Path> foldersExcept(MainWindow self) {
    Set<Path> out = new HashSet<>();
    for (MainWindow w : windows) if (w != self && w.workspace() != null) out.add(w.workspace());
    return out;
  }

  static void bringToFront(MainWindow w) {
    if (w.getExtendedState() == java.awt.Frame.ICONIFIED) w.setExtendedState(java.awt.Frame.NORMAL);
    w.toFront();
    w.requestFocus();
  }

  /** Close Window: the last window quits the app, so it comes back next time (WSP-5.3). */
  static void close(MainWindow w) {
    if (windows.size() <= 1) {
      quit();
      return;
    }
    if (!w.prepareClose()) return;
    windows.remove(w);
    w.dispose();
    changed();
  }

  /** Quit: remember every window, then close each one (a window with unsaved edits may cancel). */
  static void quit() {
    if (quitting) return;
    remember();
    quitting = true;
    try {
      for (MainWindow w : new ArrayList<>(windows).reversed()) {
        if (!w.prepareClose()) return;
        windows.remove(w);
        w.dispose();
      }
    } finally {
      quitting = false;
    }
    System.exit(0);
  }

  /** Window menus and titles changed, or a window opened or closed. */
  static void changed() {
    for (MainWindow w : windows) w.rebuildWindowMenu();
    remember();
  }

  /** The folders of the open windows, oldest first, for the next launch. */
  private static void remember() {
    if (BENCH || quitting) return;
    List<Path> folders = new ArrayList<>();
    for (MainWindow w : windows) if (w.workspace() != null && !folders.contains(w.workspace())) folders.add(w.workspace());
    PREFS.put("openWindows", RecentFolders.encode(folders));
    Path front = front() == null ? null : front().workspace();
    if (front != null) PREFS.put("lastWorkspace", front.toString());
  }

  static List<Path> openAtLastQuit() {
    return RecentFolders.decode(PREFS.get("openWindows", null));
  }

  private static void installHandlers() {
    if (handlersInstalled) return;
    handlersInstalled = true;
    // The mouse's back and forward buttons (EDT-8), in whichever window they are pressed.
    java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      if (e instanceof java.awt.event.MouseEvent m && m.getID() == java.awt.event.MouseEvent.MOUSE_PRESSED
          && (m.getButton() == 4 || m.getButton() == 5)) {
        java.awt.Component c = m.getComponent();
        java.awt.Window win = c instanceof java.awt.Window w ? w : SwingUtilities.getWindowAncestor(c);
        if (win instanceof MainWindow w) {
          m.consume();
          if (m.getButton() == 4) w.goBack();
          else w.goForward();
        }
      }
    }, java.awt.AWTEvent.MOUSE_EVENT_MASK);
    if (!Desktop.isDesktopSupported()) return;
    Desktop d = Desktop.getDesktop();
    if (d.isSupported(Desktop.Action.APP_OPEN_FILE)) {
      d.setOpenFileHandler(e -> SwingUtilities.invokeLater(() -> {
        for (File f : e.getFiles()) openFromFinder(f.toPath());
      }));
    }
    if (d.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
      d.setQuitHandler((e, response) -> SwingUtilities.invokeLater(() -> {
        quit();
        response.cancelQuit(); // quit() exits itself when every window agreed
      }));
    }
  }

  /** A folder goes through the usual "where" question; a file opens in the window whose project holds it. */
  private static void openFromFinder(Path p) {
    Path abs = p.toAbsolutePath().normalize();
    MainWindow front = front();
    if (Files.isDirectory(abs)) {
      if (front == null) open(abs);
      else front.openFolder(abs);
      return;
    }
    for (MainWindow w : windows) {
      if (w.workspace() != null && abs.startsWith(w.workspace())) {
        bringToFront(w);
        w.open(abs, -1, "");
        return;
      }
    }
    if (front == null) front = open(abs.getParent());
    else if (front.workspace() == null) front.openWorkspace(abs.getParent());
    front.open(abs, -1, "");
  }
}
