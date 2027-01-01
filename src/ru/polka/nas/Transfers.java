// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Upload and download queue. Lives as long as the process; TransferService keeps the process alive while work remains. */
final class Transfers {
    static final class T {
        int id; /** The address the file was lent under, while uri names our own copy of it. */ String from; String kind, name, path, uri, state = "wait", error = ""; long size, done, mtime; String unit, space, key, dup, note, nas, edit, cgi; JSONObject cam; boolean clash; boolean dir, overwrite; volatile long ended; int batch; volatile boolean pause; String dst, stamp; File work; Slices.At at = new Slices.At();
        volatile boolean cancel; File result; Syno api;
        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("kind", kind).put("space", space).put("name", name).put("path", path)
                .put("size", size).put("done", done).put("state", state).put("error", error).put("edit", edit != null).put("clash", clash);
        }
    }
    static final class Cancelled extends Syno.Halt { }
    static final class Paused extends Syno.Halt { }
    interface Listener { void music(String what); void changed(); void ready(T t); }

    static final List<T> list = new ArrayList<T>();
    static Listener ui;
    private static int next = 1;
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static long lastPing;

    /** Files put in the queue before it ran empty belong together: the notification counts them as one job. */
    private static int batch;
    static synchronized void add(Context c, T t) { load(c); if (active() == 0) batch++; t.batch = batch; t.id = next++; if (t.nas == null) t.nas = new Store(c).currentId(); list.add(t); keepUri(c, t); save(c); run(c.getApplicationContext(), t); }
    /** All running ones, the next in line and the latest finished: thousands of files must not be sent to the UI four times a second. */
    static synchronized JSONObject json() throws JSONException {
        JSONArray a = new JSONArray(); int held = 0, wait = 0, over = 0, n = 0, drop = 0;
        for (T t : list) if (over(t)) drop++;
        drop -= 150;
        for (T t : list) {
            if (t.state.equals("wait")) { n++; if (wait++ < 100) a.put(t.json()); }
            else if (busy(t)) { n++; a.put(t.json()); } else if (t.state.equals("hold")) { held++; if (held <= 100) a.put(t.json()); }
            else if (over++ >= drop || t.state.equals("err")) a.put(t.json());
        }
        return new JSONObject().put("list", a).put("active", n).put("held", held).put("total", list.size());
    }
    static synchronized List<T> copy() { return new ArrayList<T>(list); }
    static synchronized T find(int id) { for (T t : list) if (t.id == id) return t; return null; }
    static synchronized int active() { int n = 0; for (T t : list) if (busy(t)) n++; return n; }
    static synchronized int left(String nas) { int n = 0; for (T t : list) if (nas.equals(t.nas) && t.edit == null && !over(t, t.state)) n++; return n; }
    /** Whether something that is not finished, a failed one included, still needs this file of ours. */
    static synchronized boolean needs(String part) { for (T t : list) if (t.uri != null && t.uri.startsWith("content://ru.polka.nas.open/") && t.uri.contains(part) && !over(t, t.state)) return true; return false; }
    static synchronized int held() { int n = 0; for (T t : list) if (t.state.equals("hold")) n++; return n; }
    private static boolean over(T t) { return !busy(t) && !t.state.equals("hold"); }
    static boolean busy(T t) { return t.state.equals("wait") || t.state.equals("run"); }
    static synchronized long[] totals() {
        long d = 0, s = 0; for (T t : list) if (busy(t) && t.size > 0) { d += t.done; s += t.size; } return new long[] { d, s };
    }
    static synchronized Tally.In batch() {
        Tally.In i = new Tally.In(); for (T t : list) if (t.batch == batch && !t.state.equals("cancel")) {
            boolean up = t.uri != null || t.edit != null, ok = t.state.equals("ok") || t.state.equals("skip"); if (up) i.upAll++; else i.downAll++; if (ok) { if (up) i.up++; else i.down++; }
            if (t.state.equals("err")) { i.bad++; continue; } if (t.size > 0) { i.size += t.size; i.done += ok ? t.size : Math.min(t.done, t.size); }
            if (t.state.equals("run")) { if (i.name.length() == 0) i.name = t.name; if (t.error.equals("again")) i.again = true; }
        } return i;
    }
    static synchronized void cancel(int id) {
        for (T t : list) if ((id < 0 || t.id == id) && !over(t)) { t.cancel = true; if (!t.state.equals("run")) { t.state = "cancel"; t.ended = System.currentTimeMillis(); drop(t); if (app != null) release(app, t); } }
        save(null); ping(true);
    }
    /** A running one stops at the next bytes and keeps what it has; id -1 means all. */
    static synchronized void pause(int id) { for (T t : list) if ((id < 0 || t.id == id) && busy(t) && t.edit == null) { t.pause = true; if (t.state.equals("wait")) t.state = "hold"; } save(null); ping(true); }
    static synchronized void resume(Context c, int id) { for (T t : list) if ((id < 0 || t.id == id) && t.pause) { t.pause = false; if (t.state.equals("hold")) again(c, t); } save(c); }
    private static void again(Context c, T t) { if (active() == 0) batch++; t.batch = batch; t.cancel = t.pause = false; t.state = "wait"; t.error = ""; run(c.getApplicationContext(), t); }
    /** The network is back or the job has come round: what failed for want of it goes again. */
    static synchronized int revive(Context c) { int n = 0; for (T t : list) if (t.state.equals("err") && NET.contains(t.error)) { again(c, t); n++; } return n; }
    /** Signed in again: what stopped for want of a password goes on. */
    static synchronized void signed(Context c, String nas) { load(c); for (T t : list) if (nas.equals(t.nas) && t.state.equals("err") && t.error.startsWith("auth")) { t.api = null; again(c, t); } }
    private static final Set<String> NET = new HashSet<String>(Arrays.asList("net", "timeout", "refused", "host", "busy", "im:off", "im:away"));
    static synchronized void retry(Context c, int id) {
        for (T t : list) if (t.id == id && !busy(t)) { if (active() == 0) batch++; t.batch = batch; t.cancel = t.pause = false; t.state = "wait"; t.error = ""; save(c); run(c.getApplicationContext(), t); return; }
    }
    static synchronized void clear() { for (Iterator<T> i = list.iterator(); i.hasNext(); ) { T t = i.next(); if (over(t)) { if (t.state.equals("err")) { drop(t); t.state = "cancel"; if (app != null) release(app, t); } i.remove(); } } save(null); ping(true); }

    static void ping(boolean now) {
        long t = SystemClock.elapsedRealtime();
        if (!now && t - lastPing < 250) return;
        lastPing = t;
        main.post(new Runnable() { public void run() { if (ui != null) ui.changed(); } });
    }

    private static void run(final Context c, final T t) {
        TransferService.start(c);
        ping(true);
        pool.execute(new Runnable() { public void run() {
            synchronized (Transfers.class) { if (!t.state.equals("wait")) return; t.state = "run"; t.cancel = false; }
            String end;
            try {
                if (t.api == null) t.api = new Store(c).syno(t.nas); long was = 0;
                for (int i = 0; ; i++) try {
                    if (t.edit != null) { Edits.send(c, t, progress(t)); end = "ok"; } else if (t.uri != null) end = up(c, t) ? "ok" : "skip"; else { down(c, t); end = "ok"; }
                    break;
                } catch (IOException e) { // a dropped connection is retried by itself, other faults are not
                    String k = Errors.of(e);
                    if (t.done > was + (4 << 20)) { was = t.done; i = 0; } // it does move, so the patience starts anew
                    if (t.cancel || t.pause || e instanceof Syno.Halt || i == 3 || !(k.equals("net") || k.equals("timeout") || k.equals("refused") || k.equals("host") || k.equals("busy") || k.equals("im:off"))) throw e;
                    t.error = "again"; ping(true);
                    for (int w = 0; w < new int[] { 3, 10, 30 }[i] * 5 && !t.cancel && !t.pause; w++) Thread.sleep(200);
                    t.error = ""; if (t.pause) throw new Paused();
                }
            } catch (Exception e) {
                end = t.cancel ? "cancel" : e instanceof Paused ? "hold" : "err"; if (end.equals("err")) t.error = Errors.of(e);
            }
            synchronized (Transfers.class) { if (end.equals("cancel")) drop(t); if (over(t, end)) release(c, t); if (end.equals("ok")) OpenProvider.sent(c, t.uri); if (end.equals("hold") && !t.pause) { again(c, t); return; } t.state = end; save(c); t.ended = System.currentTimeMillis(); if (end.equals("ok") && t.size > 0) t.done = t.size; }
            ping(true);
            if (end.equals("ok")) main.post(new Runnable() { public void run() { if (ui != null) ui.ready(t); } });
        } });
    }

    private static Syno.Progress progress(final T t) {
        return new Syno.Progress() { long was = -1; public void at(long d) throws IOException { if (t.cancel) throw new Cancelled(); if (t.pause) throw new Paused(); if (was >= 0 && d > was) Throttle.take(d - was, t.api != null && t.api.atHome()); was = d; t.done = d; ping(false); } };
    }

    private static boolean up(final Context c, final T t) throws IOException {
        final Uri u = Uri.parse(t.uri);
        Syno.Source src = source(c, u);
        if (t.size >= 0) try { return put(c, t, src); }
            catch (Syno.SizeError e) { /* provider lied about the size: measure it below */ }
        final File tmp = spool(c, src, progress(t));
        try {
            t.size = tmp.length();
            return put(c, t, new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(tmp); } });
        } finally { tmp.delete(); }
    }
    private static Syno.Source source(final Context c, final Uri u) {
        return new Syno.Source() { public InputStream open() throws IOException {
            try {
                InputStream i = null; // without this Android removes the place where the picture was taken
                if ("media".equals(u.getAuthority()) && u.getPath().startsWith("/external/") && c.checkSelfPermission("android.permission.ACCESS_MEDIA_LOCATION") == 0) try { i = c.getContentResolver().openInputStream(u.buildUpon().appendQueryParameter("requireOriginal", "1").build()); } catch (RuntimeException e) { } catch (IOException e) { }
                if (i == null) i = c.getContentResolver().openInputStream(u);
                if (i == null) throw new FileNotFoundException();
                return i;
            } catch (SecurityException e) { throw new FileNotFoundException(e.getMessage()); }
        } };
    }
    private static boolean put(final Context c, T t, Syno.Source src) throws IOException {
        if (t.space == null && t.size >= Slices.MIN) {
            SharedPreferences p = prefs(c); if (!Slices.known.containsKey(t.nas) && p.contains("pieces:" + t.nas)) Slices.known.put(t.nas, p.getBoolean("pieces:" + t.nas, false));
            if (Slices.can(t.api, t.nas, t.path)) try { p.edit().putBoolean("pieces:" + t.nas, true).apply(); t.at.saved = new Runnable() { public void run() { save(c); } }; return Slices.send(t.api, t.at, t.path, t.name, t.size, t.mtime, t.overwrite, src, progress(t)); } catch (Slices.Unfit e) { /* the usual way, from the start */ }
        }
        if (t.space != null) return t.api.uploadPhoto(t.space, t.name, t.size, t.mtime, t.dup, src, progress(t));
        return t.api.upload(t.path, t.name, t.size, t.mtime, t.overwrite, src, progress(t));
    }
    private static void get(final T t, final Syno.Target to) throws IOException {
        if (t.cgi != null || t.note != null || t.cam != null || t.dir) { OutputStream o = to.open(false); try { if (t.cam != null) Cams.save(t.api, t.cam, o, progress(t)); else if ("rr:config".equals(t.cgi)) o.write(Rr.config(t.api).getBytes("UTF-8")); else if (t.cgi != null) t.api.arcFile(t.cgi, o, progress(t)); else if (t.note != null) t.api.noteFile(t.note, t.key, o, progress(t)); else t.api.download(t.path, o, progress(t)); } finally { o.close(); } return; }
        if (t.space != null) t.api.resume(t.space + ".Download", 1, Syno.photoParams(t.unit, t.key), to, t.size, progress(t)); else t.api.resume("SYNO.FileStation.Download", 2, Syno.fileParams(t.path), to, t.size, progress(t));
    }
    /** Copies the source to a temporary file to learn its real length. */
    static File spool(Context c, Syno.Source src, Syno.Progress pr) throws IOException {
        File f = File.createTempFile("upload", null, c.getCacheDir()); boolean ok = false;
        try {
            OutputStream o = new FileOutputStream(f);
            try { InputStream i = src.open(); try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) { pr.at(0); o.write(b, 0, n); } } finally { i.close(); } } finally { o.close(); }
            ok = true; return f;
        } finally { if (!ok) f.delete(); }
    }

    static String clean(String n) {
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        return n.equals(".") || n.equals("..") || n.length() == 0 ? "_" : n;
    }

    private static void down(Context c, T t) throws IOException {
        String name = clean(t.name) + (t.dir ? ".zip" : "");
        if (t.kind.equals("edit")) { t.result = Edits.open(c, t, progress(t)); return; }
        if (!t.kind.equals("down")) { // open or share: a private copy
            if (t.work == null || !t.work.getParentFile().isDirectory()) { File d = new File(OpenProvider.root(c), String.valueOf(System.nanoTime())); d.mkdirs(); t.work = new File(d, name); t.stamp = null; }
            final File f = t.work; get(t, new Held(t) { public long have() { return f.length(); } public OutputStream open(boolean on) throws IOException { return new FileOutputStream(f, on); } });
            t.result = f; t.work = null; return;
        }
        final ContentResolver r = c.getContentResolver();
        if (t.dst != null) try { ParcelFileDescriptor d = r.openFileDescriptor(Uri.parse(t.dst), "r"); d.close(); } catch (Exception e) { t.dst = null; } // the system has cleared it away
        if (t.dst == null) {
            ContentValues v = new ContentValues();
            v.put("_display_name", name); v.put("mime_type", OpenProvider.mime(name)); v.put("relative_path", "Download/Polka"); v.put("is_pending", 1);
            Uri n = r.insert(Uri.parse("content://media/external/downloads"), v); if (n == null) throw new IOException("STORAGE"); t.dst = n.toString(); t.stamp = null; save(c);
        }
        final Uri u = Uri.parse(t.dst);
        get(t, new Held(t) {
            public long have() throws IOException { ParcelFileDescriptor d = r.openFileDescriptor(u, "r"); try { return Math.max(0, d.getStatSize()); } finally { d.close(); } }
            public OutputStream open(boolean on) throws IOException { OutputStream o = r.openOutputStream(u, on ? "wa" : "wt"); if (o == null) throw new IOException("STORAGE"); return o; }
        });
        ContentValues e = new ContentValues(); e.put("is_pending", 0); r.update(u, e, null, null); t.dst = null;
    }
    private abstract static class Held implements Syno.Target { final T t; Held(T t) { this.t = t; } public String stamp() { return t.stamp; } public void stamp(String s) { t.stamp = s; save(null); } }

    // ---- the queue outlives the process

    private static Context app; private static boolean loaded, due; private static Handler disk;
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("transfers", Context.MODE_PRIVATE); }
    private static boolean over(T t, String s) { return s.equals("ok") || s.equals("skip") || s.equals("cancel"); }
    private static File file(Context c) { return new File(c.getFilesDir(), "queue.json"); }
    /** What has been fetched so far goes together with a transfer that is given up. */
    private static void drop(final T t) {
        final String u = t.dst; final File w = t.work; t.dst = t.stamp = null; t.work = null; t.at.tmp = null; t.at.part = null; t.at.off = 0; t.done = 0; if (app == null || u == null && w == null) return;
        new Thread() { public void run() { if (u != null) try { app.getContentResolver().delete(Uri.parse(u), null, null); } catch (RuntimeException e) { } if (w != null) { w.delete(); w.getParentFile().delete(); } } }.start();
    }
    private static File kept(Context c) { return new File(c.getFilesDir(), "outbox"); }
    private static final ExecutorService keeper = Executors.newSingleThreadExecutor();
    /** Files chosen in the system picker stay readable after a restart of the app. Other apps lend a file only as long as Polka runs, so Polka makes a copy of its own while the upload goes on. */
    private static void keepUri(final Context a, final T t) {
        final Context c = a.getApplicationContext(); if (t.uri == null || t.edit != null || t.from != null || lasts(c, t.uri)) return; final String u = t.uri;
        keeper.execute(new Runnable() { public void run() {
            final Keep.Stop done = new Keep.Stop() { public boolean now() { return over(t, t.state) || t.cancel || !u.equals(t.uri); } }; if (done.now()) return; File f; try { f = Keep.copy(kept(c), source(c, Uri.parse(u)), t.size, done); } catch (IOException e) { return; } catch (RuntimeException e) { return; }
            if (f == null) return; synchronized (Transfers.class) { if (done.now() || !list.contains(t)) f.delete(); else { t.from = u; t.uri = Uri.fromFile(f).toString(); save(c); } }
        } });
    }
    /** Whether the file can still be read after a restart. */
    private static boolean lasts(Context c, String u) {
        if (!u.startsWith("content://") || u.startsWith("content://ru.polka.nas.open/")) return true;
        if (u.startsWith("content://media/external")) { boolean v = u.contains("/video/"); return (v || u.contains("/images/")) && c.checkSelfPermission(Build.VERSION.SDK_INT < 33 ? "android.permission.READ_EXTERNAL_STORAGE" : v ? "android.permission.READ_MEDIA_VIDEO" : "android.permission.READ_MEDIA_IMAGES") == 0; }
        try { c.getContentResolver().takePersistableUriPermission(Uri.parse(u), 1); return true; } catch (RuntimeException e) { } return tree(c, u) != null;
    }
    /** A folder chosen as a whole that this file lies in. */
    private static UriPermission tree(Context c, String u) { if (u.contains("/tree/")) for (UriPermission p : c.getContentResolver().getPersistedUriPermissions()) if (p.isReadPermission() && u.startsWith(p.getUri() + "/")) return p; return null; }
    private static void release(Context c, T t) {
        if (t.from != null) { new File(String.valueOf(Uri.parse(t.uri).getPath())).delete(); t.uri = t.from; t.from = null; return; } if (t.uri == null || !t.uri.startsWith("content://") || t.uri.startsWith("content://media/external")) return;
        UriPermission p = tree(c, t.uri); String u = p == null ? t.uri : p.getUri().toString(); if (p != null && p.isWritePermission()) return; // a folder kept in step
        for (T o : list) if (o != t && o.uri != null && (p == null ? u.equals(o.uri) : o.uri.startsWith(u + "/")) && !over(o, o.state)) return; try { c.getContentResolver().releasePersistableUriPermission(Uri.parse(u), 1); } catch (RuntimeException e) { }
    }
    /** The person has pointed at a file again that could not be read any more. True if one was waiting for it. */
    static synchronized boolean found(Context c, String uri, String name, long size, long mtime) {
        List<T> l = new ArrayList<T>(); for (T t : list) if (t.uri != null && t.state.equals("err") && t.error.equals("gone")) l.add(t); int n = l.size(); String[] a = new String[n]; long[] s = new long[n], m = new long[n]; for (int i = 0; i < n; i++) { a[i] = l.get(i).name; s[i] = l.get(i).size; m[i] = l.get(i).mtime; }
        int i = Keep.match(a, s, m, name, size, mtime); if (i < 0) return false; T t = l.get(i); if (t.from != null) release(c, t); if (t.size < 0 || t.mtime > 0 && mtime > 0 && t.mtime / 1000 != mtime / 1000) { drop(t); t.size = size; t.mtime = mtime; } t.uri = uri; again(c, t); keepUri(c, t); save(c); return true;
    }
    /** Writes the list down a second later, once for many changes. */
    static synchronized void save(Context c) {
        if (c != null) app = c.getApplicationContext(); if (app == null || due) return; due = true; if (disk == null) { HandlerThread h = new HandlerThread("queue"); h.start(); disk = new Handler(h.getLooper()); }
        disk.postDelayed(new Runnable() { public void run() {
            String s; int left = 0; synchronized (Transfers.class) { due = false; JSONArray a = new JSONArray(); for (T t : list) if (keeps(t)) try { a.put(pack(t)); if (busy(t) || t.state.equals("err") && NET.contains(t.error)) left++; } catch (JSONException e) { } s = a.length() == 0 ? null : a.toString(); }
            File f = file(app), n = new File(f.getPath() + ".new"); if (s == null) { f.delete(); Later.plan(app, false); return; }
            try { FileOutputStream o = new FileOutputStream(n); try { o.write(s.getBytes("UTF-8")); o.getFD().sync(); } finally { o.close(); } n.renameTo(f); } catch (IOException e) { n.delete(); } Later.plan(app, left > 0);
        } }, 1000);
    }
    private static boolean keeps(T t) { return (t.kind.equals("up") || t.kind.equals("down")) && t.edit == null && t.note == null && t.cgi == null && t.cam == null && t.nas != null && (!over(t) || t.state.equals("err")); }
    static JSONObject pack(T t) throws JSONException { return new JSONObject().put("kind", t.kind).put("name", t.name).put("path", t.path).put("uri", t.uri).put("from", t.from).put("size", t.size).put("done", t.done).put("mtime", t.mtime).put("unit", t.unit).put("space", t.space).put("key", t.key).put("dup", t.dup).put("nas", t.nas).put("dir", t.dir).put("over", t.overwrite).put("state", t.state.equals("run") ? "wait" : t.state).put("error", t.error).put("dst", t.dst).put("stamp", t.stamp).put("tmp", t.at.tmp).put("part", t.at.part).put("off", t.at.off); }
    static T unpack(JSONObject o) throws JSONException {
        T t = new T(); t.kind = o.getString("kind"); t.name = o.getString("name"); t.path = o.optString("path"); t.uri = o.optString("uri", null); t.from = o.optString("from", null); t.size = o.getLong("size"); t.done = o.optLong("done"); t.mtime = o.optLong("mtime"); t.unit = o.optString("unit"); t.space = o.optString("space", null); t.key = o.optString("key", null); t.dup = o.optString("dup", null); t.nas = o.getString("nas"); t.dir = o.optBoolean("dir"); t.overwrite = o.optBoolean("over"); t.state = o.getString("state"); t.error = o.optString("error"); t.pause = t.state.equals("hold"); t.dst = o.optString("dst", null); t.stamp = o.optString("stamp", null); t.at.tmp = o.optString("tmp", null); t.at.part = o.optString("part", null); t.at.off = o.optLong("off"); return t;
    }
    /** After a restart of the app: puts the list back and goes on. */
    static synchronized void load(Context c) {
        if (loaded) return; loaded = true; app = c.getApplicationContext(); SharedPreferences p = prefs(c); Throttle.perSecond = p.getLong("limit", 0); Throttle.awayOnly = p.getBoolean("away", true); File f = file(app); if (!f.exists()) return;
        try { byte[] b = new byte[(int) f.length()]; DataInputStream i = new DataInputStream(new FileInputStream(f)); try { i.readFully(b); } finally { i.close(); }
            JSONArray a = new JSONArray(new String(b, "UTF-8")); batch++; List<T> go = new ArrayList<T>(); for (int k = 0; k < a.length(); k++) try { T t = unpack(a.getJSONObject(k)); t.id = next++; t.batch = batch; list.add(t); if (t.state.equals("wait")) go.add(t); } catch (JSONException e) { } Set<String> used = new HashSet<String>(); for (T t : list) if (t.from != null) used.add(new File(t.uri).getName()); Keep.sweep(kept(app), used); for (T t : list) if (t.uri != null && t.from == null && !over(t)) keepUri(app, t); for (T t : go) run(app, t);
        } catch (Exception e) { f.delete(); }
    }
    static JSONObject limit(Context c, JSONObject a) throws JSONException { if (a.has("kb")) { Throttle.perSecond = Math.max(0, a.getLong("kb")) * 1024; Throttle.awayOnly = a.optBoolean("away", true); prefs(c).edit().putLong("limit", Throttle.perSecond).putBoolean("away", Throttle.awayOnly).apply(); } String id = new Store(c).currentId(); Boolean k = id == null ? null : Slices.known.get(id); if (k == null && id != null && prefs(c).contains("pieces:" + id)) k = true;
        return new JSONObject().put("pieces", k).put("kb", Throttle.perSecond / 1024).put("away", Throttle.awayOnly); }

    /** If the system has ended the app with work left, this job comes when there is a network and carries on. */
    public static final class Later extends android.app.job.JobService {
        private static final int JOB = 12; private static boolean planned; private volatile boolean over;
        static synchronized void plan(Context c, boolean on) { android.app.job.JobScheduler js = (android.app.job.JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE); if (!on) { if (planned || active() == 0) js.cancel(JOB); planned = false; return; } if (planned) return; planned = true;
            js.schedule(new android.app.job.JobInfo.Builder(JOB, new ComponentName(c, Later.class)).setMinimumLatency(10 * 60000L).setPersisted(true).setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY).build()); }
        @Override public boolean onStartJob(final android.app.job.JobParameters p) {
            synchronized (Later.class) { planned = true; } over = false; load(this); revive(this); if (active() == 0) { synchronized (Later.class) { planned = false; } save(this); return false; } // planned stays set while this runs: a new plan under the same number would stop it
            new Thread() { public void run() { while (!over && active() > 0) try { Thread.sleep(2000); } catch (InterruptedException e) { break; } if (!over) { jobFinished(p, false); synchronized (Later.class) { planned = false; } save(Later.this); } } }.start(); return true;
        }
        @Override public boolean onStopJob(android.app.job.JobParameters p) { over = true; synchronized (Later.class) { planned = true; } return true; }
    }
}
