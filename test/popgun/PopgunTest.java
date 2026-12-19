package popgun;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import popgun.Popgun.Bar;
import popgun.Popgun.Break;
import popgun.Popgun.Range;
import popgun.Popgun.Rules;
import popgun.Popgun.Side;

final class PopgunTest {
  private static final Rules DEFAULT = new Rules(0, false, 0, 0);
  private static int checks;

  static void check(boolean pass, String detail) {
    if (!pass) throw new AssertionError(detail);
    checks++;
  }

  private static Bar b(int i, float h, float l, float c) {
    return new Bar(i, i * 60000L, h, l, c);
  }

  // The outside bar is still entirely within the original reference bar.
  private static final Bar REF = b(0, 110, 90, 99), IN = b(1, 105, 95, 101),
      OUT = b(2, 108, 92, 108), WICK = b(3, 109, 91, 106),
      UP = b(4, 112, 97, 109), DOWN = b(4, 106, 89, 91);

  private static Popgun scan(Rules rules, Bar... input) {
    var pg = new Popgun(rules);
    for (var bar : input) pg.add(bar);
    return pg;
  }

  private static void examples() {
    check(scan(DEFAULT, REF, IN).ranges().isEmpty(), "too early");
    var pg = scan(DEFAULT, REF, IN, OUT);
    check(pg.ranges().equals(List.of(new Range(OUT, OUT))) && pg.breaks().isEmpty(), "neutral");
    pg.add(WICK);
    check(pg.breaks().isEmpty(), "two wicks");
    pg.add(UP);
    pg.add(b(5, 115, 88, 89));
    check(pg.breaks().equals(List.of(new Break(UP, Side.UP, 1))), "first close only");
    check(pg.ranges().equals(List.of(new Range(OUT, UP))), "range freezes");
    check(scan(DEFAULT, REF, IN, OUT, WICK, DOWN).breaks()
        .equals(List.of(new Break(DOWN, Side.DOWN, 1))), "down");
    for (int edge : new int[]{108, 92}) {
      check(scan(DEFAULT, REF, IN, OUT, b(3, 112, 91, edge)).breaks().isEmpty(), "close tie");
    }
    for (var inside : List.of(b(1, 110, 95, 100), b(1, 105, 90, 100))) {
      check(scan(DEFAULT, REF, inside, b(2, 111, 88, 100)).ranges().isEmpty(), "inside tie");
    }
    for (var outside : List.of(b(2, 105, 94, 100), b(2, 108, 95, 100))) {
      check(scan(DEFAULT, REF, IN, outside).ranges().isEmpty(), "outside tie");
    }
    check(scan(DEFAULT, REF, IN, OUT, b(3, 110, 91, Math.nextUp(108f))).breaks().size() == 1,
        "smallest representable increase");
    check(scan(DEFAULT, REF, IN, OUT, b(3, 109, 90, Math.nextDown(92f))).breaks().size() == 1,
        "smallest representable decrease");
    check(scan(new Rules(1, false, 0, 0), REF, IN, OUT, WICK, UP).breaks().isEmpty(), "expired");
    check(scan(new Rules(2, false, 0, 0), REF, IN, OUT, WICK, UP).breaks().size() == 1, "expiry inclusive");
    check(scan(new Rules(0, true, 109, 108), REF, IN, OUT, WICK, UP).breaks().size() == 1, "touch");
    check(scan(new Rules(0, true, 110, 109), REF, IN, OUT, WICK, UP).ranges().isEmpty(), "filter");
    check(scan(new Rules(0, true, 99, 99), REF, IN, OUT, WICK, UP).breaks().size() == 1, "level");
    var nested = scan(DEFAULT, REF, IN, OUT, b(3, 104, 96, 100), b(4, 106, 94, 99));
    var first = b(5, 107, 95, 107);
    var second = b(6, 106, 90, 91);
    nested.add(first);
    nested.add(second);
    check(nested.breaks().equals(List.of(new Break(first, Side.UP, 1),
        new Break(second, Side.DOWN, 1))), "independent ranges");
    var both = b(5, 111, 95, 110);
    check(scan(DEFAULT, REF, IN, OUT, b(3, 104, 96, 100), b(4, 106, 94, 99), both)
        .breaks().equals(List.of(new Break(both, Side.UP, 2))), "coincident ranges");
    var newOutside = b(4, 112, 94, 111);
    var two = scan(DEFAULT, REF, IN, OUT, b(3, 104, 96, 100), newOutside);
    check(two.ranges().size() == 2 && two.breaks().equals(List.of(new Break(newOutside, Side.UP, 1))),
        "old break and new neutral setup on one bar");
    for (var bad : List.of(b(3, 120, 90, Float.NaN), b(3, 80, 100, 95), b(3, 110, 90, 200))) {
      var gap = scan(DEFAULT, REF, IN, OUT, bad, UP);
      check(gap.breaks().isEmpty() && gap.ranges().getFirst().end() == OUT, "data gap");
    }
  }

  // Independent look-forward oracle, restricted to each currently available prefix.
  private static void prefixes() {
    var random = new Random(257);
    var data = new ArrayList<Bar>();
    for (int i = 0; i < 300; i++) {
      int lo = random.nextInt(11) + 90, hi = random.nextInt(11) + 101;
      data.add(b(i, hi, lo, random.nextInt(lo, hi + 1)));
    }
    for (int lifetime : new int[]{0, 1, 2, 5, 30}) {
      for (boolean zone : new boolean[]{false, true}) {
        var rules = new Rules(lifetime, zone, 109, 112);
        var stream = new Popgun(rules);
        for (int n = 1; n <= data.size(); n++) {
          stream.add(data.get(n - 1));
          var observed = stream.ranges();
          int expected = 0;
          int[] counts = new int[n];
          for (int i = 2; i < n; i++) {
            var ref = data.get(i - 2);
            var in = data.get(i - 1);
            var out = data.get(i);
            if (in.high() >= Math.min(ref.high(), out.high())
                || in.low() <= Math.max(ref.low(), out.low()) || (zone && out.high() < 109)) continue;
            expected++;
            int end = lifetime == 0 ? n - 1 : Math.min(n - 1, i + lifetime);
            for (int k = i + 1; k <= end; k++) {
              float close = data.get(k).close();
              if (close > out.high() || close < out.low()) {
                counts[k] += close > out.high() ? 1 : -1;
                end = k;
                break;
              }
            }
            check(observed.contains(new Range(out, data.get(end))), "wrong range at " + i);
          }
          check(observed.size() == expected, "no extra setups");
          var events = new ArrayList<Break>();
          for (int i = 0; i < n; i++) {
            if (counts[i] != 0) events.add(new Break(data.get(i),
                counts[i] > 0 ? Side.UP : Side.DOWN, Math.abs(counts[i])));
          }
          check(stream.breaks().equals(events), "prefix at " + n + " " + rules);
        }
      }
    }
  }

  public static void main(String[] args) {
    examples();
    prefixes();
    System.out.println("Popgun engine passed " + checks + " checks across 3,000 history prefixes and edge cases.");
  }
}
