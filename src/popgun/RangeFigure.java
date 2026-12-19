package popgun;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;

import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.draw.Figure;

/** The original range stays neutral. Its right edge stops at the last eligible bar. */
final class RangeFigure extends Figure {
  private final Popgun.Range range;
  private final Color color, fill;
  private int x, left, right, top, bottom;

  RangeFigure(Popgun.Range range, Color color, boolean shade) {
    this.range = range;
    this.color = color;
    fill = shade ? new Color(color.getRed(), color.getGreen(), color.getBlue(), 21) : null;
    setPopupMessage("Popgun range  " + range.outside().low() + " – " + range.outside().high());
  }

  @Override public boolean isVisible(DrawContext ctx) {
    var s = ctx.getDataContext().getDataSeries();
    return range.end().time() >= s.getVisibleStartTime()
        && range.outside().time() <= s.getVisibleEndTime();
  }

  @Override public void layout(DrawContext ctx) {
    var bar = range.outside();
    int half = Math.max(1, (int) (ctx.getBarWidthAsDouble() / 2));
    x = ctx.translateTime(bar.time());
    left = x - half;
    right = ctx.translateTime(range.end().time()) + half;
    top = ctx.translateValue(bar.high());
    bottom = ctx.translateValue(bar.low());
    setBounds(new Rectangle2D.Double(left - 6, top - 18, right - left + 12, bottom - top + 21));
  }

  @Override public boolean contains(double px, double py, DrawContext ctx) {
    return (Math.abs(x - px) <= 7 && Math.abs(top - 10 - py) <= 7)
        || (left <= px && px <= right && (Math.abs(top - py) <= 3 || Math.abs(bottom - py) <= 3));
  }

  @Override public void draw(Graphics2D canvas, DrawContext ctx) {
    Graphics2D g = (Graphics2D) canvas.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      if (fill != null) {
        g.setColor(fill);
        g.fillRect(left, top, right - left, bottom - top);
      }
      g.setColor(color);
      g.setStroke(new BasicStroke(1.4f));
      g.drawLine(left, top, right, top);
      g.drawLine(left, bottom, right, bottom);
      int y = top - 10;
      var diamond = new Polygon(new int[]{x, x + 5, x, x - 5}, new int[]{y - 5, y, y + 5, y}, 4);
      g.fill(diamond);
    } finally {
      g.dispose();
    }
  }
}
