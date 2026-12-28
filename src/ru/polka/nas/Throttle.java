// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

/** One speed limit for everything that goes through at the same time. Pure Java. */
final class Throttle {
    static volatile long perSecond; static volatile boolean awayOnly = true; private static double free;
    static boolean on(boolean home) { return perSecond > 0 && !(home && awayOnly); }
    /** Books the bytes and returns how many milliseconds to wait before the next ones. A quarter of a second may be taken in advance. */
    static synchronized long book(long bytes, long now, long limit) { free = Math.max(free, now) + bytes * 1000.0 / limit; return Math.max(0, (long) (free - now) - 250); }
    static void take(long bytes, boolean home) throws Syno.Halt {
        if (bytes <= 0 || !on(home)) return; long w = book(bytes, System.nanoTime() / 1000000L, perSecond);
        if (w > 0) try { Thread.sleep(Math.min(w, 2000)); } catch (InterruptedException e) { throw new Syno.Halt(); }
    }
}
