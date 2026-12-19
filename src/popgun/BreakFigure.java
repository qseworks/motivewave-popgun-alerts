package popgun;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;

import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.draw.Figure;

/** One arrow per confirmed bar and direction, including simultaneous confirmations. */
final class BreakFigure extends Figure {
  final Popgun.Break event;
  private final Color color;
  private Polygon arrow;

  BreakFigure(Popgun.Break event, Color color) {
    this.event = event;
    this.color = color;
    setPopupMessage(event.message());
  }

  @Override public boolean isVisible(DrawContext ctx) {
    var s = ctx.getDataContext().getDataSeries();
    return event.bar().time() >= s.getVisibleStartTime() && event.bar().time() <= s.getVisibleEndTime();
  }

  @Override public void layout(DrawContext ctx) {
    var bar = event.bar();
    boolean up = event.side() == Popgun.Side.UP;
    int x = ctx.translateTime(bar.time());
    // Leave room for a new setup diamond on the same candle.
    int tip = up ? ctx.translateValue(bar.low()) + 5 : ctx.translateValue(bar.high()) - 17;
    int base = tip + (up ? 10 : -10);
    arrow = new Polygon(new int[]{x, x - 6, x + 6}, new int[]{tip, base, base}, 3);
    setBounds(new Rectangle2D.Double(x - 8, Math.min(tip, base) - 2, 16, 14));
  }

  @Override public void draw(Graphics2D canvas, DrawContext ctx) {
    Graphics2D g = (Graphics2D) canvas.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(color);
      g.fill(arrow);
    } finally {
      g.dispose();
    }
  }
}
