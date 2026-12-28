// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;

/**
 * Which pictures are new. Android numbers them as they appear, but a video gets its number when the recording starts and can be read only when it ends,
 * after pictures with higher numbers may already have gone. So the last 500 numbers are looked at again, except those that were dealt with. Pure Java.
 */
final class Marks {
    static final int BACK = 500;
    /** Camera apps write a picture in several goes; it is left alone until it has not changed for so many seconds. */
    static final int REST = 15;
    static long low(long base, long mark) { return Math.max(base, mark - BACK); }
    /** Condition for the numbers alone. */
    static String where(long base, long mark, Collection<String> seen) {
        long low = low(base, mark); StringBuilder b = new StringBuilder(); for (String s : seen) { long i = Long.parseLong(s); if (i > low && i <= mark) b.append(b.length() > 0 ? "," : "").append(i); }
        return "(_id>" + mark + (low < mark ? " OR (_id>" + low + " AND _id<=" + mark + (b.length() > 0 ? " AND _id NOT IN (" + b + ")" : "") + ")" : "") + ")";
    }
    static Set<String> add(Collection<String> seen, long id, long base, long mark) { Set<String> r = new TreeSet<String>(); long low = low(base, mark); for (String s : seen) if (Long.parseLong(s) > low) r.add(s); if (id > low) r.add(String.valueOf(id)); return r; }
    static boolean ready(long changed, long now) { return changed <= now - REST || changed > now + 60; } // a date from the future says nothing
}
