// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.util.*;
public class MarksTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  /** Does what the phone does with the condition: the numbers that exist, filtered. */
  static List<Long> pick(String w, long... ids) { List<Long> r = new ArrayList<>(); for (long i : ids) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(_id>(\\d+)(?: OR \\(_id>(\\d+) AND _id<=(\\d+)(?: AND _id NOT IN \\(([\\d,]+)\\))?\\))?\\)").matcher(w); if (!m.matches()) throw new Error(w); boolean y = i > Long.parseLong(m.group(1)); if (m.group(2) != null) y |= i > Long.parseLong(m.group(2)) && i <= Long.parseLong(m.group(3)) && !(m.group(4) != null && Arrays.asList(m.group(4).split(",")).contains("" + i)); if (y) r.add(i); } return r; }
  public static void main(String[] a) {
    Set<String> s = new TreeSet<>(); long base = 1000, mark = 1000; ok(pick(Marks.where(base, mark, s), 990, 1000, 1001).equals(Arrays.asList(1001L)), "only what comes after switching on");
    s = Marks.add(s, 1005, base, mark = 1005); ok(pick(Marks.where(base, mark, s), 1000, 1003, 1005, 1006).equals(Arrays.asList(1003L, 1006L)), "a video that began before the picture and ended after it is not lost");
    s = Marks.add(s, 1003, base, mark); ok(pick(Marks.where(base, mark, s), 1000, 1003, 1005).isEmpty(), "and is sent once");
    for (long i = 1006; i <= 3000; i++) s = Marks.add(s, i, base, mark = i); ok(s.size() == Marks.BACK && pick(Marks.where(base, mark, s), 2400, 2501, 3000, 3001).equals(Arrays.asList(3001L)), "memory does not grow " + s.size());
    ok(pick(Marks.where(0, 0, new TreeSet<String>()), 1, 5).size() == 2, "all the old ones"); ok(!Marks.ready(100, 110) && Marks.ready(100, 115) && Marks.ready(9999, 100), "a picture still being written waits");
  }
}
