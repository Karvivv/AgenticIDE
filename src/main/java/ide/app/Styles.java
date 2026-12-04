package ide.app;

import ide.editor.Language;
import ide.editor.Theme;
import ide.workspace.FileNode;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTree;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.TreeCellRenderer;

/** The modern light window chrome (EDT-7, D8): flat tabs, sidebar tree, thin dividers. Painting only. */
final class Styles {
  private Styles() {}

  // ---------------------------------------------------------------- look and feel

  /** True when FlatLaf is the look and feel; the hand-made UIs below then step aside for FlatLaf's own. */
  private static boolean flat;

  static boolean flat() {
    return flat;
  }

  /**
   * FlatLaf's macOS light or dark theme, following the palette (EDT-7, ADR-0002), tuned to the palette's colours;
   * Java's Aqua look with the SF font if FlatLaf can't start.
   */
  static void lookAndFeel() {
    // FlatLaf would extract and load its macOS native library on every launch (~0.2 s); it only serves features
    // AgenticIDE doesn't use (custom window buttons, FlatLaf's own file chooser), so skip it (PRF-1.2).
    if (System.getProperty("flatlaf.useNativeLibrary") == null) System.setProperty("flatlaf.useNativeLibrary", "false");
    try {
      com.formdev.flatlaf.FlatLaf.setGlobalExtraDefaults(java.util.Map.of("@accentColor", hex(Theme.ACCENT)));
      flat = Theme.ACTIVE.dark() ? com.formdev.flatlaf.themes.FlatMacDarkLaf.setup()
          : com.formdev.flatlaf.themes.FlatMacLightLaf.setup();
    } catch (LinkageError | RuntimeException e) {
      flat = false;
    }
    if (!flat) {
      try {
        javax.swing.UIManager.setLookAndFeel(javax.swing.UIManager.getSystemLookAndFeelClassName());
      } catch (Exception ignored) {
        // The default look and feel is fine.
      }
      systemFont();
      return;
    }
    javax.swing.UIDefaults d = javax.swing.UIManager.getDefaults();
    d.put("Tree.background", Theme.SIDEBAR);
    d.put("Tree.selectionBackground", Theme.TREE_SELECTION);
    d.put("Tree.selectionInactiveBackground", Theme.TREE_SELECTION_INACTIVE);
    d.put("Tree.selectionForeground", Theme.FOREGROUND);
    d.put("Tree.selectionInactiveForeground", Theme.FOREGROUND);
    d.put("Tree.selectionArc", 8);
    d.put("Tree.selectionInsets", new Insets(0, 6, 0, 6));
    d.put("Tree.rowHeight", 24);
    d.put("TabbedPane.background", Theme.SIDEBAR);
    d.put("TabbedPane.selectedBackground", Theme.BACKGROUND);
    d.put("TabbedPane.underlineColor", Theme.ACCENT);
    d.put("TabbedPane.inactiveUnderlineColor", Theme.MUTED);
    d.put("TabbedPane.hoverColor", Theme.HOVER);
    d.put("TabbedPane.tabHeight", 32);
    d.put("TabbedPane.contentAreaColor", Theme.BORDER);
    d.put("TabbedPane.showTabSeparators", true);
    d.put("ScrollBar.width", 10);
    d.put("ScrollBar.thumbArc", 999);
    d.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
    d.put("ScrollPane.smoothScrolling", true);
    d.put("SplitPaneDivider.style", "plain");
    d.put("SplitPane.dividerSize", 5);
    d.put("Component.arrowType", "chevron");
  }

  private static String hex(Color c) {
    return String.format("#%06X", c.getRGB() & 0xFFFFFF);
  }

  // ---------------------------------------------------------------- fonts

  /** Every Swing font becomes the macOS system font (SF) at its own size; Aqua defaults to Lucida Grande. */
  static void systemFont() {
    javax.swing.UIDefaults defaults = javax.swing.UIManager.getLookAndFeelDefaults();
    for (Object key : java.util.Collections.list(defaults.keys())) {
      if (defaults.get(key) instanceof java.awt.Font f && key.toString().endsWith("font")) {
        defaults.put(key, new javax.swing.plaf.FontUIResource(Theme.uiFont(f.getSize2D()).deriveFont(f.getStyle())));
      }
    }
  }

