// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.app.job.*;
import android.content.*;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** Looks at every saved NAS from time to time and raises a notification. Android allows this no more often than every 15 minutes. */
public class WatchJob extends JobService {
    private static final int JOB = 8;
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("watch", Context.MODE_PRIVATE); }
    static JSONObject json(Context c) throws JSONException {
        SharedPreferences p = prefs(c);
        return new JSONObject().put("on", p.getBoolean("on", false)).put("gone", p.getBoolean("gone", false)).put("copies", p.getBoolean("copies", true)).put("logins", p.getBoolean("logins", true)).put("arc", p.getBoolean("arc", true)).put("docker", p.getBoolean("docker", false)).put("pkgs", p.getBoolean("pkgs", true)).put("hist", p.getBoolean("hist", false)).put("cams", p.getBoolean("cams", false)).put("camsOften", p.getBoolean("camsOften", false)).put("dsm", p.getBoolean("dsm", true)).put("often", p.getBoolean("often", false)).put("last", p.getLong("last", 0)).put("allowed", android.os.Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0);
    }
    static void configure(Context c, JSONObject a) {
        SharedPreferences p = prefs(c); SharedPreferences.Editor e = p.edit(); boolean was = p.getBoolean("on", false); for (String k : new String[] { "on", "gone", "copies", "logins", "arc", "docker", "pkgs", "hist", "cams", "camsOften", "dsm", "often" }) if (a.has(k)) e.putBoolean(k, a.optBoolean(k));
        if (was && a.has("on") && !a.optBoolean("on")) for (String k : p.getAll().keySet()) if (k.startsWith("seen:") || k.startsWith("miss:") || k.startsWith("log:") || k.startsWith("camat:") || k.startsWith("note:at:")) e.remove(k);
        if (a.has("dsm")) for (String k : p.getAll().keySet()) if (k.startsWith("note:at:")) e.remove(k);
        if (a.has("cams")) for (String k : p.getAll().keySet()) if (k.startsWith("camat:")) e.remove(k); // counting starts anew
        e.commit(); schedule(c); Watcher.keep(c);
    }
    /** The check runs for notifications, for the widget, or for both. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE);
        if (prefs(c).getBoolean("on", false) || prefs(c).getBoolean("hist", false) || StatusWidget.any(c)) js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, WatchJob.class)).setPeriodic(15 * 60000L).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()); else js.cancel(JOB);
    }
    /** One look soon, asked for from the widget. */
    static void soon(Context c, long ms) {
        JobInfo.Builder b = new JobInfo.Builder(14, new ComponentName(c, WatchJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY); if (ms > 0) b.setMinimumLatency(ms); else try { JobInfo.Builder.class.getMethod("setExpedited", boolean.class).invoke(b, true); } catch (Exception e) { /* before Android 12 */ }
        JobScheduler js = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE); if (js.schedule(b.build()) != JobScheduler.RESULT_SUCCESS) js.schedule(new JobInfo.Builder(14, new ComponentName(c, WatchJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(ms).build());
    }
    @Override public boolean onStartJob(final JobParameters p) {
        new Thread() { public void run() { try { if (p.getJobId() == Fresh.JOB) { Fresh.job(WatchJob.this); return; } look(WatchJob.this); Herald.sweep(WatchJob.this); Motion.sweep(WatchJob.this); } finally { StatusWidget.settled(WatchJob.this); jobFinished(p, false); } } }.start(); return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return false; }

    /** Returns how many new troubles were announced. */
    static int look(Context c) { return look(c, false); }
    /** What could not be asked during the look a person has asked for. */
    private static final Set<String> SILENT = new LinkedHashSet<String>(); private static boolean now_;
    static synchronized JSONObject now(Context c) throws JSONException { SILENT.clear(); now_ = true; try { int n = look(c, true); return new JSONObject().put("found", n).put("silent", new JSONArray(SILENT)); } finally { now_ = false; } }
    /** A new loader that a person has found on its page: into the list, once, so that the background does not say it again. */
    static synchronized void told(Context c, String id, Map<String, String> news) {
        SharedPreferences p = prefs(c); Set<String> was = p.getStringSet("seen:" + id, new HashSet<String>()), all = new HashSet<String>(was); List<String> fresh = new ArrayList<String>();
        for (Map.Entry<String, String> e : news.entrySet()) if (all.add(e.getKey())) fresh.add(e.getValue());
        if (fresh.isEmpty()) return; p.edit().putStringSet("seen:" + id, all).apply(); Said.add(Said.file(c.getFilesDir(), id), fresh, "nas", System.currentTimeMillis());
    }
    /** hand: a person waits for the answer, so nothing is put off till its hour. */
    private static synchronized int look(Context c, boolean hand) {
        SharedPreferences p = prefs(c); Store store = new Store(c); JSONArray l = store.list(); int n = 0;
        for (int i = 0; i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i); if (!o.has("pass")) continue; String id = o.optString("id"), name = o.optString("name").length() > 0 ? o.optString("name") : o.optString("model", "NAS");
            Set<String> before = p.getStringSet("seen:" + id, new HashSet<String>()); Map<String, String> now;
            try {
                Syno s = store.syno(id); try { s.checkHome(); } catch (IOException e) { /* not at home */ }
                JSONObject st = s.call("SYNO.Storage.CGI.Storage", 1, "load_info", new HashMap<String, String>()); StatusWidget.report(c, id, st); now = Health.of(st, 55);
                final boolean say = p.getBoolean("on", false) && p.getBoolean("copies", true); if (say || StatusWidget.any(c)) try { if (s.has("SYNO.Backup.Task")) { Map<String, String> q = new HashMap<String, String>(); q.put("additional", "[\"last_bkp_time\",\"next_bkp_time\",\"last_bkp_result\",\"is_modified\",\"last_bkp_progress\"]"); long t = System.currentTimeMillis(); t += TimeZone.getDefault().getOffset(t); JSONObject r = s.call("SYNO.Backup.Task", 1, "list", q); StatusWidget.copies(c, id, Copies.line(r, t)); if (say) now.putAll(Copies.of(r, t)); } }
                    catch (IOException e) { if (say) for (String b : before) if (b.startsWith("copy:")) now.put(b, b); } // not known this time: keep what was said, so that it is not said twice
                if (StatusWidget.any(c)) { StatusWidget.fans(c, id, s); StatusWidget.ups(c, id, s); }
                Loader.late(c, id, s);
                if (p.getBoolean("on", false)) more(c, p, s, o, id, before, now);
                p.edit().remove("miss:" + id).apply(); StatusWidget.draw(c);
            } catch (Exception e) {
                String k = Errors.of(e); if (hand) SILENT.add(name); if (!(k.equals("timeout") || k.equals("refused") || k.equals("net") || k.equals("busy"))) continue;
                // One miss may be the phone's own network, so silence counts from the second one in a row.
                int miss = p.getInt("miss:" + id, 0) + 1; p.edit().putInt("miss:" + id, miss).apply(); StatusWidget.draw(c);
                if (!p.getBoolean("gone", false) || miss < 2) continue;
                now = new LinkedHashMap<String, String>(); for (String b : before) now.put(b, b); now.put("gone", Say.t("NAS не отвечает"));
            }
            if (!p.getBoolean("on", false)) continue; // only the widget needed it
            List<String> fresh = Health.fresh(now, before);
            p.edit().putStringSet("seen:" + id, new HashSet<String>(now.keySet())).apply();
            if (fresh.isEmpty()) continue; n += fresh.size();
            StringBuilder t = new StringBuilder(); for (String f : fresh) t.append(t.length() > 0 ? "\n" : "").append(f);
            Said.add(Said.file(c.getFilesDir(), id), fresh, "nas", System.currentTimeMillis()); JSONObject to = new JSONObject(); try { to.put("k", "said").put("nas", id); } catch (JSONException e) { } Intent in = new Intent(c, MainActivity.class).putExtra("goto", to.toString());
            ((NotificationManager) c.getSystemService(NOTIFICATION_SERVICE)).notify("watch:" + id, 2, TransferService.builder(c, "alerts", Say.t("Состояние NAS"), 4).setSmallIcon(R.drawable.ic_note).setContentTitle(name)
                .setContentText(fresh.get(0)).setStyle(new Notification.BigTextStyle().bigText(t)).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 0x4000 + (id.hashCode() & 0xFFF), in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        }
        p.edit().putLong("last", System.currentTimeMillis()).apply(); return n;
    }

    /** Sign-ins, new images of containers, a new loader. A part that did not answer keeps what was said, so that it is not said twice. */
    private static void more(Context c, SharedPreferences p, Syno s, JSONObject o, String id, Set<String> before, Map<String, String> now) throws JSONException {
        if (p.getBoolean("logins", true)) try {
            Set<String> known = p.getStringSet("log:ip:" + id, new HashSet<String>()); String last = p.getString("log:last:" + id, ""); List<Long> own = new ArrayList<Long>(); for (String t : p.getString("own", "").split(",")) if (t.length() > 0) { long x = Long.parseLong(t); own.add(x + TimeZone.getDefault().getOffset(x)); }
            JSONObject r, q = new JSONObject().put("start", 0).put("limit", 200).put("logtype", "connection").put("target", "LOCAL").put("dir", "desc"); r = s.data("SYNO.Core.SyslogClient.Log", 1, "list", q, false);
            Guard.Look g = Guard.look(r.optJSONArray("items"), known, last, own); p.edit().putStringSet("log:ip:" + id, g.known).putString("log:last:" + id, g.last.length() > 0 ? g.last : "0").apply(); now.putAll(g.say);
        } catch (IOException e) { }
        if (p.getBoolean("docker", false)) keep("img:", before, now, p, "imgat:" + id, 6 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception { if (!s.has("SYNO.Docker.Image")) return; JSONArray l = s.data("SYNO.Docker.Image", 1, "list", new JSONObject().put("limit", -1).put("offset", 0).put("show_dsm", false), false).optJSONArray("images"); for (int i = 0; l != null && i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x.optBoolean("upgradable")) n.put("img:" + x.optString("repository") + ":" + x.optString("tags"), Say.t("Новый образ: {0}", x.optString("repository"))); } } }, s);
        if (p.getBoolean("pkgs", true)) keep("pkg:", before, now, p, "pkgat:" + id, 12 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception { JSONObject q = new JSONObject().put("blforcereload", now_); JSONArray own = s.data("SYNO.Core.Package", 2, "list", new JSONObject(), false).optJSONArray("packages"), a = s.data("SYNO.Core.Package.Server", 2, "list", q.put("blloadothers", false), false).optJSONArray("packages"), b = null; try { b = s.data("SYNO.Core.Package.Server", 2, "list", q.put("blloadothers", true), false).optJSONArray("packages"); } catch (IOException e) { } for (Late.One l : Late.of(own, a, b)) n.put("pkg:" + l.id + ":" + l.to, Say.t("Обновление пакета {0}: {1}, у вас {2}", l.name, l.to, l.was)); } }, s);
        final JSONObject mark; try { mark = new JSONObject(p.getString("arc:" + id, "")); } catch (JSONException e) { return; } final String model = o.optString("model"); final Context x = c;
        if (p.getBoolean("arc", true) && model.length() > 0) keep("arc:", before, now, p, "arcat:" + id, 6 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception { String kind = mark.optString("kind"); boolean known = kind.equals("arc") || kind.equals("arx"); JSONObject l = Plus.look(x, model, known ? kind : "", true); n.putAll(Arc.news(mark, l.optString("loader"), l.optString("control"))); } }, s);
    }
    private interface Ask { void ask(Map<String, String> n, Syno s) throws Exception; }
    private static void keep(String pre, Set<String> before, Map<String, String> now, SharedPreferences p, String at, long every, Ask a, Syno s) {
        long t = System.currentTimeMillis(); if (now_ || Math.abs(t - p.getLong(at, 0)) >= every) try { Map<String, String> n = new LinkedHashMap<String, String>(); a.ask(n, s); now.putAll(n); p.edit().putLong(at, t).apply(); return; } catch (Exception e) { if (now_) SILENT.add(pre.substring(0, 3)); }
        for (String b : before) if (b.startsWith(pre)) now.put(b, b);
    }
}
