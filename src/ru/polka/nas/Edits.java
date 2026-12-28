// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** NAS files opened for changes in other apps. The copy lives here until its changes have reached the NAS. */
final class Edits {
    static File root(Context c) { return new File(c.getFilesDir(), "edit"); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("edits", Context.MODE_PRIVATE); }
    private static synchronized JSONObject get(Context c, String id) { try { String s = prefs(c).getString(id, null); return s == null ? null : new JSONObject(s); } catch (JSONException e) { return null; } }
    private static synchronized void put(Context c, String id, JSONObject o) { SharedPreferences.Editor e = prefs(c).edit(); if (o == null) e.remove(id); else e.putString(id, o.toString()); e.commit(); }
    static File file(Context c, String id) { File[] l = new File(root(c), id).listFiles(); return l == null || l.length == 0 ? null : l[0]; }
    static String md5(File f) throws IOException { final File x = f; return Twin.md5(new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(x); } }, f.length(), new Syno.Progress() { public void at(long d) { } }); }
    static long mtime(Syno s, String path) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("path", "[" + JSONObject.quote(path).replace("\\/", "/") + "]"); p.put("additional", "[\"size\",\"time\"]");
        JSONArray a = s.call("SYNO.FileStation.List", 2, "getinfo", p).optJSONArray("files"); JSONObject o = a == null ? null : a.optJSONObject(0); if (o == null || !o.has("isdir")) throw new Syno.ApiError(408, "SYNO.FileStation.List"); return Offline.item(o).mtime;
    }
    /** Fetches the file and remembers what it was like. */
    static File open(Context c, Transfers.T t, Syno.Progress pr) throws IOException {
        String id = UUID.randomUUID().toString(); File d = new File(root(c), id), f = new File(d, Transfers.clean(t.name)); d.mkdirs(); boolean ok = false;
        try {
            long m = mtime(t.api, t.path); OutputStream o = new FileOutputStream(f); try { t.api.download(t.path, o, pr); } finally { o.close(); }
            put(c, id, new JSONObject().put("nas", t.nas).put("path", t.path).put("mtime", m).put("md5", md5(f)).put("lm", f.lastModified()).put("len", f.length()).put("at", System.currentTimeMillis())); ok = true; return f;
        } catch (JSONException e) { throw new IOException(e); } finally { if (!ok) Mirror.wipe(d); }
    }
    // ---- files written by other apps through the system Files app

    static File aside(Context c, String name) { File d = new File(new File(c.getFilesDir(), "edit-tmp"), String.valueOf(System.nanoTime())); d.mkdirs(); return new File(d, Transfers.clean(name)); }
    private static boolean changed(JSONObject o, File f) { return f.lastModified() != o.optLong("lm") || f.length() != o.optLong("len"); }
    private static String entry(Context c, String nas, String path) { for (String id : new ArrayList<String>(prefs(c).getAll().keySet())) { JSONObject o = get(c, id); if (o != null && o.optBoolean("docs") && nas.equals(o.optString("nas")) && path.equals(o.optString("path")) && file(c, id) != null) return id; } return null; }
    /** A version saved here that has not reached the NAS yet, or null. */
    static synchronized File pending(Context c, String nas, String path) {
        String id = entry(c, nas, path); if (id == null) return null; File f = file(c, id); if (!changed(get(c, id), f)) return null;
        for (Transfers.T t : Transfers.copy()) if (id.equals(t.edit) && t.state.equals("cancel")) return null; return f;
    }
    /** Takes a written file over. mtime and md5: what the file on the NAS was like when it was opened. An empty one is dropped: it is far more often a failed save than a wish. */
    static synchronized void commit(Context c, String nas, String path, File f, long mtime, String md5) throws IOException {
        try {
            if (f.length() == 0 || md5.equals(md5(f))) return; String id = entry(c, nas, path); JSONObject o = new JSONObject().put("nas", nas).put("path", path).put("docs", true).put("mtime", mtime).put("md5", md5).put("lm", 0).put("len", -1).put("at", System.currentTimeMillis()); File to;
            if (id == null) { id = UUID.randomUUID().toString(); to = new File(new File(root(c), id), f.getName()); to.getParentFile().mkdirs(); } else { to = file(c, id); JSONObject was = get(c, id); if (changed(was, to)) o = null; } // the version before this one is still waiting: what it was compared with stays
            if (!f.renameTo(to)) throw new IOException("STORAGE"); if (o != null) put(c, id, o);
        } catch (JSONException e) { throw new IOException(e); } finally { Mirror.wipe(f.getParentFile()); }
    }
    /** How many changes of this NAS are still on the phone. */
    static synchronized int waiting(Context c, String nas) { int n = 0; for (String id : new ArrayList<String>(prefs(c).getAll().keySet())) { JSONObject o = get(c, id); File f = file(c, id); if (o != null && f != null && f.length() > 0 && nas.equals(o.optString("nas")) && changed(o, f)) n++; } return n; }

    /** Queues what has changed since the last look and clears away old copies without changes. */
    static synchronized void check(final Context c) {
        File[] left = new File(c.getFilesDir(), "edit-tmp").listFiles(); if (left != null) for (File d : left) if (System.currentTimeMillis() - d.lastModified() > 2 * 86400000L) Mirror.wipe(d);
        for (String id : new ArrayList<String>(prefs(c).getAll().keySet())) try {
            JSONObject o = get(c, id); File f = file(c, id); if (o == null || f == null) { put(c, id, null); continue; }
            boolean still = f.lastModified() == o.optLong("lm") && f.length() == o.optLong("len"); String m = still ? o.optString("md5") : md5(f); if (m == null) continue; // being written right now
            if (m.equals(o.optString("md5"))) { if (System.currentTimeMillis() - Math.max(o.optLong("at"), f.lastModified()) > 3 * 86400000L) { Mirror.wipe(f.getParentFile()); put(c, id, null); } continue; }
            if (f.length() == 0) continue; // editors empty a file before they write it
            Transfers.T last = null; for (Transfers.T t : Transfers.copy()) if (id.equals(t.edit)) last = t;
            if (last != null && Transfers.busy(last)) continue;
            if (last != null && last.state.equals("cancel") && f.lastModified() <= last.ended) continue; // the person has stopped it
            if (last != null && !last.state.equals("ok")) { Transfers.retry(c, last.id); continue; } // the same line in the list, not a new one each time
            Transfers.T t = new Transfers.T(); t.kind = "up"; t.edit = id; t.nas = o.getString("nas"); t.api = new Store(c).syno(t.nas); t.name = f.getName(); String p = o.getString("path"); t.path = p.substring(0, p.lastIndexOf('/')); t.size = f.length(); Transfers.add(c, t);
        } catch (Exception e) { /* not signed in or a broken entry: next time */ }
    }
    /** Sends the changed copy. When the file on the NAS has changed too, ours goes in beside it. */
    static void send(Context c, Transfers.T t, Syno.Progress pr) throws IOException {
        JSONObject o = get(c, t.edit); File f = file(c, t.edit); if (o == null || f == null) throw new FileNotFoundException();
        final File snap = File.createTempFile("edit", null, c.getCacheDir()); // the editor may go on writing
        try {
            long lm = f.lastModified(), len = f.length(); InputStream i = new FileInputStream(f); try { OutputStream w = new FileOutputStream(snap); try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) w.write(b, 0, n); } finally { w.close(); } } finally { i.close(); }
            String path = o.optString("path"), dir = path.substring(0, path.lastIndexOf('/')), name = path.substring(path.lastIndexOf('/') + 1), md5 = md5(snap); long was = o.optLong("mtime"), is; boolean clash;
            try { is = mtime(t.api, path); clash = is != was; if (clash && (t.api.same(path, md5) || t.api.same(path, o.optString("md5")))) clash = false; } catch (Syno.ApiError e) { if (e.code != 408) throw e; clash = false; } // it was deleted there: put it back
            if (clash) { int d = name.lastIndexOf('.'); name = Say.t("{0} (с телефона {1}){2}", (d > 0 ? name.substring(0, d) : name), new java.text.SimpleDateFormat("dd.MM HH-mm", Locale.ROOT).format(new Date()), (d > 0 ? name.substring(d) : "")); t.name = name; }
            t.size = snap.length(); t.clash = clash;
            if (!t.api.upload(dir, name, snap.length(), 0, !clash, new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(snap); } }, pr)) throw new Syno.ApiError(414, "SYNO.FileStation.Upload");
            put(c, t.edit, new JSONObject().put("docs", o.optBoolean("docs")).put("nas", o.getString("nas")).put("path", dir + "/" + name).put("mtime", mtime(t.api, dir + "/" + name)).put("md5", md5).put("lm", lm).put("len", len).put("at", System.currentTimeMillis()));
        } catch (JSONException e) { throw new IOException(e); } finally { snap.delete(); }
    }
}