  // ---------------------------------------------------------------- tabs

  static void tabs(JTabbedPane tabs) {
    if (flat) {
      tabs.putClientProperty("JTabbedPane.tabType", "underlined");
      tabs.putClientProperty("JTabbedPane.scrollButtonsPolicy", "asNeededSingle");
      tabs.setFocusable(false);
      return;
    }
    tabs.setUI(new FlatTabsUI());
    tabs.setBackground(Theme.SIDEBAR);
    tabs.setOpaque(true);
    tabs.setFocusable(false);
  }

  /** Flat tabs on the sidebar colour; the selected one is white with an accent underline. */
  private static final class FlatTabsUI extends BasicTabbedPaneUI {
    @Override
    protected void installDefaults() {
      super.installDefaults();
      tabInsets = new Insets(0, 12, 0, 6);
      selectedTabPadInsets = new Insets(0, 0, 0, 0);
      tabAreaInsets = new Insets(0, 0, 0, 0);
      contentBorderInsets = new Insets(1, 0, 0, 0);
      lightHighlight = Theme.BORDER;
      highlight = Theme.BORDER;
      shadow = Theme.BORDER;
      darkShadow = Theme.BORDER;
      focus = Theme.SIDEBAR;
    }

    @Override
    protected int calculateTabHeight(int placement, int index, int fontHeight) {
      return 32;
    }

    @Override
    protected void paintTabArea(Graphics g, int placement, int selected) {
      Rectangle r = g.getClipBounds();
      g.setColor(Theme.SIDEBAR);
      g.fillRect(r.x, r.y, r.width, r.height);
      super.paintTabArea(g, placement, selected);
    }

    @Override
    protected void paintTabBackground(Graphics g, int placement, int index, int x, int y, int w, int h, boolean sel) {
      g.setColor(sel ? Theme.BACKGROUND : Theme.SIDEBAR);
      g.fillRect(x, y, w, h);
    }

    @Override
    protected void paintTabBorder(Graphics g, int placement, int index, int x, int y, int w, int h, boolean sel) {
      g.setColor(Theme.BORDER);
      g.fillRect(x + w - 1, y + 6, 1, h - 12);
      if (sel) {
        g.setColor(Theme.ACCENT);
        g.fillRect(x, y + h - 2, w, 2);
      }
    }

    @Override
    protected void paintFocusIndicator(Graphics g, int placement, Rectangle[] rects, int index, Rectangle icon,
        Rectangle text, boolean sel) {}

    @Override
    protected void paintContentBorder(Graphics g, int placement, int selected) {
      int y = calculateTabAreaHeight(placement, runCount, maxTabHeight);
      g.setColor(Theme.BORDER);
      g.fillRect(0, y, tabPane.getWidth(), 1);
    }
  }

  // ---------------------------------------------------------------- scroll bars

  /** Thin rounded thumbs on the view's own background, no arrow buttons. */
  static void scrollBars(JScrollPane scroll, Color track) {
    if (flat) {
      scroll.getVerticalScrollBar().setBackground(track);
      scroll.getHorizontalScrollBar().setBackground(track);
      return;
    }
    for (JScrollBar bar : new JScrollBar[] {scroll.getVerticalScrollBar(), scroll.getHorizontalScrollBar()}) {
      bar.setUI(new ThinScrollBarUI(track));
      bar.setOpaque(true);
      bar.setBackground(track);
      boolean vertical = bar.getOrientation() == JScrollBar.VERTICAL;
      bar.setPreferredSize(vertical ? new java.awt.Dimension(10, 0) : new java.awt.Dimension(0, 10));
    }
    scroll.setCorner(JScrollPane.LOWER_RIGHT_CORNER, filler(track));
    scroll.setCorner(JScrollPane.LOWER_LEFT_CORNER, filler(track));
  }

  private static JComponent filler(Color c) {
    JLabel l = new JLabel();
    l.setOpaque(true);
    l.setBackground(c);
    return l;
  }

  private static final class ThinScrollBarUI extends javax.swing.plaf.basic.BasicScrollBarUI {
    private final Color track;

    ThinScrollBarUI(Color track) {
      this.track = track;
    }

