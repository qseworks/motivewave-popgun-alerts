package popgun;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import javax.imageio.ImageIO;

import com.motivewave.platform.sdk.common.DataContext;
import com.motivewave.platform.sdk.common.DataSeries;
import com.motivewave.platform.sdk.common.Defaults;
import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.common.SettingsBase;
import com.motivewave.platform.sdk.draw.Figure;
import com.motivewave.platform.sdk.study.Study;
import com.motivewave.platform.sdk.study.StudyHeader;

import popgun.Popgun.Side;

/** Runs against the final JAR and the actual SDK with an isolated, synthetic time chart. */
final class StudyTest {
  private static final long START = Instant.parse("2025-07-14T09:30:00Z").toEpochMilli();
  private static final int MINUTE = 60000;
  private record Candle(float open, float high, float low, float close) {}
  private record Alert(int index, Side side, float value) {}
  private final List<Candle> data = new ArrayList<>();
  private final List<Alert> alerts = new ArrayList<>();
  private int size, closed, checks;
  private boolean loading, replay, enabled = true;
  private long clock;
  private final Fixture study;
  private final DataContext context;
  private final DrawContext draw;

  // Desktop Settings needs the application theme. Use its SDK base store in headless mode.
  private static final class Fixture extends PopgunAlerts {
    private final SettingsBase store;
    Fixture(Defaults defaults) {
      initialize(defaults);
      store = new SettingsBase(getSettingsDescriptor());
    }
    @Override SettingsBase inputs() { return store; }
  }

