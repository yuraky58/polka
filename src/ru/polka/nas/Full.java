// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import java.io.*;
import java.util.*;
import org.json.*;

/** The original of a photo for the viewer. One that is too large for a page to hold comes as a smaller whole and sharp parts of what is looked at. */
final class Full {
    private static final int WHOLE = 4500; private static final long MOST = 150000000L, KEEP = 400000000L;
    private static volatile String want = ""; private static String open = ""; private static BitmapRegionDecoder parts;
    private static File dir(Context c) { return new File(c.getCacheDir(), "full"); }
    private static File file(Context c, String n) throws IOException { if (n == null || !n.matches("[0-9a-f]{40}")) throw new FileNotFoundException(); return new File(dir(c), n); }
    static void stop() { want = ""; }

    static JSONObject get(Context c, String nas, Syno s, JSONObject a) throws Exception {
        String space = a.isNull("space") ? null : a.getString("space"), id = a.getString("id"), key = a.optString("key"); long phone = a.optLong("phone");
        if (phone == 0 && a.optBoolean("auto") && Links.metered(c)) throw new IOException("METERED");
        final String n = Thumbs.hash(nas + "|" + space + "|" + key + "|" + id + "|" + phone); File f = file(c, n); want = n;
        if (f.length() == 0) {
            f.getParentFile().mkdirs(); File t = File.createTempFile("full", null, f.getParentFile());
            try {
                if (phone > 0) { InputStream i = c.getContentResolver().openInputStream(Pics.media(phone, false)); if (i == null) throw new FileNotFoundException(); Pics.copy(i, new FileOutputStream(t)); }
                else { OutputStream o = new FileOutputStream(t); Syno.Progress p = new Syno.Progress() { public void at(long d) throws IOException { if (!n.equals(want)) throw new IOException("STOPPED"); if (d > MOST) throw new IOException("BIG"); } }; try { if (space == null) s.download(id, o, p); else s.downloadPhoto(space, Long.parseLong(id), key, o, p); } finally { o.close(); } }
                if (t.length() == 0) throw new IOException("EMPTY"); if (!t.renameTo(f)) throw new IOException("STORAGE");
            } finally { t.delete(); }
            sweep(f);
        } else f.setLastModified(System.currentTimeMillis());
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); int w = o.outWidth, h = o.outHeight; if (w <= 0 || h <= 0) { f.delete(); throw new IOException("NOT_IMAGE"); }
        int x = exif(f, o.outMimeType); boolean side = x >= 5 && x <= 8, asIs = whole(o); int W = side ? h : w, H = side ? w : h, z = asIs ? 1 : Slice.step(Math.max(w, h), WHOLE / 2 + 1);
        return new JSONObject().put("n", n).put("w", W).put("h", H).put("bw", Math.max(1, W / z)).put("parts", z > 1 && Slice.turn(x) >= 0);
    }
    private static boolean whole(BitmapFactory.Options o) { return Math.max(o.outWidth, o.outHeight) <= WHOLE && String.valueOf(o.outMimeType).matches("image/(jpeg|png|webp|gif)"); }
    private static int exif(File f, String mime) { if ("image/jpeg".equals(mime)) try { return new ExifInterface(f.getPath()).getAttributeInt("Orientation", 1); } catch (IOException e) { } return 1; }

    /** The whole picture: the file itself when the page can show it, otherwise a copy made here. */
    static Object[] whole(Context c, String n) throws IOException {
        File f = file(c, n); BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); if (o.outWidth <= 0) throw new FileNotFoundException();
        if (whole(o)) return new Object[] { o.outMimeType, new FileInputStream(f) };
        try { o.inSampleSize = Slice.step(Math.max(o.outWidth, o.outHeight), WHOLE / 2 + 1); o.inJustDecodeBounds = false; Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) throw new IOException("NOT_IMAGE"); return new Object[] { "image/jpeg", new ByteArrayInputStream(Pics.jpeg(up(b, Slice.turn(exif(f, o.outMimeType))), 93)) }; }
        catch (OutOfMemoryError e) { throw new IOException("BIG"); }
    }
    private static Bitmap up(Bitmap b, int turn) { if (turn <= 0) return b; Matrix m = new Matrix(); m.postRotate(turn); Bitmap t = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); if (t != b) b.recycle(); return t; }
    static synchronized byte[] part(Context c, String n, int x, int y, int w, int h, int out) throws IOException {
        File f = file(c, n); try {
            if (!n.equals(open) || parts == null || parts.isRecycled()) { if (parts != null) parts.recycle(); parts = null; parts = BitmapRegionDecoder.newInstance(f.getPath(), false); open = n; if (parts == null) throw new IOException("NOT_IMAGE"); }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); int turn = Math.max(0, Slice.turn(exif(f, o.outMimeType))); int[] r = Slice.raw(turn, parts.getWidth(), parts.getHeight(), x, y, w, h);
            int z = Slice.step(turn % 180 == 0 ? r[2] - r[0] : r[3] - r[1], out); while ((long) (r[2] - r[0]) / z * ((r[3] - r[1]) / z) > 16000000L) z *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = z; Bitmap b = parts.decodeRegion(new Rect(r[0], r[1], r[2], r[3]), o); if (b == null) throw new IOException("NOT_IMAGE"); b = up(b, turn); byte[] j = Pics.jpeg(b, 93); b.recycle(); return j;
        } catch (OutOfMemoryError e) { throw new IOException("BIG"); }
    }
    /** Originals are large: only the latest stay. */
    private static void sweep(File but) { File[] l = but.getParentFile().listFiles(); if (l == null) return; Arrays.sort(l, new Comparator<File>() { public int compare(File a, File b) { long d = b.lastModified() - a.lastModified(); return d > 0 ? 1 : d < 0 ? -1 : 0; } }); long sum = 0; int k = 0; for (File f : l) { if (f.equals(but)) { sum += f.length(); continue; } if (!f.getName().matches("[0-9a-f]{40}")) { if (System.currentTimeMillis() - f.lastModified() > 3600000L) f.delete(); continue; } sum += f.length(); if (++k > 12 || sum > KEEP) f.delete(); } }
}
