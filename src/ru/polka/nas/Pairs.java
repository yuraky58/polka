package ru.polka.nas;

import android.app.job.*;
import android.content.*;
import android.net.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** Phone folders tied to NAS folders: sent there, or kept alike both ways. */
public class Pairs extends JobService {
    private static final int JOB = 11; static final AtomicBoolean running = new AtomicBoolean(); static volatile boolean stop; static volatile String current = "";
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("pairs", MODE_PRIVATE); }
    static synchronized JSONArray list(Context c) { try { return new JSONArray(prefs(c).getString("list", "[]")); } catch (JSONException e) { return new JSONArray(); } }
    static JSONObject json(Context c) throws JSONException { return new JSONObject().put("list", list(c)).put("running", running.get()).put("name", current); }
    static JSONObject find(Context c, String id) { JSONArray a = list(c); for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(id)) return a.optJSONObject(i); return null; }
    /** fresh: a new one; otherwise the pair is changed only while it still exists. */
    static synchronized void put(Context c, JSONObject o, boolean fresh) { JSONArray a = list(c), b = new JSONArray(); boolean had = false; for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(o.optString("id"))) { b.put(o); had = true; } else b.put(a.optJSONObject(i)); if (!had && fresh) b.put(o); prefs(c).edit().putString("list", b.toString()).commit(); schedule(c); }
    static synchronized void remove(Context c, String id) {
        JSONArray a = list(c), b = new JSONArray(); String tree = null; for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(id)) tree = a.optJSONObject(i).optString("tree"); else b.put(a.optJSONObject(i)); prefs(c).edit().putString("list", b.toString()).commit(); index(c, id).delete();
        if (tree != null) { boolean used = false; for (int i = 0; i < b.length(); i++) if (b.optJSONObject(i).optString("tree").equals(tree)) used = true; if (!used) try { c.getContentResolver().releasePersistableUriPermission(Uri.parse(tree), 3); } catch (RuntimeException e) { } } schedule(c);
    }
    static void forget(Context c, String nas) { JSONArray a = list(c); for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("nas").equals(nas)) remove(c, a.optJSONObject(i).optString("id")); }
    private static volatile boolean moved;
    static File index(Context c, String id) { return new File(new File(c.getFilesDir(), "pairs"), id + ".json"); }
    static File safe(Context c) {
        File to = new File(c.getFilesDir(), "removed");
        if (!moved) synchronized (Pairs.class) { if (!moved) { Mirror.migrate(c.getExternalFilesDir("removed"), to); moved = true; } }
        return to;
    }
    static void schedule(Context c) { JobScheduler js = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE); JSONArray a = list(c); boolean any = false, wifi = true; for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optBoolean("on", true)) { any = true; if (!a.optJSONObject(i).optBoolean("wifi", true)) wifi = false; } if (!any) js.cancel(JOB); else js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, Pairs.class)).setPeriodic(3600 * 1000L).setPersisted(true).setRequiredNetworkType(wifi ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY).build()); }
    static void inApp(final Context c, final String only, final boolean sure) { if (running.get()) return; TransferService.start(c); new Thread() { public void run() { sync(c, only, sure); } }.start(); }

    /** only: one pair started by hand; null: all whose conditions are met. */
    static boolean sync(final Context c, String only, boolean sure) {
        if (!running.compareAndSet(false, true)) return true; stop = false; boolean fine = true; Store store = new Store(c); Transfers.ping(true);
        try { JSONArray a = list(c); for (int i = 0; i < a.length() && !stop; i++) { final String id = a.optJSONObject(i).optString("id"); JSONObject o = find(c, id); if (o == null || only != null && !only.equals(id) || only == null && !o.optBoolean("on", true)) continue;
            if (only == null && (o.optString("error").startsWith("many") || o.optBoolean("wifi", true) && ((ConnectivityManager) c.getSystemService(CONNECTIVITY_SERVICE)).isActiveNetworkMetered())) continue; // it waits for the person to decide
            String err = ""; Pair.Report r = null; Date now = new Date(); String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now); boolean both = o.optString("mode").equals("both");
            try { Syno s = store.syno(o.optString("nas")); try { s.checkHome(); } catch (IOException e) { }
                Syno.Progress pr = new Syno.Progress() { long t; public void at(long d) throws IOException { long n = android.os.SystemClock.elapsedRealtime(); if (stop || n - t > 700 && find(c, id) == null) throw new Syno.Halt(); if (n - t > 700) t = n; } }; NasSide n = new NasSide(s, o.optString("path"), day, pr);
                r = Pair.run(new SafSide(c, Uri.parse(o.optString("tree")), new File(safe(c), day), pr), n, index(c, id), both, sure && only != null, new SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.ROOT).format(now), new Pair.Watch() { public void at(Pair.Report x, String k) throws IOException { if (stop) throw new Syno.Halt(); current = k; Transfers.ping(false); } });
                if (both) n.tidy(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(now.getTime() - 31 * 86400000L)));
            } catch (Exception e) { if (stop || find(c, id) == null) continue; err = "FOLDER".equals(e.getMessage()) ? "folder" : Errors.of(e); fine = false; }
            o = find(c, id); if (o == null) { index(c, id).delete(); continue; } try { o.put("error", err); if (r != null) o.put("last", now.getTime()).put("up", r.up).put("down", r.down).put("gone", r.gonePhone + r.goneNas).put("clash", r.clash).put("failed", r.failed).put("why", r.why).put("sent", o.optInt("sent") + r.up); } catch (JSONException e) { } put(c, o, false); }
            old(safe(c), System.currentTimeMillis() - 31 * 86400000L);
        } finally { current = ""; running.set(false); Transfers.ping(true); } return fine && !stop;
    }
    private static void old(File dir, long before) { File[] l = dir.listFiles(); if (l != null) for (File f : l) try { if (f.getName().matches("\\d{4}-\\d\\d-\\d\\d") && new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(f.getName()).getTime() < before) Mirror.wipe(f); } catch (java.text.ParseException e) { } }
    @Override public boolean onStartJob(final JobParameters p) { if (running.get()) return false; new Thread() { public void run() { boolean ok = sync(Pairs.this, null, false); jobFinished(p, !ok); } }.start(); return true; }
    @Override public boolean onStopJob(JobParameters p) { stop = true; return true; }
}
