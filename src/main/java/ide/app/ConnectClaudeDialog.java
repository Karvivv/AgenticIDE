package ide.app;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Help ▸ Connect Claude Code…: the one-time setup for Send to Claude (REV-2, D17), with copy buttons. */
final class ConnectClaudeDialog {
  private ConnectClaudeDialog() {}

  /** The {@code claude mcp add} line, pointing at the installed {@code agenticide} command. */
  static String registerCommand() {
    Path cli = Path.of(System.getProperty("user.home"), ".local", "bin", "agenticide");
    String command = Files.isExecutable(cli) ? cli.toString() : "agenticide";
    return "claude mcp add --scope user agenticide -- " + command + " --channel";
  }

  static final String START_COMMAND = "claude --dangerously-load-development-channels server:agenticide";

  static void show(Component parent) {
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.add(text("<html><b>Send review comments straight into Claude Code</b><br>"
        + "Send to Claude uses a Claude Code channel (a research preview). Set it up once:</html>"));
    p.add(Box.createVerticalStrut(12));
    p.add(text("1. Register AgenticIDE's channel with Claude Code:"));
    p.add(command(registerCommand()));
    p.add(Box.createVerticalStrut(10));
    p.add(text("2. In your project folder, start Claude Code with the channel on:"));
    p.add(command(START_COMMAND));
    p.add(Box.createVerticalStrut(12));
    p.add(text("<html><div style='width:430px;color:gray'>The first time, Claude Code asks you to confirm the server "
        + "and the development channel. Channels need a claude.ai login or a Console API key; on Team and Enterprise "
        + "plans an owner must turn them on. Without a session, Copy still works: paste the comment into any agent."
        + "</div></html>"));
    JOptionPane.showMessageDialog(parent, p, "Connect Claude Code", JOptionPane.PLAIN_MESSAGE);
  }

  private static JLabel text(String s) {
    JLabel l = new JLabel(s);
    l.setAlignmentX(Component.LEFT_ALIGNMENT);
    return l;
  }

  private static JPanel command(String cmd) {
    JTextField f = new JTextField(cmd);
    f.setEditable(false);
    f.setFont(ide.editor.Theme.codeFont().deriveFont(12f));
    f.setColumns(Math.min(60, cmd.length()));
    f.setCaretPosition(0);
    JButton copy = new JButton("Copy");
    copy.addActionListener(e -> {
      Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(cmd), null);
      copy.setText("Copied");
    });
    JPanel row = new JPanel(new BorderLayout(8, 0));
    row.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
    row.add(f, BorderLayout.CENTER);
    row.add(copy, BorderLayout.EAST);
    row.setAlignmentX(Component.LEFT_ALIGNMENT);
    return row;
  }
}
