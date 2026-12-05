package ide.app;

import ide.review.ClaudeSessions;
import ide.review.ReviewComment;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Comment for Agent… (REV-1, REV-2): write what is wrong, then copy it or send it to Claude Code. */
final class ReviewCommentDialog extends JDialog {
  private final ReviewComment draft;
  private final Path project;
  private final Consumer<String> status;
  private final JTextArea text = new JTextArea(5, 52);
  private final JLabel session = new JLabel("Looking for Claude Code…");
  private final JButton connect = new JButton("How to connect…");
  private final JButton copy = new JButton("Copy");
  private final JButton send = new JButton("Send to Claude");
  private ClaudeSessions.Session target;
  private boolean sending;

  ReviewCommentDialog(MainWindow owner, ReviewComment draft, Path project, Consumer<String> status) {
    super(owner, "Comment for Agent", ModalityType.DOCUMENT_MODAL);
    this.draft = draft;
    this.project = project;
    this.status = status;

    JLabel title = new JLabel("Comment on " + draft.reference());
    title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD));
    text.setLineWrap(true);
    text.setMargin(new java.awt.Insets(6, 8, 6, 8));
    text.setWrapStyleWord(true);
    text.setFont(ide.editor.Theme.uiFont(13f));
    text.getDocument().addDocumentListener(new DocumentListener() {
      @Override public void insertUpdate(DocumentEvent e) { update(); }
      @Override public void removeUpdate(DocumentEvent e) { update(); }
      @Override public void changedUpdate(DocumentEvent e) { update(); }
    });
    session.setFont(ide.editor.Theme.uiFont(12f));
    connect.putClientProperty("JButton.buttonType", "borderless");
    connect.setFont(ide.editor.Theme.uiFont(12f));
    connect.setVisible(false);
    connect.addActionListener(e -> ConnectClaudeDialog.show(this));

    JPanel sessionRow = new JPanel();
    sessionRow.setLayout(new BoxLayout(sessionRow, BoxLayout.X_AXIS));
    sessionRow.add(session);
    sessionRow.add(Box.createHorizontalStrut(6));
    sessionRow.add(connect);
    sessionRow.add(Box.createHorizontalGlue());

    JButton cancel = new JButton("Cancel");
    cancel.addActionListener(e -> dispose());
    copy.addActionListener(e -> copy());
    send.addActionListener(e -> send());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    buttons.add(cancel);
    buttons.add(copy);
    buttons.add(send);

    JPanel south = new JPanel(new BorderLayout(0, 10));
    south.add(sessionRow, BorderLayout.NORTH);
    south.add(buttons, BorderLayout.SOUTH);

    JPanel root = new JPanel(new BorderLayout(0, 10));
    root.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
    root.add(title, BorderLayout.NORTH);
    root.add(new JScrollPane(text), BorderLayout.CENTER);
    root.add(south, BorderLayout.SOUTH);
    setContentPane(root);

    int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    root.registerKeyboardAction(e -> primary(), KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, menu),
        JComponent.WHEN_IN_FOCUSED_WINDOW);
    root.registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
        JComponent.WHEN_IN_FOCUSED_WINDOW);
    text.setToolTipText("⌘↩ sends to Claude when it is listening, otherwise copies");

    update();
    pack();
    setLocationRelativeTo(owner);
    findSession();
  }

  /** Looks for a listening session off the UI thread (REV-2.3). */
  private void findSession() {
    Thread.ofVirtual().start(() -> {
      List<ClaudeSessions.Session> found = project == null ? List.of()
          : ClaudeSessions.forProject(ClaudeSessions.defaultRegistry(), project);
      SwingUtilities.invokeLater(() -> {
        target = found.isEmpty() ? null : found.get(0);
        if (target == null) {
          session.setText("No Claude Code session is listening for this project.");
          connect.setVisible(true);
        } else {
          Path name = target.cwd().getFileName();
          session.setText("<html><font color='#2da44e'>●</font> Claude Code is listening in <b>"
              + escape(name == null ? target.cwd().toString() : name.toString()) + "</b></html>");
          session.setToolTipText(MainWindow.home(target.cwd()));
        }
        update();
      });
    });
  }

  private void update() {
    boolean has = !text.getText().isBlank();
    copy.setEnabled(has && !sending);
    send.setEnabled(has && !sending && target != null);
    // Shown as the primary button. Return still types a newline: the focused text area handles it first.
    getRootPane().setDefaultButton(target != null ? send : copy);
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private ReviewComment comment() {
    return new ReviewComment(draft.file(), draft.firstLine(), draft.lastLine(), draft.code(), text.getText());
  }

  private void primary() {
    if (send.isEnabled()) send();
    else if (copy.isEnabled()) copy();
  }

  private void copy() {
    if (text.getText().isBlank()) return;
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(comment().message()), null);
    status.accept("Copied the review comment on " + draft.reference());
    dispose();
  }

  private void send() {
    if (target == null || text.getText().isBlank() || sending) return;
    sending = true;
    update();
    session.setText("Sending…");
    ReviewComment c = comment();
    ClaudeSessions.Session s = target;
    Thread.ofVirtual().start(() -> {
      String why = ClaudeSessions.send(s, c);
      SwingUtilities.invokeLater(() -> {
        sending = false;
        if (why == null) {
          status.accept("Sent to Claude Code: review comment on " + c.reference());
          dispose();
          return;
        }
        session.setText("Not sent: " + why + ". Copy still works.");
        session.setForeground(new Color(0xCF222E));
        update();
      });
    });
  }
}
