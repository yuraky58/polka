package ru.polka.nas;

import android.app.job.*;
import android.content.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** NAS folders kept on the phone. The copy is one-way: files changed on the phone are not sent back. */
public class Offline extends JobService {
    private static final int JOB = 9;
    static final AtomicBoolean running = new AtomicBoolean();
    static volatile boolean stop;
    static volatile String current = ""; static volatile int got;

    private static volatile boolean moved;
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("offline", MODE_PRIVATE); }
    static File root(Context c) {
        File to = new File(c.getFilesDir(), "offline");
        if (!moved) synchronized (Offline.class) { if (!moved) { Mirror.migrate(c.getExternalFilesDir("offline"), to); moved = true; } }
        return to;
    }
    static synchronized JSONArray list(Context c) { try { return new JSONArray(prefs(c).getString("list", "[]")); } catch (JSONException e) { return new JSONArray(); } }
    private static synchronized void set(Context c, String id, JSONObject o) throws JSONException { // o == null removes
        JSONArray a = list(c), b = new JSONArray(); boolean had = false;
        for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.get(i)); else { had = true; if (o != null) b.put(o); }
        if (!had && o != null && o.optBoolean("fresh")) { o.remove("fresh"); b.put(o); }
        prefs(c).edit().putString("list", b.toString()).commit();
    }
    static JSONObject json(Context c) throws JSONException { return new JSONObject().put("list", list(c)).put("running", running.get()).put("name", current).put("got", got); }

    static void add(Context c, String nas, String path) throws JSONException {
        JSONArray a = list(c); for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getString("nas").equals(nas) && a.getJSONObject(i).getString("path").equals(path)) return;
        String id = UUID.randomUUID().toString(); set(c, id, new JSONObject().put("fresh", true).put("id", id).put("nas", nas).put("path", path));
        ((JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE)).schedule(new JobInfo.Builder(JOB, new ComponentName(c, Offline.class)).setPeriodic(6 * 3600 * 1000L).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).build());
    }
    static void remove(Context c, String nas, String path) throws JSONException { // path == null: everything of this NAS
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); if (!o.getString("nas").equals(nas) || (path != null && !o.getString("path").equals(path))) continue;
            set(c, o.getString("id"), null); Mirror.wipe(new File(root(c), o.getString("id"))); new File(root(c), o.getString("id") + ".json").delete(); }
        if (list(c).length() == 0) ((JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE)).cancel(JOB);
    }
    private static boolean has(Context c, String id) { JSONArray a = list(c); for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(id)) return true; return false; }
    /** The local copy of a NAS path, or null when it is not inside an offline folder. */
    static File local(Context c, String nas, String path) {
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); String p = o.optString("path"); if (o.optString("nas").equals(nas) && (path.equals(p) || path.startsWith(p + "/"))) return new File(root(c), o.optString("id") + path.substring(p.length())); }
        return null;
    }
    /** The same shape as a File Station listing, so the page draws it the same way. */
    static JSONObject browse(Context c, String nas, String path) throws JSONException {
        JSONArray out = new JSONArray();
        if (path.length() == 0) { JSONArray a = list(c); for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); if (o.getString("nas").equals(nas)) out.put(item(o.getString("path"), true, 0, o.optLong("last") / 1000)); } return new JSONObject().put("files", out); }
        File d = local(c, nas, path); File[] l = d == null ? null : d.listFiles(); if (l == null) return null;
        for (File f : l) out.put(item(path + "/" + f.getName(), f.isDirectory(), f.length(), f.lastModified() / 1000));
        return new JSONObject().put("files", out);
    }
    private static JSONObject item(String path, boolean dir, long size, long time) throws JSONException { return new JSONObject().put("path", path).put("name", path.substring(path.lastIndexOf('/') + 1)).put("isdir", dir).put("additional", new JSONObject().put("size", size).put("time", new JSONObject().put("mtime", time))); }

    static List<Mirror.Item> listing(Syno s, String path) throws IOException { return NasSide.listing(s, path); }
    static Mirror.Item item(JSONObject o) { return NasSide.item(o); }

    static void inApp(final Context c) { if (running.get()) return; TransferService.start(c); new Thread() { public void run() { sync(c); } }.start(); }
    static boolean sync(final Context c) {
        if (!running.compareAndSet(false, true)) return true;
        stop = false; got = 0; boolean fine = true; Store store = new Store(c); Set<String> seen = new HashSet<String>();
        try {
            while (!stop) { // the list is read again after each folder: one may have been added or taken off meanwhile
                JSONObject o = null; JSONArray a = list(c); for (int i = 0; i < a.length() && o == null; i++) if (!seen.contains(a.optJSONObject(i).optString("id"))) o = a.optJSONObject(i);
                if (o == null) break; final String id = o.getString("id"); seen.add(id); String err = ""; Mirror.Report r = null;
                try {
                    final Syno s = store.syno(o.getString("nas")); try { s.checkHome(); } catch (IOException e) { /* not at home */ }
                    final Syno.Progress pr = new Syno.Progress() { public void at(long d) throws IOException { if (stop) throw new Syno.Halt(); } };
                    r = Mirror.run(new Mirror.Remote() {
                        public List<Mirror.Item> list(String p) throws IOException { if (stop || !has(c, id)) throw new Syno.Halt(); return listing(s, p); }
                        public void get(String p, File t) throws IOException { if (!has(c, id)) throw new Syno.Halt(); OutputStream w = new FileOutputStream(t); try { s.download(p, w, pr); } finally { w.close(); } }
                    }, o.getString("path"), new File(root(c), o.getString("id")), new Mirror.Watch() { public void at(Mirror.Report x, String n) { got++; current = n; Transfers.ping(false); } });
                } catch (Exception e) { if (stop) break; err = Errors.of(e); fine = false; }
                if (!has(c, id)) { Mirror.wipe(new File(root(c), id)); new File(root(c), id + ".json").delete(); continue; } // taken off while it was being copied
                o.put("error", err); if (r != null) o.put("last", System.currentTimeMillis()).put("files", r.files).put("bytes", r.bytes).put("failed", r.failed);
                set(c, id, o);
            }
        } catch (JSONException e) { fine = false; }
        finally { current = ""; running.set(false); Transfers.ping(true); }
        return fine && !stop;
    }
    @Override public boolean onStartJob(final JobParameters p) { if (running.get()) return false; new Thread() { public void run() { boolean ok = sync(Offline.this); jobFinished(p, !ok); } }.start(); return true; }
    @Override public boolean onStopJob(JobParameters p) { stop = true; return true; }
}
