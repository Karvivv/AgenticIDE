package ide.app;

import ide.java.BuildTools;
import ide.java.LibrarySources;
import java.awt.Component;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Code ▸ Exact Java Classpath…: the command, per Maven, Gradle or Bazel build in the project, that writes the exact
 * jars to {@code agenticide-classpath.txt}, with Copy (JIN-6.7, D19). AgenticIDE never runs it (D5).
 */
final class ExactClasspathDialog {
  private ExactClasspathDialog() {}

  /** Finds the builds off the UI thread, then shows the dialog. */
  static void show(Component parent, Path workspace) {
    Thread.ofVirtual().start(() -> {
      List<BuildTools.Build> builds = BuildTools.find(workspace);
      Path script = LibrarySources.defaultRootPath().resolveSibling("classpath.gradle");
      try {
        script = BuildTools.writeGradleInitScript(script.getParent());
      } catch (IOException ignored) {
        // The command still names where the script belongs.
      }
      List<BuildTools.Command> commands = BuildTools.commands(workspace, builds, script);
      SwingUtilities.invokeLater(() -> show(parent, workspace, commands));
    });
  }

  private static void show(Component parent, Path workspace, List<BuildTools.Command> commands) {
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.add(ConnectClaudeDialog.text("<html><b>Exact library jars for Java intellisense</b><br>"
        + "AgenticIDE never runs your build. Run this in a terminal, or ask your agent to. It writes<br>"
        + "<code>" + BuildTools.CLASSPATH_FILE + "</code> into the build folder, and AgenticIDE picks it up on its own.</html>"));
    if (commands.isEmpty()) {
      p.add(Box.createVerticalStrut(12));
      p.add(ConnectClaudeDialog.text("No pom.xml, build.gradle or MODULE.bazel was found in this project."));
    }
    for (BuildTools.Command c : commands) {
      p.add(Box.createVerticalStrut(12));
      String where = c.dir().equals(workspace.toAbsolutePath().normalize())
          ? "this folder" : workspace.toAbsolutePath().normalize().relativize(c.dir()).toString();
      p.add(ConnectClaudeDialog.text(c.tool().label + " · " + where));
      p.add(ConnectClaudeDialog.command(c.text()));
    }
    p.add(Box.createVerticalStrut(12));
    p.add(ConnectClaudeDialog.text("<html><div style='width:430px;color:gray'>Without it, library jars are guessed "
        + "from Maven's and Gradle's caches on this Mac: only jars an earlier build downloaded are found, and versions "
        + "may differ from your build's. Run the command again after changing dependencies.</div></html>"));
    JOptionPane.showMessageDialog(parent, p, "Exact Java Classpath", JOptionPane.PLAIN_MESSAGE);
  }
}