    @Override
    protected javax.swing.JButton createDecreaseButton(int orientation) {
      return noButton();
    }

    @Override
    protected javax.swing.JButton createIncreaseButton(int orientation) {
      return noButton();
    }

    private static javax.swing.JButton noButton() {
      javax.swing.JButton b = new javax.swing.JButton();
      b.setPreferredSize(new java.awt.Dimension(0, 0));
      b.setMinimumSize(new java.awt.Dimension(0, 0));
      b.setMaximumSize(new java.awt.Dimension(0, 0));
      return b;
    }

    @Override
    protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
      g.setColor(track);
      g.fillRect(r.x, r.y, r.width, r.height);
    }

    @Override
    protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
      if (r.isEmpty() || !scrollbar.isEnabled()) return;
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setColor(isDragging || isThumbRollover() ? Theme.MUTED : Theme.SCROLL_THUMB);
      boolean vertical = scrollbar.getOrientation() == JScrollBar.VERTICAL;
      float w = vertical ? 6 : r.width - 4;
      float h = vertical ? r.height - 4 : 6;
      float x = vertical ? r.x + (r.width - 6) / 2f : r.x + 2;
      float y = vertical ? r.y + 2 : r.y + (r.height - 6) / 2f;
      g2.fill(new RoundRectangle2D.Float(x, y, w, h, 6, 6));
      g2.dispose();
    }
  }

  // ---------------------------------------------------------------- split panes

  /** A thin divider: one border-coloured line between the two sides' backgrounds. */
  static void split(JSplitPane split, Color before, Color after) {
    if (flat) {
      split.setBackground(after);
      split.setBorder(null);
      split.setContinuousLayout(true);
      return;
    }
    split.setUI(
        new BasicSplitPaneUI() {
          @Override
          public BasicSplitPaneDivider createDefaultDivider() {
            return new BasicSplitPaneDivider(this) {
              private static final long serialVersionUID = 1L;

              @Override
              public void paint(Graphics g) {
                int w = getWidth();
                int h = getHeight();
                boolean horizontal = splitPane.getOrientation() == JSplitPane.HORIZONTAL_SPLIT;
                int mid = (horizontal ? w : h) / 2;
                g.setColor(before);
                if (horizontal) g.fillRect(0, 0, mid, h);
                else g.fillRect(0, 0, w, mid);
                g.setColor(after);
                if (horizontal) g.fillRect(mid, 0, w - mid, h);
                else g.fillRect(0, mid, w, h - mid);
                g.setColor(Theme.BORDER);
                if (horizontal) g.fillRect(mid, 0, 1, h);
                else g.fillRect(0, mid, w, 1);
              }
            };
          }
        });
    split.setDividerSize(5);
    split.setBackground(after); // Aqua's light panel colour would show through while the divider moves
    split.setBorder(null);
    split.setContinuousLayout(true);
  }

  // ---------------------------------------------------------------- sidebar tree

  static void tree(JTree tree) {
    if (flat) {
      tree.setCellRenderer(new FileRenderer());
      tree.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, 0));
      return;
    }
    Icon expanded = javax.swing.UIManager.getIcon("Tree.expandedIcon");
    Icon collapsed = javax.swing.UIManager.getIcon("Tree.collapsedIcon");
    BasicTreeUI ui =
        new BasicTreeUI() {
          @Override
          protected void paintHorizontalPartOfLeg(Graphics g, Rectangle c, Insets i, Rectangle b,
              javax.swing.tree.TreePath p, int row, boolean exp, boolean beenExp, boolean leaf) {}

          @Override
          protected void paintVerticalPartOfLeg(Graphics g, Rectangle c, Insets i, javax.swing.tree.TreePath p) {}

          @Override
          public void paint(Graphics g, JComponent c) {
            Rectangle clip = g.getClipBounds();
            g.setColor(Theme.SIDEBAR);
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            int[] rows = tree.getSelectionRows();
            if (rows != null) {
              Graphics2D g2 = (Graphics2D) g.create();
              g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
              g2.setColor(tree.hasFocus() ? Theme.TREE_SELECTION : Theme.TREE_SELECTION_INACTIVE);
              for (int row : rows) {
                Rectangle r = tree.getRowBounds(row);
                if (r != null) g2.fill(new RoundRectangle2D.Float(4, r.y + 1, tree.getWidth() - 8, r.height - 2, 8, 8));
              }
              g2.dispose();
            }
            super.paint(g, c);
          }
        };
    tree.setUI(ui);
    if (expanded != null) ui.setExpandedIcon(expanded);
    if (collapsed != null) ui.setCollapsedIcon(collapsed);
    ui.setLeftChildIndent(8);
    ui.setRightChildIndent(10);
    tree.setRowHeight(24);
    tree.setBackground(Theme.SIDEBAR);
    tree.setOpaque(false);
    tree.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, 0));
    tree.setCellRenderer(new FileRenderer());
    tree.addFocusListener(
        new java.awt.event.FocusAdapter() {
          @Override
          public void focusGained(java.awt.event.FocusEvent e) {
            tree.repaint();
          }

          @Override
          public void focusLost(java.awt.event.FocusEvent e) {
            tree.repaint();
          }
        });
  }

  /** File names with a small painted icon by type; the tree paints the selection itself. */
  private static final class FileRenderer extends JLabel implements TreeCellRenderer {
    private static final long serialVersionUID = 1L;

    FileRenderer() {
      setOpaque(false);
      setIconTextGap(6);
      setForeground(Theme.FOREGROUND);
      setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 4));
    }

    @Override
    public Component getTreeCellRendererComponent(
        JTree tree, Object value, boolean sel, boolean expanded, boolean leaf, int row, boolean hasFocus) {
      setFont(tree.getFont());
      if (value instanceof FileNode n) {
        setText(n.name());
        setIcon(n.isDirectory() ? FOLDER : fileIcon(n.name()));
      } else {
        setText(String.valueOf(value));
        setIcon(null);
      }
      return this;
    }
  }

  private static Icon fileIcon(String name) {
    Language lang = Language.of(java.nio.file.Path.of(name), 0);
    return switch (lang) {
      case JAVA -> JAVA_FILE;
      case MARKDOWN -> MARKDOWN_FILE;
      case STARLARK -> BAZEL_FILE;
      default -> FILE;
    };
  }

  private static final Icon FOLDER = new Glyph(Theme.ICON, true, null);
  private static final Icon FILE = new Glyph(Theme.ICON, false, null);
  private static final Icon JAVA_FILE = new Glyph(Theme.ICON_JAVA, false, "J");
  private static final Icon MARKDOWN_FILE = new Glyph(Theme.ICON_MARKDOWN, false, "M");
  private static final Icon BAZEL_FILE = new Glyph(Theme.ICON_BAZEL, false, "B");

  /** A 16 px outlined folder or page, optionally with a coloured letter badge. */
  private record Glyph(Color color, boolean folder, String letter) implements Icon {
    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g2.translate(x, y);
      g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g2.setColor(color);
      if (folder) {
        Path2D p = new Path2D.Float();
        p.moveTo(1.5, 3.5);
        p.lineTo(6, 3.5);
        p.lineTo(7.5, 5);
        p.lineTo(14.5, 5);
        p.lineTo(14.5, 13);
        p.lineTo(1.5, 13);
        p.closePath();
        g2.draw(p);
      } else if (letter == null) {
        Path2D p = new Path2D.Float();
        p.moveTo(3.5, 1.5);
        p.lineTo(9.5, 1.5);
        p.lineTo(12.5, 4.5);
        p.lineTo(12.5, 14.5);
        p.lineTo(3.5, 14.5);
        p.closePath();
        g2.draw(p);
      } else {
        g2.fill(new RoundRectangle2D.Float(2, 2, 12, 12, 4, 4));
        g2.setColor(Color.WHITE);
        g2.setFont(c.getFont().deriveFont(java.awt.Font.BOLD, 9f));
        java.awt.FontMetrics fm = g2.getFontMetrics();
        g2.drawString(letter, 8 - fm.stringWidth(letter) / 2f, 8 + (fm.getAscent() - fm.getDescent()) / 2f);
      }
      g2.dispose();
    }

    @Override
    public int getIconWidth() {
      return 16;
    }

    @Override
    public int getIconHeight() {
      return 16;
    }
  }
}
