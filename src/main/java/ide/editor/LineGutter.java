package ide.editor;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import javax.swing.JComponent;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;

/** Line numbers beside the editor; paints only the visible ones. */
public final class LineGutter extends JComponent implements DocumentListener {
  private final JTextComponent editor;
  private int lines = -1;

  public LineGutter(JTextComponent editor) {
    this.editor = editor;
    setFont(editor.getFont());
    setOpaque(true);
    setBackground(Theme.GUTTER_BG);
    setForeground(Theme.GUTTER_FG);
    editor.getDocument().addDocumentListener(this);
    editor.addCaretListener(e -> repaint());
    lines = lineCount();
  }

  private int lineCount() {
    return editor.getDocument().getDefaultRootElement().getElementCount();
  }

  @Override
  public Dimension getPreferredSize() {
    FontMetrics fm = getFontMetrics(getFont());
    int digits = Math.max(3, String.valueOf(lineCount()).length());
    return new Dimension(fm.charWidth('0') * digits + 28, editor.getPreferredSize().height);
  }

  @Override
  protected void paintComponent(Graphics g) {
    Rectangle clip = g.getClipBounds();
    g.setColor(getBackground());
    g.fillRect(clip.x, clip.y, clip.width, clip.height);
    FontMetrics fm = getFontMetrics(getFont());
    FontMetrics em = editor.getFontMetrics(editor.getFont());
    int lineHeight = SpacedMetrics.lineHeight(em);
    Insets in = editor.getInsets();
    Element root = editor.getDocument().getDefaultRootElement();
    int count = root.getElementCount();
    int first = Math.max(0, (clip.y - in.top) / lineHeight);
    int last = Math.min(count - 1, (clip.y + clip.height - in.top) / lineHeight + 1);
    int caretLine = root.getElementIndex(editor.getCaretPosition());
    int right = getWidth() - 12;
    g.setFont(getFont());
    if (caretLine >= first && caretLine <= last) {
      g.setColor(Theme.CURRENT_LINE);
      g.fillRect(clip.x, in.top + caretLine * lineHeight, clip.width, lineHeight);
    }
    for (int i = first; i <= last; i++) {
      String n = String.valueOf(i + 1);
      g.setColor(i == caretLine ? Theme.FOREGROUND : getForeground());
      g.drawString(n, right - fm.stringWidth(n), in.top + i * lineHeight + SpacedMetrics.ascent(em));
    }
  }

  private void changed() {
    int now = lineCount();
    if (now != lines) {
      lines = now;
      revalidate();
    }
    repaint();
  }

  @Override
  public void insertUpdate(DocumentEvent e) {
    changed();
  }

  @Override
  public void removeUpdate(DocumentEvent e) {
    changed();
  }

  @Override
  public void changedUpdate(DocumentEvent e) {}
}
