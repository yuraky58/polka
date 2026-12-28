// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import org.json.*;

/**
 * Uploads a big file in pieces, so that after a break it goes on from the last piece. This is how the web File Station sends files; Synology does not document it.
 * So the NAS is first asked with two tiny pieces, and the real file goes under a temporary name until its length is checked. Pure Java.
 */
final class Slices {
    static final long MIN = 32L << 20; static int PIECE = 8 << 20;
    /** NAS id: whether it takes pieces. */
    static final Map<String, Boolean> known = Collections.synchronizedMap(new HashMap<String, Boolean>());
    static final class At { String tmp, part; long off; Runnable saved; void set(String t, long o) { tmp = t; off = o; if (saved != null) saved.run(); } void clear() { part = null; set(null, 0); } }
    static final class Unfit extends IOException { }

    private static final Syno.Progress NONE = new Syno.Progress() { public void at(long d) { } };
    private static Map<String, String> m(String... a) { Map<String, String> p = new LinkedHashMap<String, String>(); for (int i = 0; i < a.length; i += 2) p.put(a[i], a[i + 1]); return p; }
    private static String list(String p) { return "[" + NasSide.q(p) + "]"; }
    static long size(Syno s, String path) throws IOException {
        JSONArray a; try { a = s.call("SYNO.FileStation.List", 2, "getinfo", m("path", list(path), "additional", "[\"size\"]")).optJSONArray("files"); } catch (Syno.ApiError e) { if (e.code == 408) return -1; throw e; }
        JSONObject o = a == null ? null : a.optJSONObject(0), x = o == null ? null : o.optJSONObject("additional"); return o == null || !o.has("isdir") || o.optInt("code") != 0 || x == null ? -1 : x.optLong("size", -1);
    }
    static void delete(Syno s, String path) throws IOException { s.call("SYNO.FileStation.Delete", 2, "delete", m("path", list(path), "recursive", "false")); }
    private static String name() { return "polka-" + UUID.randomUUID().toString().substring(0, 8) + ".part"; }

    static boolean can(Syno s, String nas, String folder) throws IOException {
        Boolean k = known.get(nas); if (k != null) return k; String n = name(), p = folder + "/" + n; boolean ok = false; byte[] a = "polka checks ".getBytes("UTF-8"), b = "uploads in pieces".getBytes("UTF-8");
        try { String t = s.slice(folder, n, a.length + b.length, 0, null, a, a.length, false, NONE); if (t != null) { s.slice(folder, n, a.length + b.length, 0, t, b, b.length, true, NONE); ok = size(s, p) == a.length + b.length && s.same(p, "1ed0ac02ea70e8823a1b44fcafe79da1"); } } catch (Syno.ApiError e) { if (e.api.equals("SYNO.API.Auth") || e.code == 407 || e.code == 414 || e.code == 415 || e.code == 416 || e.code == 419) throw e; }
        if (size(s, p) >= 0) delete(s, p); known.put(nas, ok); return ok;
    }

    /** False when the name is taken and must not be overwritten. Unfit: send it the usual way. */
    static boolean send(Syno s, At t, String folder, String name, long size, long mtime, boolean over, Syno.Source src, Syno.Progress pr) throws IOException {
        String to = folder + "/" + name; if (!over && size(s, to) >= 0) { t.clear(); return false; }
        if (t.part == null || t.tmp == null || t.off > size) { t.part = name(); t.set(null, 0); }
        InputStream in = src.open(); byte[] b = new byte[(int) Math.min(PIECE, size)];
        try {
            for (long k = t.off; k > 0; ) { pr.at(t.off); long n = in.skip(k); if (n <= 0) { n = in.read(b, 0, (int) Math.min(b.length, k)); if (n <= 0) throw new Syno.SizeError(); } k -= n; }
            while (t.off < size) {
                int n = 0, r; while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r; if (n == 0 || t.off + n > size) throw new Syno.SizeError();
                boolean last = t.off + n == size; if (last && in.read() >= 0 || !last && n < b.length) throw new Syno.SizeError();
                final long at = t.off; final Syno.Progress up = pr; String x;
                try { x = s.slice(folder, t.part, size, mtime, t.tmp, b, n, last, new Syno.Progress() { public void at(long d) throws IOException { up.at(at + d); } }); }
                catch (Syno.ApiError e) { t.clear(); if (at == 0) throw e; throw new Unfit(); } // the NAS has thrown the pieces away
                if (last) { t.off = size; break; } if (x == null) { t.clear(); throw new Unfit(); } t.set(x, t.off + n);
            }
        } finally { in.close(); }
        String part = folder + "/" + t.part; long have = size(s, part); t.clear();
        if (have != size) { if (have >= 0) delete(s, part); throw new Unfit(); } // a piece that arrived twice because its answer was lost
String old = null; if (size(s, to) >= 0) { if (!over) { delete(s, part); return false; } int d = name.lastIndexOf('.'); old = Say.t("{0} (прежняя версия {1}){2}", (d > 0 ? name.substring(0, d) : name), UUID.randomUUID().toString().substring(0, 4), (d > 0 ? name.substring(d) : "")); rename(s, to, old); } // the old file goes only when the new one stands in its place
        try { rename(s, part, name); } catch (IOException e) { if (old != null) try { rename(s, folder + "/" + old, name); } catch (IOException x) { } throw e; }
        if (old != null) try { delete(s, folder + "/" + old); } catch (IOException e) { } return true;
    }
    private static void rename(Syno s, String path, String to) throws IOException { s.call("SYNO.FileStation.Rename", 2, "rename", m("path", list(path), "name", list(to))); }
}
