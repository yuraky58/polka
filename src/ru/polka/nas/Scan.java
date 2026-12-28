// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;

/** Paper on a photo: where its corners are, how to make it read like a scan, and a small PDF writer. Pure Java. */
final class Scan {
    /** Corners as x,y pairs in 0..1: top left, top right, bottom right, bottom left. Expects a small picture, about 200 px wide. */
    static float[] corners(int[] px, int w, int h) {
        int[] g = new int[w * h], hist = new int[256];
        for (int i = 0; i < g.length; i++) { int p = px[i]; g[i] = ((p >> 16 & 255) * 3 + (p >> 8 & 255) * 6 + (p & 255)) / 10; }
        int[] s = blur(g, w, h, 2); for (int v : s) hist[v]++;
        int t = otsu(hist, s.length); boolean[] seen = new boolean[s.length]; int best = 0; float[] out = null; int[] st = new int[s.length];
        for (int i = 0; i < s.length; i++) if (!seen[i] && s[i] > t) { // the largest bright spot is taken for the sheet
            int n = 0, top = 0; st[top++] = i; seen[i] = true; int[] e = { i, i, i, i };
            while (top > 0) {
                int c = st[--top], x = c % w, y = c / w; n++;
                if (x + y < e[0] % w + e[0] / w) e[0] = c; if (x - y > e[1] % w - e[1] / w) e[1] = c; if (x + y > e[2] % w + e[2] / w) e[2] = c; if (x - y < e[3] % w - e[3] / w) e[3] = c;
                if (x > 0 && !seen[c - 1] && s[c - 1] > t) { seen[c - 1] = true; st[top++] = c - 1; } if (x < w - 1 && !seen[c + 1] && s[c + 1] > t) { seen[c + 1] = true; st[top++] = c + 1; }
                if (y > 0 && !seen[c - w] && s[c - w] > t) { seen[c - w] = true; st[top++] = c - w; } if (y < h - 1 && !seen[c + w] && s[c + w] > t) { seen[c + w] = true; st[top++] = c + w; }
            }
            if (n > best) { best = n; out = new float[8]; for (int k = 0; k < 4; k++) { out[k * 2] = (e[k] % w + .5f) / w; out[k * 2 + 1] = (e[k] / w + .5f) / h; } }
        }
        float a = out == null ? 0 : area(out);
        // Not a sheet: too small, or the bright spot does not fill its own corners
        if (out == null || a < .15f || best / (float) s.length < a * .75f || a > .985f) return new float[] { .04f, .04f, .96f, .04f, .96f, .96f, .04f, .96f };
        return out;
    }
    static float area(float[] c) { float a = 0; for (int i = 0; i < 4; i++) { int j = (i + 1) % 4; a += c[i * 2] * c[j * 2 + 1] - c[j * 2] * c[i * 2 + 1]; } return Math.abs(a) / 2; }
    private static int otsu(int[] h, int n) {
        double sum = 0, sb = 0, best = -1; int wb = 0, t = 127; for (int i = 0; i < 256; i++) sum += i * (double) h[i];
        for (int i = 0; i < 256; i++) { wb += h[i]; if (wb == 0) continue; int wf = n - wb; if (wf == 0) break; sb += i * (double) h[i]; double d = sb / wb - (sum - sb) / wf, v = wb * (double) wf * d * d; if (v > best) { best = v; t = i; } }
        return t;
    }
    private static long[] integral(int[] g, int w, int h) { long[] s = new long[(w + 1) * (h + 1)]; for (int y = 0; y < h; y++) { long r = 0; for (int x = 0; x < w; x++) { r += g[y * w + x]; s[(y + 1) * (w + 1) + x + 1] = s[y * (w + 1) + x + 1] + r; } } return s; }
    private static int[] blur(int[] g, int w, int h, int r) {
        long[] s = integral(g, w, h); int[] o = new int[g.length];
        for (int y = 0; y < h; y++) { int y0 = Math.max(0, y - r), y1 = Math.min(h, y + r + 1); for (int x = 0; x < w; x++) { int x0 = Math.max(0, x - r), x1 = Math.min(w, x + r + 1); o[y * w + x] = (int) ((s[y1 * (w + 1) + x1] - s[y0 * (w + 1) + x1] - s[y1 * (w + 1) + x0] + s[y0 * (w + 1) + x0]) / ((y1 - y0) * (x1 - x0))); } }
        return o;
    }
    /** Evens out the light, so that shadows on the paper become white. bw: black text on white; otherwise colours are kept. */
    static void clean(int[] px, int w, int h, boolean bw) {
        int[] g = new int[px.length]; for (int i = 0; i < g.length; i++) { int p = px[i]; g[i] = ((p >> 16 & 255) * 3 + (p >> 8 & 255) * 6 + (p & 255)) / 10; }
        int[] m = blur(g, w, h, Math.max(8, w / 24));
        for (int i = 0; i < px.length; i++) {
            int base = Math.max(40, m[i] + 8);
            if (bw) { int v = g[i] * 255 / base; v = v > 225 ? 255 : v < 130 ? 0 : (v - 130) * 255 / 95; px[i] = 0xFF000000 | v << 16 | v << 8 | v; }
            else { int p = px[i]; px[i] = 0xFF000000 | lift(p >> 16 & 255, base) << 16 | lift(p >> 8 & 255, base) << 8 | lift(p & 255, base); }
        }
    }
    private static int lift(int v, int base) { v = v * 255 / base; return v >= 238 ? 255 : v; }

