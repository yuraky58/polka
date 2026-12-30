// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.*;
import android.net.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.json.*;

/** Pictures made on the phone: first pages of PDF files, pictures of the phone gallery, turned and cropped copies. */
final class Pics {
    private static final Semaphore one = new Semaphore(1);
    static byte[] jpeg(Bitmap b, int q) { ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o); return o.toByteArray(); }

    /** The whole file has to come for its first page, so over mobile data only small ones are asked for. */
    static File pdf(Context c, Syno s, File dir, String path, String time, long size, final boolean big) throws Exception {
        final long max = big ? 60000000L : Links.metered(c) ? 1500000L : 20000000L; if (size > max) throw new IOException("BIG");
        File f = Thumbs.file(s, dir, "pdf", big ? "b" : "s", time, path); if (f.length() > 0) return f; File skip = new File(f.getPath() + ".no"); if (skip.exists()) throw new IOException("NOT_IMAGE"); one.acquire();
        File t = null; try { if (f.length() > 0) return f; t = File.createTempFile("pdf", null, c.getCacheDir()); OutputStream o = new FileOutputStream(t); try { s.download(path, o, new Syno.Progress() { public void at(long d) throws IOException { if (d > max) throw new IOException("BIG"); } }); } finally { o.close(); }
            dir.mkdirs(); ParcelFileDescriptor d = ParcelFileDescriptor.open(t, ParcelFileDescriptor.MODE_READ_ONLY); PdfRenderer r; try { r = new PdfRenderer(d); } catch (Exception e) { d.close(); skip.createNewFile(); throw new IOException("NOT_IMAGE"); } // damaged or under a password
            Bitmap b; try { PdfRenderer.Page p = r.openPage(0); try { int w = big ? 1400 : 360, h = Math.max(1, Math.min(w * 2, Math.round((float) w * p.getHeight() / Math.max(1, p.getWidth())))); b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); } finally { p.close(); } } finally { r.close(); }
            Thumbs.write(f, new ByteArrayInputStream(jpeg(b, 80))); b.recycle(); return f;
        } finally { one.release(); if (t != null) t.delete(); }
    }

    /** Of the pictures that the NAS has not made: how many were made here, how many were not and why. No names. */
    static volatile int made, failed; static volatile String why = "";
    private static final Semaphore film = new Semaphore(2);
    /** A frame of a video whose picture the NAS does not have, as happens with HEVC. Only the index and the first frames are read, about a megabyte. The result is kept as the picture that was missing. any: over mobile data 0 not at all, 1 only such a small part, 2 whatever it takes. */
    static void frame(Context c, final Syno s, File dir, String space, String key, String id, int any, long size) throws Exception {
        String[] sizes = space == null ? new String[] { "small", "medium", "large" } : new String[] { "sm", "m", "xl" }; File first = Thumbs.file(s, dir, space, "frame", key, id), skip = new File(first.getPath() + ".no2"); if (first.length() == 0) {
            if (skip.exists() && System.currentTimeMillis() - skip.lastModified() < 86400000L) throw new IOException("NOT_IMAGE"); final boolean cell = Links.metered(c); final long most_ = cell && any < 2 ? 4000000L : FILM; if (cell && any < 1) throw new IOException("METERED"); film.acquire(); Feed f = null; MediaMetadataRetriever r = null;
            try { if (first.length() == 0) { Stream.Entry e = new Stream.Entry(); e.api = s; e.size = size; if (space != null) { e.name = space + ".Download"; e.ver = 1; e.params = Syno.photoParams(id, key); } else { e.name = "SYNO.FileStation.Download"; e.ver = 2; e.params = Syno.fileParams(id); }
                final Feed g = f = new Feed(Peek.door(e), 2); dir.mkdirs(); r = new MediaMetadataRetriever(); boolean parts = true; try { g.size(); } catch (FileNotFoundException x) { parts = false; /* no size is told: only whole */ } Bitmap b = null; final boolean[] cut = { false };
                if (parts) try { r.setDataSource(new MediaDataSource() { @Override public int readAt(long at, byte[] to, int off, int len) throws IOException { try { return g.read(at, to, off, len); } catch (IOException x) { cut[0] = true; throw x; } } @Override public long getSize() throws IOException { return g.size(); } @Override public void close() { g.close(); } }); b = first(r); } catch (RuntimeException x) { why = x.getClass().getSimpleName(); }
                if (b == null) { /* Some films keep their index at the very end, and Photos does not always give a file from the middle. A film that is not long comes whole then. */
                    long all = g.known(); g.close(); File t = File.createTempFile("film", null, c.getCacheDir()); MediaMetadataRetriever q = new MediaMetadataRetriever();
                    try { if (all <= most_) { OutputStream o = new FileOutputStream(t); Syno.Progress most = new Syno.Progress() { public void at(long d) throws IOException { if (d > most_) throw new IOException("BIG"); } }; try { if (space == null) s.download(id, o, most); else s.downloadPhoto(space, id, key, o, most); cut[0] = false; } finally { o.close(); } q.setDataSource(t.getPath()); b = first(q); if (b != null) whole++; } else if (cell) throw new IOException("METERED"); else cut[0] = false; }
                    catch (RuntimeException x) { why = x.getClass().getSimpleName(); } catch (IOException x) { if (!"BIG".equals(x.getMessage())) throw x; if (cell) throw new IOException("METERED"); cut[0] = false; why = "BIG"; } finally { t.delete(); try { q.release(); } catch (Exception x) { } } }
                if (b == null && cut[0]) throw new IOException("CLOSED"); // the net, not the film
                if (b == null) { failed++; if (why.length() == 0) why = Say.t("нет кадра"); skip.createNewFile(); skip.setLastModified(System.currentTimeMillis()); throw new IOException("NOT_IMAGE"); }
                Thumbs.write(first, new ByteArrayInputStream(jpeg(b, 82))); b.recycle(); made++; } }
            finally { film.release(); if (r != null) try { r.release(); } catch (Exception x) { } if (f != null) f.close(); } }
        for (String z : sizes) { File t = Thumbs.file(s, dir, space, z, key, id); if (t.length() == 0) Thumbs.write(t, new FileInputStream(first)); }
    }
    private static final long FILM = 80000000L; static volatile int whole;
    /** A second into the film, its very beginning, and then whatever there is: some decoders find no frame at a given moment. */
    private static Bitmap first(MediaMetadataRetriever r) { Bitmap b = still(r, 1000000L); if (b == null) b = still(r, 0); if (b == null) b = r.getFrameAtTime(0, 3); if (b == null) b = r.getFrameAtTime(); if (b == null) try { b = (Bitmap) MediaMetadataRetriever.class.getMethod("getFrameAtIndex", int.class).invoke(r, 0); } catch (Exception e) { } return b; }
    private static Bitmap still(MediaMetadataRetriever r, long at) {
        int w = 0, h = 0; try { w = Integer.parseInt(r.extractMetadata(18)); h = Integer.parseInt(r.extractMetadata(19)); } catch (RuntimeException e) { } // width and height
        if (Math.max(w, h) > 1280) try { double k = 1280.0 / Math.max(w, h); Bitmap b = (Bitmap) MediaMetadataRetriever.class.getMethod("getScaledFrameAtTime", long.class, int.class, int.class, int.class).invoke(r, at, 2, (int) (w * k), (int) (h * k)); if (b != null) return b; } catch (Exception e) { } // API 27
        return r.getFrameAtTime(at, 2);
    }
    static Uri media(long id, boolean video) { return ContentUris.withAppendedId(Uri.parse("content://media/external/" + (video ? "video" : "images") + "/media"), id); }
    /** What the phone gallery has got lately. Times are the wall clock, as in Photos. */
    static JSONArray recent(Context c, int days) throws Exception {
        if (!Backup.allowed(c)) throw new IOException("PERMISSION"); long from = System.currentTimeMillis() - days * 86400000L; JSONArray l = new JSONArray();
        Cursor q = c.getContentResolver().query(Uri.parse("content://media/external/file"), new String[] { "_id", "_display_name", "_size", "date_modified", "datetaken", "media_type" }, "media_type IN (1,3) AND date_modified>? AND relative_path LIKE 'DCIM/%'", new String[] { String.valueOf(from / 1000) }, "date_modified DESC");
        if (q != null) try { while (q.moveToNext() && l.length() < 5000) { long t = q.isNull(4) || q.getLong(4) <= 0 ? q.getLong(3) * 1000 : q.getLong(4); if (t < from) continue; l.put(new JSONArray().put(q.getLong(0)).put(q.getString(1)).put(q.getLong(2)).put(t).put(q.getInt(5) == 3)); } } finally { q.close(); }
        return l;
    }
    /** What the gallery knows of a picture and what the camera wrote into it. */
    static JSONObject about(Context c, long id, boolean video) throws Exception {
        Uri u = media(id, video); JSONObject r = new JSONObject(); String[] want = { "_display_name", "_size", "relative_path", "width", "height", "duration" };
        Cursor q = c.getContentResolver().query(u, want, null, null, null); if (q == null) throw new FileNotFoundException();
        try { if (!q.moveToFirst()) throw new FileNotFoundException(); for (String k : want) { int i = q.getColumnIndex(k); if (i >= 0 && !q.isNull(i)) r.put(k, q.getString(i)); } } finally { q.close(); }
        if (!video) { InputStream i = null; try { i = c.getContentResolver().openInputStream(u); if (i != null) { ExifInterface x = ExifInterface.class.getConstructor(InputStream.class).newInstance(i); /* API 24 */ for (String[] k : new String[][] { { "make", "Make" }, { "model", "Model" }, { "f", "FNumber" }, { "time", "ExposureTime" }, { "iso", "ISOSpeedRatings" }, { "focal", "FocalLength" } }) { String v = x.getAttribute(k[1]); if (v != null && v.trim().length() > 0 && !v.equals("0")) r.put(k[0], v.trim()); } } } catch (Exception e) { /* no such data */ } finally { if (i != null) i.close(); } }
        return r;
    }
    /** A picture of the gallery no larger than px. */
    static byte[] phone(Context c, long id, boolean video, int px) throws Exception {
        Uri u = media(id, video); Bitmap b = null;
        if (video || px <= 512) try { Class<?> z = Class.forName("android.util.Size"); b = (Bitmap) ContentResolver.class.getMethod("loadThumbnail", Uri.class, z, CancellationSignal.class).invoke(c.getContentResolver(), u, z.getConstructor(int.class, int.class).newInstance(px, px), null); } catch (Exception e) { }
        if (b == null) { if (video) throw new FileNotFoundException(); InputStream i = c.getContentResolver().openInputStream(u); if (i == null) throw new FileNotFoundException(); File t = File.createTempFile("phone", null, c.getCacheDir()); try { copy(i, new FileOutputStream(t)); b = read(t, px); } finally { t.delete(); } }
        return jpeg(b, 85);
    }
    static void copy(InputStream i, OutputStream o) throws IOException { try { try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); } finally { o.close(); } } finally { i.close(); } }
    /** Immich has a tiny preview and one for the whole screen. For a tile the second is made smaller here: full ones by the dozen take hundreds of megabytes and the grid stumbles. The large one stays in the cache for the viewer. */
    static File mid(Syno s, File dir, String space, String key, String id) throws IOException {
        File f = Thumbs.file(s, dir, space, "mid", key, id); if (f.length() > 0) return f; File big = Thumbs.get(s, dir, space, "xl", key, id);
        try { Bitmap b = read(big, 640); byte[] j = jpeg(b, 86); Thumbs.write(f, new ByteArrayInputStream(j)); return f; } catch (IOException e) { return big; } catch (OutOfMemoryError e) { return big; }
    }
    /** Decoded, upright, its longer side about max. */
    static Bitmap read(File f, int max) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); if (o.outWidth <= 0) throw new IOException("NOT_IMAGE"); int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2; while ((long) (o.outWidth / s) * (o.outHeight / s) > 26000000L) s *= 2; o.inSampleSize = s; o.inJustDecodeBounds = false;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) throw new IOException("NOT_IMAGE"); int r = 0; if ("image/jpeg".equals(o.outMimeType)) try { int x = new ExifInterface(f.getPath()).getAttributeInt("Orientation", 1); r = x == 6 ? 90 : x == 3 ? 180 : x == 8 ? 270 : 0; } catch (IOException e) { }
        if (r == 0) return b; Matrix m = new Matrix(); m.postRotate(r); Bitmap t = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); if (t != b) b.recycle(); return t;
    }
    private static final String[] TAGS = { "DateTime", "DateTimeOriginal", "DateTimeDigitized", "SubSecTime", "SubSecTimeOriginal", "OffsetTime", "OffsetTimeOriginal", "Make", "Model", "LensModel", "LensMake", "FNumber", "ExposureTime", "ISOSpeedRatings", "PhotographicSensitivity", "FocalLength", "FocalLengthIn35mmFilm", "Flash", "WhiteBalance", "ExposureProgram", "MeteringMode", "ExposureBiasValue", "GPSLatitude", "GPSLatitudeRef", "GPSLongitude", "GPSLongitudeRef", "GPSAltitude", "GPSAltitudeRef", "GPSTimeStamp", "GPSDateStamp", "GPSProcessingMethod" };
    /** Turns by quarters clockwise, then cuts by fractions of the turned picture. The date, the camera and the place go over to the copy. */
    static File edit(File src, int turn, double[] cut, File to) throws IOException {
        try { Bitmap b = read(src, 100000); turn = ((turn % 4) + 4) % 4;
            if (turn > 0) { Matrix m = new Matrix(); m.postRotate(turn * 90); Bitmap t = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); if (t != b) b.recycle(); b = t; }
            int W = b.getWidth(), H = b.getHeight(), x = (int) Math.round(cut[0] * W), y = (int) Math.round(cut[1] * H), w = (int) Math.round(cut[2] * W) - x, h = (int) Math.round(cut[3] * H) - y; x = Math.max(0, Math.min(W - 1, x)); y = Math.max(0, Math.min(H - 1, y)); w = Math.max(1, Math.min(W - x, w)); h = Math.max(1, Math.min(H - y, h));
            if (w < W || h < H) { Bitmap t = Bitmap.createBitmap(b, x, y, w, h); if (t != b) b.recycle(); b = t; }
            to.getParentFile().mkdirs(); OutputStream o = new BufferedOutputStream(new FileOutputStream(to)); try { if (!b.compress(Bitmap.CompressFormat.JPEG, 94, o)) throw new IOException("STORAGE"); } finally { o.close(); } b.recycle();
            try { ExifInterface a = new ExifInterface(src.getPath()), z = new ExifInterface(to.getPath()); boolean any = false; for (String k : TAGS) { String v = a.getAttribute(k); if (v != null) { z.setAttribute(k, v); any = true; } } if (any) { z.setAttribute("Orientation", "1"); z.saveAttributes(); } } catch (IOException e) { /* no such data in the picture */ } catch (RuntimeException e) { }
            return to;
        } catch (OutOfMemoryError e) { throw new IOException("BIG"); }
    }
}
