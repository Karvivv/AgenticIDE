package ide.app;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;

/**
 * AgenticIDE: view, edit, Java intellisense, Markdown preview, nothing else (mvp.txt).
 *
 * <p>Usage: {@code agenticide [folder | file]}. With {@code -Dide.bench=true} it prints timings for `make bench`.
 */
public final class Main {
  private Main() {}

  public static void main(String[] args) {
    System.setProperty("apple.laf.useScreenMenuBar", "true");
    System.setProperty("apple.awt.application.name", "AgenticIDE");
    System.setProperty("apple.awt.application.appearance", "system");
    boolean bench = Boolean.getBoolean("ide.bench");
    if (bench) System.out.println("BENCH main_ms=" + sinceStart());
    // AWT and the look and feel take most of the startup time: start them on the EDT now, and read
    // preferences and arguments on this thread meanwhile (PRF-1.2).
    CompletableFuture<LaunchTarget> launch = new CompletableFuture<>();
    SwingUtilities.invokeLater(
        () -> {
          Styles.lookAndFeel();
          LaunchTarget target = launch.join();
          ToolTipManager.sharedInstance().setInitialDelay(300);
          if (bench) System.out.println("BENCH laf_ms=" + sinceStart());
          // Every window open at quit comes back, oldest first; the last one is in front (WSP-5.3).
          List<Path> folders = target.workspaces();
          for (int i = 0; i < folders.size() - 1; i++) Windows.open(folders.get(i));
          MainWindow w = Windows.create();
          if (bench) System.out.println("BENCH frame_ms=" + sinceStart());
          if (target.workspace() != null) w.openWorkspace(target.workspace());
          else w.showEmpty();
          if (bench && target.file() != null) {
            w.onFirstProblems(
                () -> {
                  System.out.println("BENCH analysis_ms=" + sinceStart());
                  benchReady();
                });
          }
          // Show the window first; the file opens once it is on screen (PRF-1.2).
          w.addWindowListener(
              new WindowAdapter() {
                @Override
                public void windowOpened(WindowEvent e) {
                  if (bench) {
                    System.out.println("BENCH startup_ms=" + sinceStart());
                    System.out.flush();
                    if (target.file() == null) benchReady();
                  }
                  if (target.file() != null) w.open(target.file(), -1, "");
                }
              });
          w.setVisible(true);
          Windows.changed();
          dockIcon();
        });
    String last = Preferences.userNodeForPackage(MainWindow.class).get("lastWorkspace", null);
    launch.complete(
        LaunchTarget.parse(Arrays.asList(args), Path.of("").toAbsolutePath(), bench ? List.of() : Windows.openAtLastQuit(),
            last == null ? null : Path.of(last)));
  }

  /**
   * The Dock icon when run outside the app bundle (`make run`); drawn off the UI thread after the window shows. The
   * installed app passes {@code -Xdock:icon} instead, so the Dock shows the right icon from the first moment and is
   * not changed again here (PLT-3.3).
   */
  private static void dockIcon() {
    if (Boolean.getBoolean("agenticide.bundled") || !java.awt.Taskbar.isTaskbarSupported()
        || !java.awt.Taskbar.getTaskbar().isSupported(java.awt.Taskbar.Feature.ICON_IMAGE)) {
      return;
    }
    Thread t = new Thread(() -> {
      java.awt.Image icon = AppIcon.render(256);
      SwingUtilities.invokeLater(() -> java.awt.Taskbar.getTaskbar().setIconImage(icon));
    }, "dock-icon");
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);
    t.start();
  }

  /** Bench mode: report ready, then quit normally after the script has sampled memory (the JVM writes the
   * CDS archive on a normal exit, as when a user quits). */
  private static void benchReady() {
    System.out.println("BENCH ready");
    System.out.flush();
    javax.swing.Timer quit = new javax.swing.Timer(2500, e -> System.exit(0));
    quit.setRepeats(false);
    quit.start();
  }

  private static long sinceStart() {
    Instant start = ProcessHandle.current().info().startInstant().orElse(Instant.now());
    return System.currentTimeMillis() - start.toEpochMilli();
  }
}