    static final class Page { byte[] jpeg; int w, h; }
    /** Pages are A4 wide, the height follows the picture; pictures go in as JPEG, without another recompression. */
    static void pdf(List<Page> pages, OutputStream out) throws IOException {
        final long[] n = { 0 }; List<Long> at = new ArrayList<Long>();
        put(out, n, "%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n"); StringBuilder kids = new StringBuilder(); for (int i = 0; i < pages.size(); i++) kids.append(3 + i * 3).append(" 0 R ");
        at.add(n[0]); put(out, n, "1 0 obj\n<</Type/Catalog/Pages 2 0 R>>\nendobj\n"); at.add(n[0]); put(out, n, "2 0 obj\n<</Type/Pages/Kids[" + kids + "]/Count " + pages.size() + ">>\nendobj\n");
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i); int o = 3 + i * 3, ph = Math.round(595f * p.h / p.w); String c = "q 595 0 0 " + ph + " 0 0 cm /I Do Q";
            at.add(n[0]); put(out, n, o + " 0 obj\n<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 " + ph + "]/Resources<</XObject<</I " + (o + 2) + " 0 R>>>>/Contents " + (o + 1) + " 0 R>>\nendobj\n");
            at.add(n[0]); put(out, n, (o + 1) + " 0 obj\n<</Length " + c.length() + ">>\nstream\n" + c + "\nendstream\nendobj\n");
            at.add(n[0]); put(out, n, (o + 2) + " 0 obj\n<</Type/XObject/Subtype/Image/Width " + p.w + "/Height " + p.h + "/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode/Length " + p.jpeg.length + ">>\nstream\n");
            out.write(p.jpeg); n[0] += p.jpeg.length; put(out, n, "\nendstream\nendobj\n");
        }
        long x = n[0]; put(out, n, "xref\n0 " + (at.size() + 1) + "\n0000000000 65535 f \n"); for (long a : at) put(out, n, String.format(Locale.ROOT, "%010d 00000 n \n", a));
        put(out, n, "trailer\n<</Size " + (at.size() + 1) + "/Root 1 0 R>>\nstartxref\n" + x + "\n%%EOF\n");
    }
    private static void put(OutputStream o, long[] n, String s) throws IOException { byte[] b = s.getBytes("ISO-8859-1"); o.write(b); n[0] += b.length; }
}
