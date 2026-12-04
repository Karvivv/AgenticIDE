package ide.app;

import ide.editor.Theme;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Shown when no folder is open: the icon, Open Folder and the recently opened folders (WSP-1.5). */
final class WelcomePanel extends JPanel {
  private static final long serialVersionUID = 1L;

  WelcomePanel(List<Path> recent, Runnable openFolder, Consumer<Path> openRecent) {
    super(new GridBagLayout());
    setBackground(Theme.BACKGROUND);
    JPanel col = new JPanel();
    col.setOpaque(false);
    col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));

    // 1x and 2x so Retina screens get a sharp icon.
    JLabel icon = new JLabel(new ImageIcon(new java.awt.image.BaseMultiResolutionImage(AppIcon.render(96), AppIcon.render(192))));
    JLabel title = new JLabel("AgenticIDE");
    title.setFont(Theme.uiFont(28f).deriveFont(Font.BOLD));
    title.setForeground(Theme.FOREGROUND);
    JLabel tagline = new JLabel("Review what your agents write. Fast.");
    tagline.setFont(Theme.uiFont(14f));
    tagline.setForeground(Theme.MUTED);
    JButton open = new JButton("Open Folder…   ⌘O");
    open.putClientProperty("JButton.buttonType", "roundRect");
    open.addActionListener(e -> openFolder.run());
    for (JLabel l : new JLabel[] {icon, title, tagline}) l.setAlignmentX(Component.LEFT_ALIGNMENT);
    open.setAlignmentX(Component.LEFT_ALIGNMENT);
    col.add(icon);
    col.add(Box.createVerticalStrut(14));
    col.add(title);
    col.add(Box.createVerticalStrut(4));
    col.add(tagline);
    col.add(Box.createVerticalStrut(22));
    col.add(open);

    if (!recent.isEmpty()) {
      col.add(Box.createVerticalStrut(30));
      JLabel heading = new JLabel("RECENT");
      heading.setFont(Theme.uiFont(11f).deriveFont(Font.BOLD));
      heading.setForeground(Theme.MUTED);
      heading.setAlignmentX(Component.LEFT_ALIGNMENT);
      col.add(heading);
      col.add(Box.createVerticalStrut(6));
      for (Path p : recent) col.add(row(p, openRecent));
    }
    add(col);
  }

  /** A clickable recent folder: its name, then its location, muted. */
  private static JPanel row(Path folder, Consumer<Path> openRecent) {
    JPanel row = new JPanel(new BorderLayout(12, 0));
    row.setOpaque(false);
    row.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
    row.setAlignmentX(Component.LEFT_ALIGNMENT);
    row.setMaximumSize(new Dimension(560, 32));
    row.setPreferredSize(new Dimension(520, 30));
    JLabel name = new JLabel(folder.getFileName() == null ? folder.toString() : folder.getFileName().toString());
    name.setFont(Theme.uiFont(14f));
    name.setForeground(Theme.ACCENT);
    JLabel where = new JLabel(MainWindow.home(folder.getParent()));
    where.setFont(Theme.uiFont(12f));
    where.setForeground(Theme.MUTED);
    row.add(name, BorderLayout.WEST);
    row.add(where, BorderLayout.CENTER);
    row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    row.setToolTipText(folder.toString());
    row.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            openRecent.accept(folder);
          }

          @Override
          public void mouseEntered(MouseEvent e) {
            row.setOpaque(true);
            row.setBackground(Theme.HOVER);
            row.repaint();
          }

          @Override
          public void mouseExited(MouseEvent e) {
            row.setOpaque(false);
            row.repaint();
          }
        });
    return row;
  }
}
