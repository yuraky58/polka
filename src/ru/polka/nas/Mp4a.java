// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;

/** The sound track of an MP4 whose format Android leaves silent, as cameras like it: G.711 and plain samples. Reads the index of the file and then any moment of it. No Android classes here. */
final class Mp4a {
    interface Src { int read(long at, byte[] b, int off, int len) throws IOException; long size() throws IOException; }
    /** What stands in the file, such as "ulaw"; name is what Rtsp.pcm understands or empty. */
    String code = "", name = ""; int rate = 8000, ch = 1; private long scale = 8000, count; private int one; private int[] sizes; private long[] chunks; private int[] stts, stsc; private final Src s;
    private Mp4a(Src s) { this.s = s; }
    boolean ours() { return name.length() > 0; }

    /** null: not an MP4 or no sound in it. */
    static Mp4a open(Src s) throws IOException {
        long at = 0, all = s.size(); byte[] h = new byte[16]; for (int n = 0; at + 8 <= all && n < 1000; n++) { int k = full(s, at, h, (int) Math.min(16, all - at)); if (k < 8) return null; long z = u32(h, 0); String t = four(h, 4); if (n == 0 && !t.matches("ftyp|styp|moov|free|skip|wide|mdat")) return null; int head = 8; if (z == 1) { if (k < 16) return null; z = u32(h, 8) << 32 | u32(h, 12); head = 16; } else if (z == 0) z = all - at; if (z < head) return null;
            if (t.equals("moov")) { if (z > 64 << 20) return null; byte[] b = new byte[(int) z - head]; if (full(s, at + head, b, b.length) < b.length) return null; try { return moov(s, b); } catch (RuntimeException e) { return null; } } at += z; } return null;
    }
    private static int full(Src s, long at, byte[] b, int len) throws IOException { int k = 0, n; while (k < len && (n = s.read(at + k, b, k, len - k)) > 0) k += n; return k; }
    private static long u32(byte[] b, int i) { return (b[i] & 255L) << 24 | (b[i + 1] & 255) << 16 | (b[i + 2] & 255) << 8 | b[i + 3] & 255; } private static int u16(byte[] b, int i) { return (b[i] & 255) << 8 | b[i + 1] & 255; }
    private static String four(byte[] b, int i) { StringBuilder x = new StringBuilder(); for (int k = 0; k < 4; k++) { int c = b[i + k] & 255; x.append(c > 32 && c < 127 ? (char) c : '.'); } return x.toString(); }
    /** Where a box lies within another: {start of what is in it, end}; null if it is not there. */
    private static int[] box(byte[] b, int from, int to, String t, int skip) { for (int i = from; i + 8 <= to; ) { long z = u32(b, i); if (z < 8 || i + z > to) return null; if (four(b, i + 4).equals(t) && skip-- == 0) return new int[] { i + 8, (int) (i + z) }; i += z; } return null; }
    private static Mp4a moov(Src s, byte[] b) {
        for (int n = 0; ; n++) { int[] trak = box(b, 0, b.length, "trak", n); if (trak == null) return null; int[] md = box(b, trak[0], trak[1], "mdia", 0); if (md == null) continue; int[] hd = box(b, md[0], md[1], "hdlr", 0), mh = box(b, md[0], md[1], "mdhd", 0), mi = box(b, md[0], md[1], "minf", 0); if (hd == null || mh == null || mi == null || !four(b, hd[0] + 8).equals("soun")) continue; int[] st = box(b, mi[0], mi[1], "stbl", 0); if (st == null) continue;
            Mp4a m = new Mp4a(s); m.scale = Math.max(1, u32(b, mh[0] + (b[mh[0]] == 1 ? 20 : 12))); int[] sd = box(b, st[0], st[1], "stsd", 0); if (sd == null) return null; int e = sd[0] + 8; m.code = four(b, e + 4); m.ch = Math.max(1, Math.min(2, u16(b, e + 24))); int bits = u16(b, e + 26); m.rate = u16(b, e + 32); if (m.rate < 1000) m.rate = (int) Math.min(192000, m.scale); if (m.rate < 1000) return m;
            String name = m.code.equals("ulaw") ? "pcmu" : m.code.equals("alaw") ? "pcma" : bits == 16 && m.code.equals("twos") ? "l16" : bits == 16 && m.code.equals("sowt") ? "s16" : ""; if (name.length() == 0) return m;
            int[] tt = box(b, st[0], st[1], "stts", 0), sc = box(b, st[0], st[1], "stsc", 0), sz = box(b, st[0], st[1], "stsz", 0), co = box(b, st[0], st[1], "stco", 0), c6 = box(b, st[0], st[1], "co64", 0); if (tt == null || sc == null || sz == null || co == null && c6 == null) return m;
            m.stts = table(b, tt, 2); m.stsc = table(b, sc, 3); m.one = (int) u32(b, sz[0] + 4); m.count = u32(b, sz[0] + 8); if (m.one == 0) { m.sizes = new int[room(m.count, sz, 12, 4)]; for (int i = 0; i < m.sizes.length; i++) m.sizes[i] = (int) u32(b, sz[0] + 12 + i * 4); }
            int[] c = co != null ? co : c6; int w = co != null ? 4 : 8; m.chunks = new long[room(u32(b, c[0] + 4), c, 8, w)]; for (int i = 0; i < m.chunks.length; i++) m.chunks[i] = w == 4 ? u32(b, c[0] + 8 + i * 4) : u32(b, c[0] + 8 + i * 8) << 32 | u32(b, c[0] + 12 + i * 8); m.name = name; return m; }
    }
    private static int room(long n, int[] box, int head, int each) { if (n < 0 || n > (box[1] - box[0] - head) / each) throw new IllegalArgumentException(); return (int) n; }
    private static int[] table(byte[] b, int[] box, int w) { int[] r = new int[room(u32(b, box[0] + 4), box, 8, w * 4) * w]; for (int i = 0; i < r.length; i++) r[i] = (int) u32(b, box[0] + 8 + i * 4); return r; }

