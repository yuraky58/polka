// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;

/** Copies of files that another app has lent only for a while: such a loan ends when Polka is updated or its process is gone, and the upload could not go on. No Android classes here. */
final class Keep {
    /** So much of the phone's memory stays free in any case. */
    static final long SPARE = 2L << 30;
    interface Stop { boolean now(); }
    static boolean room(long free, long size) { return free - Math.max(0, size) >= SPARE; }
    /** The whole file or nothing: null when there is no more room or nobody needs it any longer. */
    static File copy(File dir, Syno.Source src, long size, Stop stop) throws IOException {
        dir.mkdirs(); if (!room(dir.getUsableSpace(), size)) return null; File f = File.createTempFile("keep", null, dir); boolean ok = false;
        try { InputStream i = src.open(); try { OutputStream o = new FileOutputStream(f); try { byte[] b = new byte[262144]; int n; long all = 0, seen = 0; while ((n = i.read(b)) > 0) { if (stop.now()) return null; o.write(b, 0, n); all += n; if (all - seen > 64 << 20) { seen = all; if (!room(dir.getUsableSpace(), 0)) return null; } } } finally { o.close(); } } finally { i.close(); } ok = true; return f; } finally { if (!ok) f.delete(); }
    }
    /** What no transfer names any more goes. */
    static void sweep(File dir, Set<String> used) { File[] l = dir.listFiles(); if (l != null) for (File f : l) if (!used.contains(f.getName())) f.delete(); }
    /** Which of those that wait this file is: by name and length, or, if it was renamed on the way, by length and time. -1: none. */
    static int match(String[] names, long[] sizes, long[] times, String name, long size, long time) {
        for (int i = 0; i < names.length; i++) if (names[i].equals(name) && (sizes[i] < 0 || size < 0 || sizes[i] == size)) return i;
        for (int i = 0; i < names.length; i++) if (size > 0 && sizes[i] == size && time > 0 && times[i] == time) return i; return -1;
    }
}
