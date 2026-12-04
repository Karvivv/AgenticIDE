package ide.app;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * The AgenticIDE icon (PLT-3, D10), drawn from shapes so it is sharp at every size and needs no image file: a
 * macOS-style rounded square in a violet-to-magenta gradient, white code brackets, and a golden four-point
 * "agent" sparkle between them.
 *
 * <p>{@code java -cp AgenticIDE.jar ide.app.AppIcon <dir.iconset>} writes the PNG sizes macOS wants, for
 * {@code iconutil -c icns} (the installer does this).
 */
public final class AppIcon {
  private AppIcon() {}

  /** The icon at {@code size} x {@code size} pixels, transparent outside the rounded square. */
  public static BufferedImage render(int size) {
    BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g.scale(size / 1024.0, size / 1024.0);
    // Apple's grid: an 824 px rounded square centred on a 1024 canvas, leaving room for the shadow.
    Shape tile = new RoundRectangle2D.Float(100, 92, 824, 824, 370, 370);

    // Soft drop shadow.
    for (int i = 14; i >= 1; i--) {
      g.setColor(new Color(20, 6, 60, 5));
      g.fill(new RoundRectangle2D.Float(100 - i, 92 + 10 + i / 2f, 824 + 2 * i, 824 + i, 370 + i, 370 + i));
    }

    // Background: deep indigo top-left to violet to magenta bottom-right.
    g.setPaint(new java.awt.LinearGradientPaint(new Point2D.Float(140, 110), new Point2D.Float(900, 900),
        new float[] {0f, 0.55f, 1f},
        new Color[] {new Color(0x2B1B7A), new Color(0x6A35E0), new Color(0xE2468F)}));
    g.fill(tile);

    // Inner glow behind the glyph and a glossy top highlight, clipped to the tile.
    Graphics2D c = (Graphics2D) g.create();
    c.clip(tile);
    c.setPaint(new RadialGradientPaint(new Point2D.Float(512, 520), 420, new float[] {0f, 1f},
        new Color[] {new Color(255, 255, 255, 60), new Color(255, 255, 255, 0)}));
    c.fill(tile);
    c.setPaint(new GradientPaint(0, 92, new Color(255, 255, 255, 55), 0, 520, new Color(255, 255, 255, 0)));
    c.fill(tile);
    c.dispose();

    // A thin light rim.
    g.setStroke(new BasicStroke(6f));
    g.setColor(new Color(255, 255, 255, 60));
    g.draw(new RoundRectangle2D.Float(103, 95, 818, 818, 364, 364));

    // Code brackets ‹ › with a subtle shadow.
    BasicStroke bracket = new BasicStroke(78f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    Path2D left = new Path2D.Float();
    left.moveTo(372, 336);
    left.lineTo(236, 504);
    left.lineTo(372, 672);
    Path2D right = new Path2D.Float();
    right.moveTo(652, 336);
    right.lineTo(788, 504);
    right.lineTo(652, 672);
    g.setStroke(bracket);
    g.setColor(new Color(30, 8, 80, 70));
    g.draw(AffineTransform.getTranslateInstance(0, 14).createTransformedShape(left));
    g.draw(AffineTransform.getTranslateInstance(0, 14).createTransformedShape(right));
    g.setPaint(new GradientPaint(0, 336, Color.WHITE, 0, 672, new Color(0xE9E2FF)));
    g.draw(left);
    g.draw(right);

    // The agent sparkle: a golden four-point star with a small companion.
    g.setColor(new Color(60, 10, 70, 80));
    g.fill(sparkle(512, 518, 118, 30));
    g.setPaint(new RadialGradientPaint(new Point2D.Float(500, 486), 150, new float[] {0f, 0.6f, 1f},
        new Color[] {new Color(0xFFF7C2), new Color(0xFFC93C), new Color(0xFF8A1F)},
        MultipleGradientPaint.CycleMethod.NO_CYCLE));
    g.fill(sparkle(512, 504, 118, 30));
    g.setColor(new Color(0xFFE38A));
    g.fill(sparkle(590, 356, 34, 10));

    g.dispose();
    return img;
  }

  /** A four-point star centred on (cx, cy): long arms of radius r, pinched to waist w at the centre. */
  private static Shape sparkle(float cx, float cy, float r, float w) {
    Path2D p = new Path2D.Float();
    p.moveTo(cx, cy - r);
    p.quadTo(cx + w * 0.35f, cy - w * 0.35f, cx + r, cy);
    p.quadTo(cx + w * 0.35f, cy + w * 0.35f, cx, cy + r);
    p.quadTo(cx - w * 0.35f, cy + w * 0.35f, cx - r, cy);
    p.quadTo(cx - w * 0.35f, cy - w * 0.35f, cx, cy - r);
    p.closePath();
    return p;
  }

  /** The PNGs an {@code .iconset} folder holds: icon_16x16.png … icon_512x512@2x.png. */
  public static void writeIconset(File dir) throws IOException {
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
    for (int s : new int[] {16, 32, 128, 256, 512}) {
      ImageIO.write(render(s), "png", new File(dir, "icon_" + s + "x" + s + ".png"));
      ImageIO.write(render(s * 2), "png", new File(dir, "icon_" + s + "x" + s + "@2x.png"));
    }
  }

  public static void main(String[] args) throws IOException {
    if (args.length != 1) {
      System.err.println("usage: AppIcon <dir.iconset> | <file.png>");
      System.exit(2);
    }
    File out = new File(args[0]);
    if (out.getName().endsWith(".png")) ImageIO.write(render(1024), "png", out);
    else writeIconset(out);
  }
}