    /** The number of the sample that sounds at this moment; -1 after the end. */
    private long sample(long ms) { long t = ms * scale / 1000, n = 0; for (int i = 0; i + 1 < stts.length; i += 2) { long d = Math.max(0, stts[i + 1]), k = stts[i]; if (d == 0) { n += k; continue; } if (t < k * d) return n + t / d; t -= k * d; n += k; } return -1; }
    /** About so much sound from this moment on, as samples of 16 bits; null after the end. */
    byte[] at(long ms, int length) throws IOException { try { return part(ms, length); } catch (RuntimeException e) { return null; } } // a spoilt index
    private byte[] part(long ms, int length) throws IOException {
        long from = sample(ms), to = sample(ms + length); if (from < 0) return null; if (to < 0) to = count; if (to <= from) to = from + 1; ByteArrayOutputStream o = new ByteArrayOutputStream(); long first = 0; int chunk = 0;
        for (int i = 0; i + 2 < stsc.length && from < to; i += 3) { long last = i + 5 < stsc.length ? stsc[i + 3] - 1 : chunks.length, per = Math.max(1, stsc[i + 1]); chunk = stsc[i] - 1; long n = Math.max(0, last - chunk); if (from >= first + n * per) { first += n * per; continue; }
            while (from < to) { long k = (from - first) / per; if (k >= n) break; int c = (int) (chunk + k); if (c < 0 || c >= chunks.length) return o.size() > 0 ? pcm(o) : null; long in = first + k * per, at = chunks[c]; if (one > 0) at += (from - in) * one; else for (long x = in; x < from; x++) at += sizes[(int) x]; long stop = Math.min(to, in + per), z = 0; if (one > 0) z = (stop - from) * one; else for (long x = from; x < stop && x < sizes.length; x++) z += sizes[(int) x]; if (z <= 0 || o.size() + z > 1 << 20) return o.size() > 0 ? pcm(o) : null; byte[] b = new byte[(int) z]; int got = full(s, at, b, b.length); o.write(b, 0, got); if (got < b.length) return pcm(o); from = stop; } first += n * per; }
        return o.size() == 0 ? null : pcm(o);
    }
    private byte[] pcm(ByteArrayOutputStream o) { byte[] b = o.toByteArray(); return name.equals("s16") ? b : Rtsp.pcm(name, b, 0, b.length); }
}
