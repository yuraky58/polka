// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.Locale;

/** Hands this app's own files to other apps through per-URI grants: fetched files, offline copies and the shot that a camera app has to write. */
public class OpenProvider extends ContentProvider {
    static File root(Context c) { return new File(c.getCacheDir(), "open"); }
    static File scans(Context c) { return new File(c.getFilesDir(), "scan"); }
    /** Documents made here that have to reach the NAS. Android never clears this folder by itself. */
    static File out(Context c) { return new File(c.getFilesDir(), "out"); }
    static void sent(Context c, String uri) { if (uri == null || !uri.startsWith("content://ru.polka.nas.open/out/")) return; java.util.List<String> s = Uri.parse(uri).getPathSegments(); if (s.size() > 2) Mirror.wipe(new File(out(c), new File(s.get(1)).getName())); }
    /** Old leftovers go, except what an unfinished transfer still needs. */
    static void sweep(Context c) {
        long now = System.currentTimeMillis(); for (File r : new File[] { root(c), out(c) }) { File[] l = r.listFiles(); if (l != null) for (File d : l) if (now - d.lastModified() > (r.equals(root(c)) ? 1 : 14) * 86400000L && !Transfers.needs("/" + d.getName() + "/")) Mirror.wipe(d); }
        File[] l = scans(c).listFiles(); if (l != null) for (File f : l) if (now - f.lastModified() > 3 * 86400000L) f.delete();
    }
    private static File root(Context c, String kind) { return "open".equals(kind) ? root(c) : "scan".equals(kind) ? scans(c) : "out".equals(kind) ? out(c) : "offline".equals(kind) ? Offline.root(c) : "offold".equals(kind) ? Offline.old(c) : "edit".equals(kind) ? Edits.root(c) : null; }
    static Uri uri(Context c, File f) {
        for (String k : new String[] { "open", "scan", "out", "offline", "offold", "edit" }) {
            if (root(c, k) == null) continue; String r = root(c, k).getPath() + File.separator;
            if (f.getPath().startsWith(r)) return new Uri.Builder().scheme("content").authority("ru.polka.nas.open").appendPath(k).appendEncodedPath(Uri.encode(f.getPath().substring(r.length()), "/")).build();
        }
        throw new IllegalArgumentException();
    }
    static String mime(String name) {
        int i = name.lastIndexOf('.');
        String m = i < 0 ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(i + 1).toLowerCase(Locale.ROOT));
        return m == null ? "application/octet-stream" : m;
    }
    private File file(Uri u) throws FileNotFoundException {
        try {
            String kind = u.getPathSegments().isEmpty() ? "" : u.getPathSegments().get(0); File r = root(getContext(), kind); if (r == null) throw new FileNotFoundException();
            r = r.getCanonicalFile(); File f = new File(r, u.getPath().substring(kind.length() + 1)).getCanonicalFile();
            if (!f.getPath().startsWith(r.getPath() + File.separator) || !f.isFile()) throw new FileNotFoundException();
            return f;
        } catch (FileNotFoundException e) { throw e; } catch (IOException e) { throw new FileNotFoundException(); }
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return mime(u.getLastPathSegment()); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if ("r".equals(mode)) return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
        if ("edit".equals(u.getPathSegments().get(0))) { final Context c = getContext().getApplicationContext(); final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            try { return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.parseMode(mode), h, new ParcelFileDescriptor.OnCloseListener() { public void onClose(IOException e) { h.postDelayed(new Runnable() { public void run() { new Thread() { public void run() { Edits.check(c); } }.start(); } }, 1500); } }); } // saved: the changes go to the NAS
            catch (FileNotFoundException e) { throw e; } catch (IOException e) { throw new FileNotFoundException(); } }
        if (!"scan".equals(u.getPathSegments().get(0))) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.parseMode(mode));
    }
    @Override public Cursor query(Uri u, String[] pr, String s, String[] a, String o) {
        if (pr == null) pr = new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
        MatrixCursor c = new MatrixCursor(pr, 1);
        try {
            File f = file(u); Object[] row = new Object[pr.length];
            for (int i = 0; i < pr.length; i++)
                row[i] = OpenableColumns.DISPLAY_NAME.equals(pr[i]) ? f.getName() : OpenableColumns.SIZE.equals(pr[i]) ? (Object) f.length() : null;
            c.addRow(row);
        } catch (FileNotFoundException e) { }
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
