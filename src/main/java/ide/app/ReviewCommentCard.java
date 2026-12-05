package ide.app;

import ide.editor.Theme;
import ide.review.ClaudeSessions;
import ide.review.ReviewComment;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;

/**
 * Comment for Agent (REV-1, REV-2) as a card right under the selected lines, like a pull-request comment: no title
 * bar, a placeholder, ⌘↩ sends (or copies when no Claude Code session listens), Esc closes. It floats in the
 * window's layered pane and follows the editor as it scrolls.
 */
final class ReviewCommentCard extends JPanel {
  private static final int SHADOW = 10;
  private static final int ARC = 14;
  private static final Color GREEN = new Color(0x2DA44E);

  private final ReviewComment draft;
  private final Path project;
  private final Consumer<String> status;
  private final JTextComponent editor;
  private final JScrollPane scroll;
  private final JLayeredPane layer;
  private final Placeholder text;
  private final JLabel session = new JLabel("Looking for Claude Code…");
  private final JButton connect = new JButton("Connect…");
  private final JButton copy = new JButton("Copy");
  private final JButton send = new JButton("Send  ⌘↩");
  private final ChangeListener follow = e -> place();
  private final ComponentAdapter resized = new ComponentAdapter() {
    @Override public void componentResized(ComponentEvent e) { place(); }
  };
  private final HierarchyListener hidden = e -> {
    if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !e.getChanged().isShowing()) close();
  };
  private ClaudeSessions.Session target;
  private boolean searched;
  private boolean sending;

  private static ReviewCommentCard open; // one card per app; a new comment replaces it

  private ReviewCommentCard(JRootPane root, JTextComponent editor, JScrollPane scroll, ReviewComment draft,
      Path project, Consumer<String> status) {
    super(new BorderLayout(0, 8));
    this.draft = draft;
    this.project = project;
    this.status = status;
    this.editor = editor;
    this.scroll = scroll;
    this.layer = root.getLayeredPane();
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(SHADOW + 10, SHADOW + 14, SHADOW + 10, SHADOW + 12));

    Theme.Palette p = Theme.ACTIVE;
    String where = draft.firstLine() == draft.lastLine() ? "line " + draft.firstLine()
        : "lines " + draft.firstLine() + "–" + draft.lastLine();
    text = new Placeholder("Tell Claude what to change in " + where + "…");
    text.setRows(3);
    text.setLineWrap(true);
    text.setWrapStyleWord(true);
    text.setOpaque(false);
    text.setBorder(BorderFactory.createEmptyBorder());
    text.setFont(Theme.uiFont(13.5f));
    text.setForeground(p.foreground());
    text.setCaretColor(p.foreground());
    text.getDocument().addDocumentListener(new DocumentListener() {
      @Override public void insertUpdate(DocumentEvent e) { update(); }
      @Override public void removeUpdate(DocumentEvent e) { update(); }
      @Override public void changedUpdate(DocumentEvent e) { update(); }
    });
    JScrollPane textScroll = new JScrollPane(text);
    textScroll.setBorder(BorderFactory.createEmptyBorder());
    textScroll.setOpaque(false);
    textScroll.getViewport().setOpaque(false);
    textScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

    session.setFont(Theme.uiFont(12f));
    session.setForeground(p.muted());
    link(connect, p);
    connect.setVisible(false);
    connect.addActionListener(e -> ConnectClaudeDialog.show(this));
    copy.putClientProperty("JButton.buttonType", "borderless");
    copy.setFont(Theme.uiFont(12.5f));
    copy.setForeground(p.foreground());
    copy.addActionListener(e -> copy());
    send.setFont(Theme.uiFont(12.5f).deriveFont(Font.BOLD));
    send.addActionListener(e -> send());

    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    left.setOpaque(false);
    left.add(session);
    left.add(connect);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    right.setOpaque(false);
    right.add(copy);
    right.add(send);
    JPanel footer = new JPanel(new BorderLayout());
    footer.setOpaque(false);
    footer.add(left, BorderLayout.CENTER);
    footer.add(right, BorderLayout.EAST);

    add(textScroll, BorderLayout.CENTER);
    add(footer, BorderLayout.SOUTH);

    int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    registerKeyboardAction(e -> primary(), KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, menu),
        JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
    registerKeyboardAction(e -> close(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
        JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
    update();
  }

  /** Opens the card under the selection of {@code editor}, replacing any open one. */
  static void show(JRootPane root, JTextComponent editor, JScrollPane scroll, ReviewComment draft, Path project,
      Consumer<String> status) {
    if (open != null) open.close();
    ReviewCommentCard c = new ReviewCommentCard(root, editor, scroll, draft, project, status);
    open = c;
    c.layer.add(c, JLayeredPane.POPUP_LAYER);
    scroll.getViewport().addChangeListener(c.follow);
    scroll.addComponentListener(c.resized);
    editor.addHierarchyListener(c.hidden);
    c.place();
    c.findSession();
    SwingUtilities.invokeLater(c.text::requestFocusInWindow);
  }

  static boolean isOpen() {
    return open != null;
  }

  void close() {
    if (open == this) open = null;
    scroll.getViewport().removeChangeListener(follow);
    scroll.removeComponentListener(resized);
    editor.removeHierarchyListener(hidden);
    if (getParent() != null) {
      Rectangle r = getBounds();
      layer.remove(this);
      layer.repaint(r);
      editor.requestFocusInWindow();
    }
  }

  /** Below the selected lines, or above them near the bottom; inside the visible editor (REV-1.4). */
  private void place() {
    Rectangle view = scroll.getViewport().getViewRect();
    Rectangle lines = linesRect();
    Rectangle inEditor = CardPlacement.place(lines, view, new Dimension(620, getPreferredSize().height - 2 * SHADOW));
    // The card's shadow sits outside the visible rectangle it was placed in.
    inEditor.grow(SHADOW, SHADOW);
    setBounds(SwingUtilities.convertRectangle(editor, inEditor, layer));
    revalidate();
    layer.repaint();
  }

  private Rectangle linesRect() {
    Element root = editor.getDocument().getDefaultRootElement();
    int first = Math.min(draft.firstLine() - 1, root.getElementCount() - 1);
    int last = Math.min(draft.lastLine() - 1, root.getElementCount() - 1);
    try {
      Rectangle2D a = editor.modelToView2D(root.getElement(first).getStartOffset());
      Rectangle2D b = editor.modelToView2D(root.getElement(last).getStartOffset());
      int top = (int) a.getY();
      return new Rectangle(0, top, editor.getWidth(), (int) (b.getY() + b.getHeight()) - top);
    } catch (BadLocationException e) {
      return new Rectangle(0, 0, editor.getWidth(), 0);
    }
  }

  private void findSession() {
    Thread.ofVirtual().start(() -> {
      Path registry = ClaudeSessions.defaultRegistry();
      List<ClaudeSessions.Session> found = project == null ? List.of() : ClaudeSessions.forProject(registry, project);
      ClaudeSessions.Session other = found.isEmpty() && project != null ? ClaudeSessions.otherProject(registry, project) : null;
      SwingUtilities.invokeLater(() -> {
        searched = true;
        target = found.isEmpty() ? null : found.get(0);
        if (target != null) {
          session.setText("<html><font color='#2da44e'>●</font>&nbsp; Claude Code · <b>" + escape(name(target.cwd()))
              + "</b></html>");
          session.setToolTipText(MainWindow.home(target.cwd()));
        } else if (other != null) {
          session.setText("<html>Claude Code is in <b>" + escape(name(other.cwd())) + "</b>, not this project</html>");
          session.setToolTipText(MainWindow.home(other.cwd()));
          connect.setVisible(true);
        } else {
          session.setText("No Claude Code session here");
          connect.setVisible(true);
        }
        update();
        place();
      });
    });
  }

  private static String name(Path p) {
    return p.getFileName() == null ? p.toString() : p.getFileName().toString();
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private void update() {
    boolean has = !text.getText().isBlank();
    boolean canSend = target != null;
    send.setVisible(canSend || !searched);
    send.setEnabled(has && !sending && canSend);
    copy.setEnabled(has && !sending);
    copy.setText(canSend || !searched ? "Copy" : "Copy  ⌘↩");
    primaryStyle(canSend || !searched ? send : copy, canSend || !searched ? copy : send);
  }

  private static void primaryStyle(JButton primary, JButton secondary) {
    String accent = String.format("#%06x", Theme.ACTIVE.accent().getRGB() & 0xFFFFFF);
    primary.putClientProperty("JButton.buttonType", null);
    primary.putClientProperty("FlatLaf.style", "arc: 10; background: " + accent + "; foreground: #ffffff; "
        + "borderWidth: 0; focusWidth: 0; disabledBackground: " + accent + "66; disabledText: #ffffffcc");
    primary.setFont(primary.getFont().deriveFont(Font.BOLD));
    secondary.putClientProperty("FlatLaf.style", null);
    secondary.putClientProperty("JButton.buttonType", "borderless");
    secondary.setFont(secondary.getFont().deriveFont(Font.PLAIN));
  }

  private static void link(JButton b, Theme.Palette p) {
    b.putClientProperty("JButton.buttonType", "borderless");
    b.setFont(Theme.uiFont(12f));
    b.setForeground(p.accent());
    b.setMargin(new Insets(0, 6, 0, 0));
  }

  private ReviewComment comment() {
    return new ReviewComment(draft.file(), draft.firstLine(), draft.lastLine(), draft.code(), text.getText());
  }

  private void primary() {
    if (send.isVisible() && send.isEnabled()) send();
    else if (copy.isEnabled()) copy();
  }

  private void copy() {
    if (text.getText().isBlank()) return;
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(comment().message()), null);
    status.accept("Copied the review comment on " + draft.reference());
    close();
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
          close();
          return;
        }
        session.setText("<html><font color='#cf222e'>Not sent: " + escape(why) + "</font></html>");
        update();
      });
    });
  }

  @Override
  protected void paintComponent(Graphics g) {
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Theme.Palette p = Theme.ACTIVE;
    int w = getWidth() - 2 * SHADOW;
    int h = getHeight() - 2 * SHADOW;
    for (int i = SHADOW; i > 0; i--) { // soft shadow, a little lower than the card
      g2.setColor(new Color(0, 0, 0, (p.dark() ? 10 : 5) + (SHADOW - i)));
      g2.fill(new RoundRectangle2D.Float(SHADOW - i, SHADOW - i + 3, w + 2f * i, h + 2f * i, ARC + i, ARC + i));
    }
    Color bg = p.dark() ? blend(p.background(), Color.WHITE, 0.06) : Color.WHITE;
    RoundRectangle2D.Float card = new RoundRectangle2D.Float(SHADOW, SHADOW, w, h, ARC, ARC);
    g2.setColor(bg);
    g2.fill(card);
    g2.setColor(text.isFocusOwner() ? p.accent() : p.border());
    g2.setStroke(new BasicStroke(text.isFocusOwner() ? 1.5f : 1f));
    g2.draw(card);
    g2.dispose();
  }

  private static Color blend(Color a, Color b, double t) {
    return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
        (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t), (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }

  /** A text area that shows a hint while it is empty. */
  private final class Placeholder extends JTextArea {
    private final String hint;

    Placeholder(String hint) {
      this.hint = hint;
      addFocusListener(new java.awt.event.FocusAdapter() {
        @Override public void focusGained(java.awt.event.FocusEvent e) { ReviewCommentCard.this.repaint(); }
        @Override public void focusLost(java.awt.event.FocusEvent e) { ReviewCommentCard.this.repaint(); }
      });
    }

    @Override
    protected void paintComponent(Graphics g) {
      super.paintComponent(g);
      if (!getText().isEmpty()) return;
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g2.setColor(Theme.ACTIVE.muted());
      g2.setFont(getFont());
      Insets in = getInsets();
      g2.drawString(hint, in.left + 1, in.top + g2.getFontMetrics().getAscent());
      g2.dispose();
    }
  }
}
