// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.app.job.*;
import android.content.*;
import java.io.*;
import java.net.UnknownHostException;
import java.util.*;
import org.json.*;

/** Looks at every saved NAS from time to time and raises a notification. Android allows this no more often than every 15 minutes. */
public class WatchJob extends JobService {
    private static final int JOB = 8;
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("watch", Context.MODE_PRIVATE); }
    static JSONObject json(Context c) throws JSONException {
        SharedPreferences p = prefs(c);
        return new JSONObject().put("on", p.getBoolean("on", false)).put("gone", p.getBoolean("gone", false)).put("copies", p.getBoolean("copies", true)).put("logins", p.getBoolean("logins", true)).put("conts", p.getBoolean("conts", true)).put("arc", p.getBoolean("arc", true)).put("docker", p.getBoolean("docker", false)).put("pkgs", p.getBoolean("pkgs", true)).put("threats", p.getBoolean("threats", false)).put("hist", p.getBoolean("hist", false)).put("cams", p.getBoolean("cams", false)).put("camsOften", p.getBoolean("camsOften", false)).put("dsm", p.getBoolean("dsm", true)).put("often", p.getBoolean("often", false)).put("last", p.getLong("last", 0)).put("arcKnown", p.contains("arc:" + new Store(c).currentId())).put("state", state(c)).put("allowed", android.os.Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0);
    }
    static void configure(Context c, JSONObject a) {
        SharedPreferences p = prefs(c); SharedPreferences.Editor e = p.edit(); boolean was = p.getBoolean("on", false); for (String k : new String[] { "on", "gone", "copies", "conts", "logins", "arc", "docker", "pkgs", "threats", "hist", "cams", "camsOften", "dsm", "often" }) if (a.has(k)) e.putBoolean(k, a.optBoolean(k));
        if (was && a.has("on") && !a.optBoolean("on")) for (String k : p.getAll().keySet()) if (k.startsWith("seen:") || k.startsWith("miss:") || k.startsWith("blind:") || k.startsWith("state:") || k.startsWith("log:") || k.startsWith("camat:") || k.startsWith("note:at:")) e.remove(k);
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
    /** What the look asked for by hand did not learn: {nas, part, why}. No part means that the whole NAS was out of reach. */
    private static final List<JSONObject> OFF = new ArrayList<JSONObject>(); private static boolean now_;
    static synchronized JSONObject now(Context c) throws JSONException { OFF.clear(); now_ = true; try { int n = look(c, true); return new JSONObject().put("found", n).put("silent", new JSONArray(OFF)).put("state", state(c)); } finally { now_ = false; } }
    private static void missed(String nas, String part, Exception e) { if (now_) try { OFF.add(new JSONObject().put("nas", nas).put("part", part).put("why", Errors.of(e))); } catch (JSONException x) { } }
    /** How the last look at each NAS ended: why it failed and since when, or when it went well. */
    static JSONArray state(Context c) {
        JSONArray l = new Store(c).list(), r = new JSONArray(); SharedPreferences p = prefs(c);
        for (int i = 0; i < l.length(); i++) try { JSONObject o = l.optJSONObject(i); if (o == null || !o.has("pass")) continue; r.put(new JSONObject(p.getString("state:" + o.optString("id"), "{}")).put("nas", name(l, o))); } catch (JSONException e) { }
        return r;
    }
    private static void state(SharedPreferences p, String id, String why) {
        long t = System.currentTimeMillis(); try { JSONObject o = new JSONObject(p.getString("state:" + id, "{}")); if (why.length() == 0) o = new JSONObject().put("ok", t); else { if (!o.has("why")) o.put("at", t); o.put("why", why); } p.edit().putString("state:" + id, o.toString()).apply(); } catch (JSONException e) { p.edit().remove("state:" + id).apply(); }
    }
    /** The same NAS may stand in the list twice, under two users: then the name alone does not tell which of them is meant. */
    private static String name(JSONArray l, JSONObject o) { String n = name(o); int same = 0; for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null && n.equals(name(l.optJSONObject(i)))) same++; return same > 1 && o.optString("user").length() > 0 ? n + " (" + o.optString("user") + ")" : n; }
    /** The NAS is gone from the list: nothing about it is kept. */
    static void forget(Context c, String id) { SharedPreferences.Editor e = prefs(c).edit(); for (String k : prefs(c).getAll().keySet()) if (k.endsWith(":" + id)) e.remove(k); e.apply(); }
    private static String name(JSONObject o) { return o.optString("name").length() > 0 ? o.optString("name") : o.optString("model").length() > 0 ? o.optString("model") : "NAS"; }
    /** Is the NAS itself out of reach, or did it only refuse this one question? */
    private static boolean whole(Exception e) { return e instanceof IOException && !(e instanceof Syno.ApiError && !"SYNO.API.Auth".equals(((Syno.ApiError) e).api)); }
    private static void stay(Set<String> before, Map<String, String> now, String... pre) { for (String b : before) for (String k : pre) if (b.startsWith(k)) now.put(b, b); } // not known this time: keep what was said, so that it is not said twice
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
            JSONObject o = l.optJSONObject(i); if (!o.has("pass")) continue; String id = o.optString("id"), name = name(l, o);
            Set<String> before = p.getStringSet("seen:" + id, new HashSet<String>()); Map<String, String> now = new LinkedHashMap<String, String>();
            try {
                Syno s = store.syno(id); try { s.checkHome(); } catch (IOException e) { /* not at home */ }
                if (s instanceof Other) { ((Other) s).ills(eye(p, id, name, now, before)); p.edit().remove("miss:" + id).remove("blind:" + id).apply(); state(p, id, ""); } else { // ANY
                try { JSONObject st = s.call("SYNO.Storage.CGI.Storage", 1, "load_info", new HashMap<String, String>()); StatusWidget.report(c, id, st); now.putAll(Health.of(st, 55)); }
                catch (Exception e) { if (whole(e)) throw e; missed(name, "disk", e); stay(before, now, "disk:", "smart:", "hot:", "vol:", "full:"); } // one refusal must not call off the rest
                final boolean say = p.getBoolean("on", false) && p.getBoolean("copies", true); if (say || StatusWidget.any(c)) try { if (s.has("SYNO.Backup.Task")) { Map<String, String> q = new HashMap<String, String>(); q.put("additional", "[\"last_bkp_time\",\"next_bkp_time\",\"last_bkp_result\",\"is_modified\",\"last_bkp_progress\"]"); long t = System.currentTimeMillis(); t += TimeZone.getDefault().getOffset(t); JSONObject r = s.call("SYNO.Backup.Task", 1, "list", q); StatusWidget.copies(c, id, Copies.line(r, t)); if (say) now.putAll(Copies.of(r, t)); } }
                    catch (Exception e) { if (say) { missed(name, "copy", e); stay(before, now, "copy:"); } }
                try { if (StatusWidget.any(c)) { StatusWidget.fans(c, id, s); StatusWidget.ups(c, id, s); } } catch (RuntimeException e) { /* lines of the widget */ }
                try { Loader.late(c, id, s); } catch (RuntimeException e) { }
                if (p.getBoolean("on", false)) more(c, p, s, o, id, name, before, now);
                p.edit().remove("miss:" + id).remove("blind:" + id).apply(); state(p, id, ""); StatusWidget.draw(c); }
            } catch (Exception e) {
                String k = Errors.of(e); missed(name, "", e); state(p, id, k); boolean shut = k.startsWith("cert:") || k.startsWith("auth:") && !k.matches("auth:(1\\d\\d|49\\d)");
                if (shut) { // will not pass by itself: the person has to open this NAS
                    int no = p.getInt("blind:" + id, 0) + 1; p.edit().putInt("blind:" + id, no).apply(); if (no < 2) continue; stay(before, now = new LinkedHashMap<String, String>(), ""); now.put("blind", Say.t("Polka не может войти на этот NAS и не следит за ним. Откройте его в приложении"));
                } else { if (!(k.equals("timeout") || k.equals("refused") || k.equals("net") || k.equals("busy"))) continue;
                // One miss may be the phone's own network, so silence counts from the second one in a row.
                int miss = p.getInt("miss:" + id, 0) + 1; p.edit().putInt("miss:" + id, miss).apply(); StatusWidget.draw(c);
                if (!p.getBoolean("gone", false) || miss < 2) continue;
                now = new LinkedHashMap<String, String>(); for (String b : before) now.put(b, b); now.put("gone", Say.t("NAS не отвечает")); }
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

    /** ANY: what a source without DSM needs for its look. */
    private static Other.Look eye(final SharedPreferences p, final String id, final String name, Map<String, String> now, Set<String> before) { return new Other.Look(now, before) {
        boolean want(String k) { return p.getBoolean("on", false) && p.getBoolean(k, true); } String get(String k) { return now_ && k.endsWith("At") ? "" : p.getString(k + ":" + id, ""); } void put(String k, String v) { p.edit().putString(k + ":" + id, v).apply(); } void missed(String part, Exception e) { WatchJob.missed(name, part, e); } }; }

    /** Sign-ins, new images of containers, a new loader. A part that did not answer keeps what was said, so that it is not said twice. */
    private static void more(Context c, SharedPreferences p, Syno s, JSONObject o, String id, String name, Set<String> before, Map<String, String> now) throws JSONException {
        if (p.getBoolean("logins", true)) try {
            Set<String> known = p.getStringSet("log:ip:" + id, new HashSet<String>()); String last = p.getString("log:last:" + id, ""); List<Long> own = new ArrayList<Long>(); for (String t : p.getString("own", "").split(",")) if (t.length() > 0) { long x = Long.parseLong(t); own.add(x + TimeZone.getDefault().getOffset(x)); }
            JSONObject r, q = new JSONObject().put("start", 0).put("limit", 200).put("logtype", "connection").put("target", "LOCAL").put("dir", "desc"); r = s.data("SYNO.Core.SyslogClient.Log", 1, "list", q, false);
            Guard.Look g = Guard.look(r.optJSONArray("items"), known, last, own); p.edit().putStringSet("log:ip:" + id, g.known).putString("log:last:" + id, g.last.length() > 0 ? g.last : "0").apply(); now.putAll(g.say);
        } catch (Exception e) { missed(name, "log", e); }
        if (p.getBoolean("docker", false)) keep("img:", before, now, p, "imgat:" + id, 6 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception { if (!s.has("SYNO.Docker.Image")) return; JSONArray l = s.data("SYNO.Docker.Image", 1, "list", new JSONObject().put("limit", -1).put("offset", 0).put("show_dsm", false), false).optJSONArray("images"); for (int i = 0; l != null && i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x.optBoolean("upgradable")) n.put("img:" + x.optString("repository") + ":" + x.optString("tags"), Say.t("Новый образ: {0}", x.optString("repository"))); } } }, s, name);
        if (p.getBoolean("pkgs", true)) keep("pkg:", before, now, p, "pkgat:" + id, 12 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception { JSONObject q = new JSONObject().put("blforcereload", now_); JSONArray own = s.data("SYNO.Core.Package", 2, "list", new JSONObject(), false).optJSONArray("packages"), a = s.data("SYNO.Core.Package.Server", 2, "list", q.put("blloadothers", false), false).optJSONArray("packages"), b = null; try { b = s.data("SYNO.Core.Package.Server", 2, "list", q.put("blloadothers", true), false).optJSONArray("packages"); } catch (IOException e) { } for (Late.One l : Late.of(own, a, b)) n.put("pkg:" + l.id + ":" + l.to, Say.t("Обновление пакета {0}: {1}, у вас {2}", l.name, l.to, l.was)); } }, s, name);
        final Context box = c; if (p.getBoolean("threats", false)) keep("thr:", before, now, p, "thrat:" + id, 12 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception {
            long t = System.currentTimeMillis(); SharedPreferences w = prefs(box); if (now_ || Math.abs(t - w.getLong("thrgot", 0)) > 11 * 3600000L) try { threats(box, true); w.edit().putLong("thrgot", t).apply(); } catch (IOException e) { /* the kept list goes on serving */ } catch (JSONException e) { }
            n.putAll(Threats.of(threats(box, false), s.data("SYNO.Core.System", 3, "info", new JSONObject(), false).optString("firmware_ver"), s.data("SYNO.Core.Package", 2, "list", new JSONObject(), false).optJSONArray("packages")));
        } }, s, name);
        final JSONObject mark; try { mark = new JSONObject(p.getString("arc:" + id, "")); } catch (JSONException e) { return; } final String model = o.optString("model"); final Context x = c;
        if (p.getBoolean("arc", true) && model.length() > 0) keep("arc:", before, now, p, "arcat:" + id, 6 * 3600000L, new Ask() { public void ask(Map<String, String> n, Syno s) throws Exception { String kind = mark.optString("kind"); boolean known = kind.matches("arc|arx|rr"); JSONObject l = Plus.look(x, model, known ? kind : "", true); n.putAll(Arc.news(mark, l.optString("loader"), l.optString("control"))); } }, s, name);
    }
    private static String read(java.io.InputStream i) throws java.io.IOException { try { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); return o.toString("UTF-8"); } finally { i.close(); } }
    private static final Object BOX = new Object();
    /** The list of known holes: the newer of the one that came with the app and the one kept from GitHub. look: take a fresh one first. */
    static JSONObject threats(Context c, boolean look) throws IOException, JSONException { synchronized (BOX) {
        File f = new File(c.getFilesDir(), "threats.json"); if (look) { String got = Threats.ask().toString(); File t = new File(c.getFilesDir(), "threats.tmp"); FileOutputStream o = new FileOutputStream(t); try { o.write(got.getBytes("UTF-8")); } finally { o.close(); } if (!t.renameTo(f)) throw new IOException("BADLIST"); }
        return Threats.newer(read(c.getAssets().open("threats.json")), f.isFile() && f.length() <= Threats.MAX * 2 ? read(new FileInputStream(f)) : null);
    } }
    private interface Ask { void ask(Map<String, String> n, Syno s) throws Exception; }
    private static void keep(String pre, Set<String> before, Map<String, String> now, SharedPreferences p, String at, long every, Ask a, Syno s, String name) {
        long t = System.currentTimeMillis(); if (now_ || Math.abs(t - p.getLong(at, 0)) >= every) try { Map<String, String> n = new LinkedHashMap<String, String>(); try { a.ask(n, s); } catch (UnknownHostException e) { if (!now_) throw e; /* the phone is changing networks while a person looks */ try { Thread.sleep(3000); } catch (InterruptedException x) { throw e; } n.clear(); a.ask(n, s); } now.putAll(n); p.edit().putLong(at, t).apply(); return; } catch (Exception e) { missed(name, pre.substring(0, 3), e); }
        stay(before, now, pre);
    }
}
