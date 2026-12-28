// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;

/** Decides when to look for a better way to the NAS. It never considers its work done: a way that was found may be lost again a second later, by one request over a connection that the old network has left behind. No Android classes here. */
final class Seeker {
    private static final long[] LATER = { 0, 3000, 5000, 8000, 12000, 20000, 30000, 60000 };
    private String mark = ""; private int tries; private long last;
    /** best: the way in use is the best there can be. True: try now. */
    synchronized boolean due(String mark, boolean best, long now) { if (!mark.equals(this.mark)) { this.mark = mark; tries = 0; last = now; return !best; } if (best) { tries = 0; last = now; return false; } if (now - last < LATER[Math.min(tries, LATER.length - 1)]) return false; tries++; last = now; return true; }

    /** What happened to the connection lately, for the report: times and names of ways, no addresses. */
    private static final ArrayDeque<String> log = new ArrayDeque<String>(); private static String said = "";
    static void note(String s) { synchronized (log) { if (s.equals(said)) return; said = s; log.add(new java.text.SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()) + " " + s); while (log.size() > 14) log.remove(); } }
    static String story() { synchronized (log) { StringBuilder b = new StringBuilder(); for (String s : log) b.append(b.length() > 0 ? "; " : "").append(s); return b.toString(); } }
}
