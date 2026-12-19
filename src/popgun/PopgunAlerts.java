package popgun;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.motivewave.platform.sdk.common.DataContext;
import com.motivewave.platform.sdk.common.Defaults;
import com.motivewave.platform.sdk.common.SettingsBase;
import com.motivewave.platform.sdk.common.desc.BooleanDescriptor;
import com.motivewave.platform.sdk.common.desc.ColorDescriptor;
import com.motivewave.platform.sdk.common.desc.DoubleDescriptor;
import com.motivewave.platform.sdk.common.desc.EnabledDependency;
import com.motivewave.platform.sdk.common.desc.IntegerDescriptor;
import com.motivewave.platform.sdk.draw.Figure;
import com.motivewave.platform.sdk.study.Study;
import com.motivewave.platform.sdk.study.StudyHeader;

import popgun.Popgun.Bar;
import popgun.Popgun.Rules;
import popgun.Popgun.Side;

@StudyHeader(namespace="local.popgun", id="POPGUN_ALERTS", name="Popgun Alerts",
    label="Popgun", menu="Price Patterns", overlay=true, signals=true, supportsBarUpdates=false,
    desc="A diamond marks the completed inside–outside setup. A triangle marks the first "
        + "later close above or below its range. Configure notifications on the Signals tab.")
public class PopgunAlerts extends Study {
  static final String EXPIRY = "expiry", FILTER = "filter", A = "priceA", B = "priceB",
      RANGE = "rangeColor", ABOVE = "aboveColor", BELOW = "belowColor", SHADE = "shade";
  private static final Color GOLD = new Color(0xD59727), TEAL = new Color(0x00A58D),
      RED = new Color(0xE14B63);

  @Override public void initialize(Defaults defaults) {
    var sd = createSD();
    var tab = sd.addTab("Popgun");
    var group = tab.addGroup("Confirmation");
    group.addRow(new IntegerDescriptor(EXPIRY, "Expire after bars (0 = never)", 0, 0, 10000, 1)
        .setDescription("The last allowed bar can still confirm. Overlapping setups remain independent."));
    group = tab.addGroup("Manual zone");
    var use = new BooleanDescriptor(FILTER, "Require overlap with manual range", false);
    use.setDescription("Checks the outside bar only. Does not read any other study.");
    use.setAllowUserDefaults(false);
    group.addRow(use);
    group.addRow(price(A, "Price A"), price(B, "Price B"));
    sd.addDependency(new EnabledDependency(FILTER, A, B));
    group = tab.addGroup("Chart");
    group.addRow(new ColorDescriptor(RANGE, "Setup and range", GOLD),
        new BooleanDescriptor(SHADE, "Light fill", true));
    group.addRow(new ColorDescriptor(ABOVE, "Close above", TEAL),
        new ColorDescriptor(BELOW, "Close below", RED));
    sd.addQuickSettings(EXPIRY, FILTER, A, B);
    var rd = createRD();
    rd.declareSignal(Side.UP, "Popgun close above range");
    rd.declareSignal(Side.DOWN, "Popgun close below range");
    rd.setIDSettings(EXPIRY, FILTER, A, B);
    rd.setTopInsetPixels(28);
    rd.setBottomInsetPixels(20);
    setMinBars(3);
  }

  private static DoubleDescriptor price(String name, String label) {
    var d = new DoubleDescriptor(name, label, 0.0, -1.0e10, 1.0e10, 0.00001);
    d.setDescription("Either order. Equal prices select a single level. Touches count.");
    d.setAllowUserDefaults(false);
    return d;
  }

  SettingsBase inputs() { return getSettings(); }

  private enum Event { RESET, REFRESH, CLOSE }
  private boolean initialized, replay;
  private long handledThrough;

  @Override public synchronized void clearState() {
    super.clearState();
    initialized = false;
  }

  @Override public void onNewDataSeries(DataContext ctx) { rebuild(ctx, Event.RESET); }
  @Override public void onSettingsUpdated(DataContext ctx) { rebuild(ctx, Event.RESET); }
  @Override protected void calculateValues(DataContext ctx) { rebuild(ctx, Event.REFRESH); }
  @Override public void onBarOpen(DataContext ctx) { rebuild(ctx, Event.REFRESH); }
  @Override public void onBarClose(DataContext ctx) { rebuild(ctx, Event.CLOSE); }

  // Rebuild drawings from the same prefix after a reload, correction or replay rewind.
  // Only a new close callback may alert. Recalculation never replays historical signals.
  private synchronized void rebuild(DataContext ctx, Event event) {
    var series = ctx.getDataSeries();
    if (series == null || series.size() == 0) {
      setFigures(List.of());
      initialized = false;
      return;
    }
    var settings = inputs();
    var scan = new Popgun(new Rules(settings.getInteger(EXPIRY, 0),
        settings.is(FILTER, false), (float) settings.getDouble(A, 0.0),
        (float) settings.getDouble(B, 0.0)));
    boolean inReplay = ctx.isReplayMode();
    long clock = inReplay ? ctx.getCurrentTime() : Long.MAX_VALUE;
    long through = Long.MIN_VALUE;
    int last = -1;
    int size = series.size();
    for (int i = 0; i < size; i++) {
      long end = series.getEndTime(i);
      if (end > clock) break;
      if (!series.isBarComplete(i)) {
        if (i + 1 < size) scan.gap();
        continue;
      }
      scan.add(new Bar(i, series.getStartTime(i), series.getHigh(i), series.getLow(i),
          series.getClose(i)));
      through = end;
      last = i;
    }

    var figures = new ArrayList<Figure>();
    Color neutral = settings.getColor(RANGE, GOLD);
    boolean shade = settings.is(SHADE, true);
    for (var range : scan.ranges()) figures.add(new RangeFigure(range, neutral, shade));
    var breaks = scan.breaks();
    Color up = settings.getColor(ABOVE, TEAL), down = settings.getColor(BELOW, RED);
    for (var b : breaks) figures.add(new BreakFigure(b, b.side() == Side.UP ? up : down));
    setFigures(figures);

    boolean reset = !initialized || event == Event.RESET || ctx.isLoadingData()
        || inReplay != replay || through < handledThrough;
    replay = inReplay;
    initialized = true;
    if (reset) {
      handledThrough = through;
      return;
    }
    if (event != Event.CLOSE || through <= handledThrough) return;
    handledThrough = through;
    for (var b : breaks.reversed()) {
      if (b.bar().index() != last) break;
      if (ctx.isSignalEnabled(b.side())) ctx.signal(last, b.side(), b.message(), b.bar().close());
    }
  }
}
