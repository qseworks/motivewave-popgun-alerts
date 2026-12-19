package popgun;

import java.util.ArrayList;
import java.util.List;

/** A chronological scan of completed price bars. Contains no platform or clock state. */
final class Popgun {
  enum Side { UP, DOWN }

  record Bar(int index, long time, float high, float low, float close) {
    boolean valid() {
      return Float.isFinite(high) && Float.isFinite(low) && low <= close && close <= high;
    }

    boolean inside(Bar other) {
      return high < other.high && low > other.low;
    }
  }

  record Rules(int expiry, boolean filter, float priceA, float priceB) {
    boolean accepts(Bar outside) {
      return !filter || (outside.low <= Math.max(priceA, priceB)
          && outside.high >= Math.min(priceA, priceB));
    }
  }

  // Each range is neutral for its entire lifetime, even when a later close confirms it.
  record Range(Bar outside, Bar end) {}
  record Break(Bar bar, Side side, int count) {
    String message() {
      String which = side == Side.UP ? "above" : "below";
      return "Popgun closed " + which + (count == 1 ? " range" : " " + count + " ranges")
          + " at " + bar.close;
    }
  }

  private final Rules rules;
  private final List<Bar> active = new ArrayList<>();
  private final List<Range> finished = new ArrayList<>();
  private final List<Break> breaks = new ArrayList<>();
  private Bar previous;
  private boolean previousInside;

  Popgun(Rules rules) {
    this.rules = rules;
  }

  /** A gap ends pending ranges and prevents detecting across missing data. */
  void gap() {
    for (var outside : active) finished.add(new Range(outside, previous));
    active.clear();
    previous = null;
    previousInside = false;
  }

  void add(Bar bar) {
    if (!bar.valid()) {
      gap();
      return;
    }

    // Resolve older ranges first. The accepted outside bar can never confirm itself.
    int up = 0, down = 0, keep = 0;
    for (var outside : active) {
      if (bar.close > outside.high) up++;
      else if (bar.close < outside.low) down++;
      else if (rules.expiry == 0 || bar.index - outside.index < rules.expiry) {
        active.set(keep++, outside);
        continue;
      }
      finished.add(new Range(outside, bar));
    }
    active.subList(keep, active.size()).clear();
    if (up > 0) breaks.add(new Break(bar, Side.UP, up));
    if (down > 0) breaks.add(new Break(bar, Side.DOWN, down));

    if (previousInside && previous.inside(bar) && rules.accepts(bar)) active.add(bar);
    previousInside = previous != null && bar.inside(previous);
    previous = bar;
  }

  List<Range> ranges() {
    var all = new ArrayList<>(finished);
    for (var outside : active) all.add(new Range(outside, previous));
    return all;
  }

  List<Break> breaks() { return List.copyOf(breaks); }
}