  private static <T> T proxy(Class<T> type, BiFunction<String, Object[], Object> fn) {
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
        (p, method, args) -> fn.apply(method.getName(), args)));
  }

  private void check(boolean ok, String detail) {
    if (!ok) throw new AssertionError(detail);
    checks++;
  }

  private static long time(int index) { return START + (long) index * MINUTE; }
  private static int x(int i) { return 96 + 75 * i; }
  private static int y(double price) { return (int) Math.round(465 - (price - 90) * 12); }

  private Object seriesCall(String name, Object[] args) {
    int i = args == null ? -1 : (int) args[0];
    return switch (name) {
      case "size" -> size;
      case "getVisibleStartTime" -> START;
      case "getVisibleEndTime" -> time(size);
      case "getEndTime" -> time(i + 1);
      case "getStartTime" -> time(i);
      case "isBarComplete" -> i < closed;
      case "getHigh", "getLow", "getClose" -> {
        if (i < 0 || i >= closed || (replay && time(i + 1) > clock))
          throw new AssertionError("Read forming or future bar " + i);
        var c = data.get(i);
        yield name.equals("getHigh") ? c.high : name.equals("getLow") ? c.low : c.close;
      }
      default -> throw new AssertionError(name);
    };
  }

  StudyTest() throws ReflectiveOperationException, IOException {
    for (String line : Files.readAllLines(Path.of("test/POPGUN_SYNTHETIC.csv")).subList(1, 14)) {
      var c = line.split(",");
      check(Instant.parse(c[0] + "T" + c[1] + "Z").toEpochMilli() == time(data.size()), "bar times");
      data.add(new Candle(Float.parseFloat(c[2]), Float.parseFloat(c[3]),
          Float.parseFloat(c[4]), Float.parseFloat(c[5])));
    }
    Defaults defaults = proxy(Defaults.class, (name, args) -> switch (name) {
      case "getFont" -> new Font(Font.SANS_SERIF, Font.PLAIN, 12);
      case "getTextColor", "getLineColor" -> Color.GRAY;
      default -> throw new AssertionError(name);
    });
    var series = proxy(DataSeries.class, this::seriesCall);
    context = proxy(DataContext.class, (name, args) -> switch (name) {
      case "getDataSeries" -> series;
      case "getCurrentTime" -> clock;
      case "isLoadingData" -> loading;
      case "isReplayMode" -> replay;
      case "isSignalEnabled" -> enabled;
      case "signal" -> {
        check(!loading && enabled && args[2].toString().contains("Popgun"), "signal payload");
        alerts.add(new Alert((int) args[0], (Side) args[1], (float) args[3]));
        yield null;
      }
      default -> throw new AssertionError(name);
    });
    draw = proxy(DrawContext.class, (name, args) -> switch (name) {
      case "getDataContext" -> context;
      case "getBarWidthAsDouble" -> 75.0;
      case "getBounds" -> new Rectangle(50, 96, 1000, 405);
      case "translateTime" -> x((int) (((long) args[0] - START) / MINUTE));
      case "translateValue" -> y((double) args[0]);
      default -> throw new AssertionError(name);
    });

    var clazz = Class.forName("popgun.PopgunAlerts").asSubclass(Study.class);
    check(clazz.getProtectionDomain().getCodeSource().getLocation().toString().endsWith("PopgunAlerts.jar"),
        "study must come from the built JAR");
    Study direct = clazz.getConstructor().newInstance();
    direct.initialize(defaults);
    var h = clazz.getAnnotation(StudyHeader.class);
    check("qseworks".equals(h.menu()), "study menu");
    check(h.overlay() && h.signals() && !h.strategy() && h.name().equals("Popgun Alerts"), "header");
    var rd = direct.getRuntimeDescriptor();
    check(rd.getSignals().size() == 2 && rd.getSignal(Side.UP) != null && rd.getSignal(Side.DOWN) != null,
        "signals declared");
    study = new Fixture(defaults);
    check(!study.inputs().is(PopgunAlerts.FILTER, true) && study.inputs().getInteger(PopgunAlerts.EXPIRY) == 0,
        "standalone defaults");
  }

  private int count(Class<?> type) {
    int found = 0;
    for (Object obj : study.getFigures()) if (type.isInstance(obj)) found++;
    return found;
  }

  private void run() {
    size = closed = data.size();
    study.onNewDataSeries(context);
    study.onDataSeriesUpdated(context);
    study.onBarClose(context);
    check(alerts.isEmpty() && count(RangeFigure.class) == 2 && count(BreakFigure.class) == 2, "silent load");
    size = closed = 2;
    study.onNewDataSeries(context);
    for (int i = 2; i < data.size(); i++) {
      size = i + 1;
      study.onBarOpen(context);
      study.onDataSeriesUpdated(context);
      check(count(RangeFigure.class) == (i < 3 ? 0 : i < 9 ? 1 : 2), "no premature setup " + i);
      check(count(BreakFigure.class) == (i < 6 ? 0 : i < 12 ? 1 : 2), "no premature break " + i);
      closed++;
      if (i % 2 == 1) study.onDataSeriesUpdated(context);
      study.onBarClose(context);
      study.onBarClose(context);
      study.onDataSeriesUpdated(context);
      check(alerts.size() == (i < 5 ? 0 : i < 11 ? 1 : 2), "duplicates or missing close " + i);
    }
    check(alerts.equals(List.of(new Alert(5, Side.UP, 109), new Alert(11, Side.DOWN, 97))), "both sides");
    alerts.clear();
    var settings = study.inputs();
    settings.setDouble(PopgunAlerts.A, 114.0);
    settings.setDouble(PopgunAlerts.B, 113.0);
    settings.set(PopgunAlerts.FILTER, true);
    study.onSettingsUpdated(context);
    check(count(RangeFigure.class) == 1 && count(BreakFigure.class) == 1 && alerts.isEmpty(), "zone overlap");
    settings.set(PopgunAlerts.FILTER, false);
    settings.set(PopgunAlerts.EXPIRY, 2);
    study.onSettingsUpdated(context);
    check(count(RangeFigure.class) == 2 && count(BreakFigure.class) == 0, "expiry after boundary");
    settings.set(PopgunAlerts.EXPIRY, 0);
    study.onSettingsUpdated(context);

    // All future bars are present and flagged complete. Never read their prices.
    replay = true;
    clock = time(2);
    study.onNewDataSeries(context);
    check(study.getFigures().isEmpty(), "rewind before setup");
    clock = time(3);
    study.onBarClose(context);
    check(count(RangeFigure.class) == 1 && alerts.isEmpty(), "setup only");
    clock = time(6) - 1;
    study.onDataSeriesUpdated(context);
    check(count(BreakFigure.class) == 0 && alerts.isEmpty(), "one millisecond early");
    clock++;
    study.onBarClose(context);
    study.onBarClose(context);
    check(alerts.equals(List.of(new Alert(5, Side.UP, 109))), "replay close");
    clock = time(4);
    study.onDataSeriesUpdated(context);
    check(count(BreakFigure.class) == 0, "rewind removes future marker");
    clock = time(6);
    study.onBarClose(context);
    check(alerts.size() == 2, "one new replay pass");
    clock = time(12);
    loading = true;
    study.onBarClose(context);
    loading = false;
    study.onBarClose(context);
    check(alerts.size() == 2 && count(BreakFigure.class) == 2, "silent historical resume");
    clock = time(11);
    study.onDataSeriesUpdated(context);
    enabled = false;
    clock = time(12);
    study.onBarClose(context);
    enabled = true;
    study.onBarClose(context);
    check(alerts.size() == 2 && count(BreakFigure.class) == 2, "disabled signals");
    replay = false;
    study.clearState();
    study.onNewDataSeries(context);
    check(alerts.size() == 2 && count(BreakFigure.class) == 2, "silent switch back");
  }

  private void render(Path target) throws IOException {
    var chart = new BufferedImage(1104, 590, BufferedImage.TYPE_INT_RGB);
    var g = chart.createGraphics();
    var navy = new Color(0x172E45);
    var slate = new Color(0x50657A);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new Color(0xFAFBFD));
    g.fillRect(0, 0, chart.getWidth(), chart.getHeight());
    g.setFont(new Font("SansSerif", Font.BOLD, 27));
    g.setColor(navy);
    g.drawString("Popgun Alerts", 48, 48);
    g.setFont(new Font("SansSerif", Font.PLAIN, 16));
    g.setColor(slate);
    g.drawString("Synthetic 1-minute bars    /    UTC", 806, 47);
    g.drawString("A wick or a close on the boundary leaves the setup open.", 49, 78);
    g.setFont(new Font("SansSerif", Font.PLAIN, 14));
    for (int price = 90; price <= 118; price += 4) {
      g.setColor(new Color(0xDFE6EC));
      g.drawLine(54, y(price), 1044, y(price));
      g.setColor(slate);
      g.drawString(Integer.toString(price), 1052, y(price) + 5);
    }
    g.setStroke(new BasicStroke(1.8f));
    for (int i = 0; i < data.size(); i++) {
      var c = data.get(i);
      int x = x(i);
      g.setColor(navy);
      g.drawLine(x, y(c.high), x, y(c.low));
      int h = Math.max(1, Math.abs(y(c.close) - y(c.open)));
      int top = Math.min(y(c.close), y(c.open));
      g.setColor(c.close > c.open ? Color.WHITE : new Color(0x49627B));
      g.fillRect(x - 13, top, 26, h);
      g.setColor(navy);
      g.drawRect(x - 13, top, 26, h);
      g.setColor(slate);
      g.drawString("09:" + (30 + i), x - 20, 495);
    }
    for (Object obj : study.getFigures()) {
      Figure f = (Figure) obj;
      check(f.isVisible(draw), "visible figure");
      f.layout(draw);
      check(f.getBounds() != null, "figure geometry");
      f.draw(g, draw);
    }
    check((chart.getRGB(x(2), y(108) - 10) & 0xFFFFFF) == 0xD59727, "diamond");
    check((chart.getRGB(x(5), y(97) + 11) & 0xFFFFFF) == 0x00A58D, "up arrow");
    check((chart.getRGB(x(11), y(112) - 23) & 0xFFFFFF) == 0xE14B63, "down arrow");
    g.setColor(new Color(0xE9EFF4));
    g.fillRoundRect(48, 520, 1008, 50, 12, 12);
    g.setFont(new Font("SansSerif", Font.BOLD, 16));
    g.setColor(new Color(0x875500));
    g.drawString("◆   Setup and outside range", 80, 551);
    g.setColor(new Color(0x00695D));
    g.drawString("▲   09:35 closed at 109 > 108", 393, 551);
    g.setColor(new Color(0xAD2C45));
    g.drawString("▼   09:41 closed at 97 < 98", 727, 551);
    g.dispose();
    ImageIO.write(chart, "png", target.toFile());
  }

  public static void main(String[] args) throws Exception {
    var test = new StudyTest();
    test.run();
    test.render(Path.of(args[0]));
    System.out.println("SDK passed " + test.checks + " checks on the packaged JAR.");
  }
}
