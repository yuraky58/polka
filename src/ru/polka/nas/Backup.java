// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.job.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.json.*;

/** Copies new camera pictures and videos to Synology Photos, oldest first, remembering the last one that made it. */
final class Backup {
    private static final int JOB = 7;
    static final AtomicBoolean running = new AtomicBoolean();
    static volatile boolean stop;
    static volatile int done, total;
    /** For the notification: this run only. */
    static volatile int sentNow, badNow; static volatile long bytes, size; static volatile boolean byUser;
    static volatile String current = "";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("backup", Context.MODE_PRIVATE); }
    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 33) return c.checkSelfPermission("android.permission.READ_MEDIA_IMAGES") == 0 && c.checkSelfPermission("android.permission.READ_MEDIA_VIDEO") == 0;
        return c.checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") == 0;
    }
    static JSONObject json(Context c) throws JSONException {
        SharedPreferences p = prefs(c);
        return new JSONObject().put("on", p.getBoolean("on", false)).put("nas", p.getString("nas", "")).put("wifi", p.getBoolean("wifi", true)).put("charge", p.getBoolean("charge", false))
            .put("src", src(p)).put("dirs", new JSONArray(dirs(p))).put("last", p.getLong("last", 0)).put("sent", p.getInt("sent", 0)).put("had", p.getInt("had", 0)).put("bin", p.getInt("bin", 0)).put("failed", bad(p).size())
            .put("error", p.getString("error", "")).put("allowed", allowed(c)).put("always", p.getBoolean("always", false)).put("team", p.getBoolean("team", false)).put("where", p.getString("where", "ds")).put("dest", p.getString("dest", "")).put("lay", p.getString("lay", Dirs.PHONE)).put("exempt", ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(c.getPackageName())).put("running", running.get()).put("done", done).put("total", total).put("name", current);
    }
    /** Where the pictures come from: the camera, every folder or those that were chosen. */
    private static String src(SharedPreferences p) { return p.getString("src", p.getBoolean("camera", true) ? Dirs.CAMERA : Dirs.ALL); }
    private static Set<String> dirs(SharedPreferences p) { return new TreeSet<String>(p.getStringSet("dirs", new TreeSet<String>())); }
    private static Set<String> fill(SharedPreferences p) { return new TreeSet<String>(p.getStringSet("fill", new TreeSet<String>())); }
    private static Set<String> late(SharedPreferences p) { return new TreeSet<String>(p.getStringSet("late", new TreeSet<String>())); }
    /** Goes up with every other choice of folders or place, so that an upload under way notices. The choice and what is kept about it change only under this lock. */
    private static final Object CHOICE = new Object(); private static volatile int chosen;
    private static Set<String> strings(JSONArray l) { Set<String> r = new TreeSet<String>(); for (int i = 0; l != null && i < l.length(); i++) r.add(l.optString(i)); return r; }
    /** Folders of the phone with pictures or films in them, the fullest first. */
    static JSONArray folders(Context c) throws IOException, JSONException {
        if (!allowed(c)) throw new IOException("PERMISSION"); Map<String, long[]> m = new HashMap<String, long[]>(); Cursor q = c.getContentResolver().query(FILES, new String[] { "_id", "relative_path", "media_type", "_size" }, "media_type IN (1,3)", null, "_id ASC");
        try { while (q != null && q.moveToNext()) { String d = q.getString(1); if (d == null) d = ""; long[] x = m.get(d); if (x == null) m.put(d, x = new long[4]); x[0]++; x[1] += Math.max(0, q.getLong(3)); x[2] = q.getLong(0); x[3] = q.getInt(2) == 3 ? 1 : 0; } } finally { if (q != null) q.close(); }
        List<Map.Entry<String, long[]>> l = new ArrayList<Map.Entry<String, long[]>>(m.entrySet()); Collections.sort(l, new Comparator<Map.Entry<String, long[]>>() { public int compare(Map.Entry<String, long[]> a, Map.Entry<String, long[]> b) { return Long.compare(b.getValue()[0], a.getValue()[0]); } });
        JSONArray r = new JSONArray(); for (Map.Entry<String, long[]> e : l) r.put(new JSONObject().put("path", e.getKey()).put("n", e.getValue()[0]).put("bytes", e.getValue()[1]).put("id", e.getValue()[2]).put("video", e.getValue()[3] == 1)); return r;
    }
    static void configure(Context c, JSONObject a, String nas) throws JSONException {
        synchronized (CHOICE) { SharedPreferences p = prefs(c); String where = a.optString("where", "ds"); if (!where.matches("ds|im|both")) where = "ds"; boolean on = a.getBoolean("on"), anew = a.optBoolean("anew"), was = p.getBoolean("on", false) && !anew, team = p.getBoolean("team", false);
        SharedPreferences.Editor e = p.edit().putBoolean("on", on).putBoolean("wifi", a.getBoolean("wifi")).putBoolean("charge", a.getBoolean("charge")).putString("src", a.getString("src")).putStringSet("dirs", strings(a.optJSONArray("dirs"))).putBoolean("always", a.optBoolean("always")).putBoolean("team", a.optBoolean("team")).putString("where", where).putString("dest", Dirs.dest(a.optString("dest"))).putString("lay", a.optString("lay", Dirs.PHONE)); boolean moved = !Dirs.dest(a.optString("dest")).equals(p.getString("dest", "")) || !a.optString("lay", Dirs.PHONE).equals(p.getString("lay", Dirs.PHONE)) || !where.equals(p.getString("where", "ds"));
        boolean other = !a.getString("src").equals(src(p)) || !strings(a.optJSONArray("dirs")).equals(dirs(p)); if (other) e.putLong("base", p.getLong("mark", 0)); // another choice of folders is for what comes next...
        Set<String> old = strings(a.optJSONArray("fill")), fresh = strings(a.optJSONArray("late")); if (on && was) e.putStringSet("fill", Dirs.add(Dirs.drop(fill(p), fresh), old, old.isEmpty() ? 0 : newest(c))).putStringSet("late", Dirs.late(Dirs.less(late(p), old), fresh, System.currentTimeMillis() / 1000)); // ...unless the old ones are wanted too
        if (on && !was) { long m = anew || a.getBoolean("old") ? 0 : newest(c); e.putLong("mark", m).putLong("base", m).remove("seen").remove("fill").remove("late"); e.putString("nas", nas).putInt("sent", 0).putInt("had", 0).remove("bin").remove("bad").putLong("since", 0).putLong("added", 0).putString("version", MediaStore.getVersion(c)).putString("error", ""); }
        e.commit(); if (other || !old.isEmpty() || !fresh.isEmpty() || on && !was || a.optBoolean("team") != team || moved) chosen++; if (!on) stop = true; }
        schedule(c); Watcher.keep(c);
    }
    static final int FRESH = 13; static final Uri[] MEDIA = { Uri.parse("content://media/external/images/media"), Uri.parse("content://media/external/video/media") };
    private static JobInfo.Builder job(Context c, int id) { SharedPreferences p = prefs(c); return new JobInfo.Builder(id, new ComponentName(c, BackupJob.class)).setRequiredNetworkType(p.getBoolean("wifi", true) ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY).setRequiresCharging(p.getBoolean("charge", false)); }
    /** Sets the jobs that are missing or set for other conditions. The one that waits for new pictures does not survive a restart of the phone. */
    static synchronized void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE); if (!prefs(c).getBoolean("on", false)) { js.cancel(JOB); js.cancel(FRESH); return; }
        JobInfo want = job(c, JOB).setPeriodic(15 * 60000L).setPersisted(true).build(); boolean a = false, b = false;
        for (JobInfo o : js.getAllPendingJobs()) { boolean same = o.getNetworkType() == want.getNetworkType() && o.isRequireCharging() == want.isRequireCharging(); if (o.getId() == JOB) a = same && o.getIntervalMillis() == want.getIntervalMillis(); if (o.getId() == FRESH) b = same; }
        if (!a) js.schedule(want); if (!b) fresh(c);
    }
    static synchronized boolean fresh(Context c) {
        if (!prefs(c).getBoolean("on", false)) return false;
        try { // API 24
            JobInfo.Builder b = job(c, FRESH); Class<?> t = Class.forName("android.app.job.JobInfo$TriggerContentUri"), k = JobInfo.Builder.class;
            for (Uri u : MEDIA) k.getMethod("addTriggerContentUri", t).invoke(b, t.getConstructor(Uri.class, int.class).newInstance(u, 1));
            k.getMethod("setTriggerContentUpdateDelay", long.class).invoke(b, Marks.REST * 1000L); k.getMethod("setTriggerContentMaxDelay", long.class).invoke(b, 60000L);
            return ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).schedule(b.build()) == JobScheduler.RESULT_SUCCESS;
        } catch (Exception e) { return false; }
    }

    /** The picture on its way, for the notification. When they go quickly, not every one is read. */
    static volatile Bitmap art; private static long artAt;
    private static void picture(Context c, long id, boolean video) { long t = SystemClock.elapsedRealtime(); if (t - artAt < 1500) return; artAt = t; try { byte[] b = Pics.phone(c, id, video, 256); art = BitmapFactory.decodeByteArray(b, 0, b.length); } catch (Exception e) { art = null; } }

    // ---- one run at a time, whoever asks

    private static final AtomicBoolean loop = new AtomicBoolean(); private static volatile boolean asked, later; static volatile Object owner; static volatile boolean hand;
    /** After "Stop" nothing starts by itself for an hour. */
    static volatile long quiet;
    static void halt() { byUser = stop = true; quiet = SystemClock.elapsedRealtime() + 3600000L; }
    /** Sends what is new, and again if something came meanwhile or a picture was not finished yet. False if it has to be tried again. */
    static boolean work(Context c, boolean byHand, Object who) {
        if (byHand) quiet = 0; else if (SystemClock.elapsedRealtime() < quiet) return true;
        if (!loop.compareAndSet(false, true)) { asked = true; return true; }
        PowerManager.WakeLock lock = ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "polka:backup"); lock.acquire(3600 * 1000L); owner = who; hand = byHand; stop = false; boolean ok;
        try {
            for (int i = 0; ; i++) { asked = later = false; ok = run(c, byHand); if (!ok || stop || !asked && !later || i > 200) break; for (int w = 0; later && w < Marks.REST * 5 + 5 && !stop; w++) Thread.sleep(200); }
        } catch (InterruptedException e) { ok = false; }
        finally { owner = null; loop.set(false); if (lock.isHeld()) lock.release(); }
        return ok;
    }
    /** Called when something may have changed; costs one question to the phone if nothing has. */
    static void auto(final Context c) {
        if (!prefs(c).getBoolean("on", false)) return;
        new Thread() { public void run() { if (!allowed(c) || !fits(c)) return; Cursor q = null; try { renumbered(c); q = c.getContentResolver().query(FILES, new String[] { "_id" }, where(c, false), null, null); if (q == null || q.getCount() == 0) return; } catch (RuntimeException e) { return; } finally { if (q != null) q.close(); } work(c, false, null); } }.start();
    }
    private static final Uri FILES = Uri.parse("content://media/external/file");
    private static String where(Context c, boolean again) {
        SharedPreferences p = prefs(c); StringBuilder ids = new StringBuilder("-1");
        if (again) for (String s : bad(p)) ids.append(',').append(Long.parseLong(s));
        return "media_type IN (1,3) AND (_id IN (" + ids + ") OR (" + Marks.where(p.getLong("base", p.getLong("mark", 0)), p.getLong("mark", 0), seen(p)) + " AND date_added>=" + p.getLong("since", 0) + Dirs.sql(src(p), dirs(p)) + Dirs.late(late(p)) + ")" + Dirs.old(fill(p), src(p), dirs(p)) + ")";
    }
    private static Set<String> seen(SharedPreferences p) { return p.getStringSet("seen", new TreeSet<String>()); }
    /** Files that could not be sent; they are tried again on "Upload now". */
    private static Set<String> bad(SharedPreferences p) { return new TreeSet<String>(p.getStringSet("bad", new TreeSet<String>())); }
    /** Android may rebuild its media list and number everything anew; then the date decides what is new. */
    private static void renumbered(Context c) { synchronized (CHOICE) {
        SharedPreferences p = prefs(c); String v = MediaStore.getVersion(c);
        if (!v.equals(p.getString("version", v))) p.edit().putLong("mark", 0).putLong("base", 0).remove("seen").putLong("since", bad(p).isEmpty() ? p.getLong("added", 0) : Math.min(p.getLong("added", 0), p.getLong("badSince", 0))).remove("bad").remove("badSince").putStringSet("fill", Dirs.anew(fill(p), newest(c))).putString("version", v).commit();
        else if (!p.contains("version")) p.edit().putString("version", v).commit();
    } }
    /** The conditions the person chose, for runs that they did not start by hand. */
    private static boolean fits(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("wifi", true) && Links.metered(c)) return false;
        return !p.getBoolean("charge", false) || ((BatteryManager) c.getSystemService(Context.BATTERY_SERVICE)).isCharging();
    }
    private static long newest(Context c) {
        Cursor q = c.getContentResolver().query(FILES, new String[] { "_id" }, null, null, "_id DESC");
        try { return q != null && q.moveToFirst() ? q.getLong(0) : 0; } finally { if (q != null) q.close(); }
    }
    static void inApp(final Context c, final boolean byHand) {
        if (!byHand && !fits(c)) return; // the scheduled job will do it when the conditions are met
        TransferService.start(c);
        new Thread() { public void run() { work(c, byHand, null); } }.start();
    }

    /** Returns true if there is nothing left to do for now. */
    private static boolean run(Context c, boolean byHand) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("on", false) || !running.compareAndSet(false, true)) return true;
        Transfers.load(c); done = total = sentNow = badNow = 0; bytes = size = 0; byUser = false; boolean ok = false; String error = "";
        Cursor q = null;
        try {
            if (!allowed(c)) throw new IOException("PERMISSION");
            final int mine = chosen; renumbered(c); final boolean again = byHand || !bad(p).isEmpty() && Math.abs(System.currentTimeMillis() - p.getLong("badAt", 0)) > 86400000L; if (again) p.edit().putLong("badAt", System.currentTimeMillis()).commit(); // the failed ones get another try once a day
            q = c.getContentResolver().query(FILES, new String[] { "_id", "_display_name", "_size", "date_modified", "media_type", "date_added", "relative_path", "datetaken" }, where(c, again), null, "_id ASC");
            if (!p.contains("base")) p.edit().putLong("base", p.getLong("mark", 0)).commit(); // from a version that did not look back
            final long now = System.currentTimeMillis() / 1000; int n = 0; long sum = 0; while (q != null && q.moveToNext()) if (Marks.ready(q.getLong(3), now)) { n++; sum += Math.max(0, q.getLong(2)); } else later = true; total = n; if (q != null) q.moveToPosition(-1); size = sum; long before = 0; Transfers.ping(true); if (n == 0) return ok = true; // the NAS need not be woken
            TransferService.start(c); // kept alive by the service if Android lets it start now
            Syno s = new Store(c).syno(p.getString("nas", ""));
            try { s.checkHome(); } catch (IOException e) { /* not at home */ }
            Set<String> held = new HashSet<String>(); 
            final String space = p.getBoolean("team", false) ? "SYNO.FotoTeam" : "SYNO.Foto"; final String dest = p.getString("dest", ""), lay = p.getString("lay", Dirs.PHONE); int refused = 0; final String where = p.getString("where", "ds"); if (!where.equals("ds")) s.im(); // no connection to Immich: say so before anything is sent
            while (q != null && q.moveToNext()) {
                if (stop) break; if (mine != chosen) { asked = true; break; } // other folders or another place: start again with them
                String dir = q.isNull(6) ? "" : q.getString(6);
                if (!byHand && !fits(c)) { error = "paused"; break; } // for example Wi-Fi was lost half way
                if (!Marks.ready(q.getLong(3), now)) { held.add(dir); continue; }
                long id = q.getLong(0); current = String.valueOf(q.getString(1)); String key;
                picture(c, id, q.getInt(4) == 3);
                String to = dest.isEmpty() ? null : Dirs.place(dest, lay, dir, q.getLong(7) > 0 ? q.getLong(7) : q.getLong(3) * 1000, TimeZone.getDefault());
                boolean put = false, bin = false; long at0 = bytes; try { if (!where.equals("im")) put = send(c, s, space, to, id, current, q.getLong(2), q.getLong(3) * 1000, q.getInt(4) == 3); bytes = at0; if (!where.equals("ds")) put |= send(c, s, Immich.SPACE, null, id, current, q.getLong(2), q.getLong(3) * 1000, q.getInt(4) == 3); if (!where.equals("ds")) bin = Boolean.TRUE.equals(Immich.binned.get()); key = put ? "sent" : "had"; }
                catch (FileNotFoundException e) { if (!allowed(c)) throw new IOException("PERMISSION"); key = there(c, id) ? "bad" : null; } // null: deleted meanwhile
                catch (Syno.ApiError e) {
                    // A fault of one file must not hold up the rest; a fault of the NAS or the account must.
                    if (e.api.equals("SYNO.API.Auth") || (e.code >= 102 && e.code <= 107) || e.code == 119 || e.code == 150 || e.code == 402 || e.code == 415 || e.code == 416) throw e;
                    if (sentNow == 0 && ++refused >= 3) throw e; // not three bad pictures in a row, but no right to put them there
                    key = "bad";
                } catch (Immich.Bad e) { if (!e.why.matches("type|big|differs") && sentNow == 0 && ++refused >= 3) throw e; key = "bad"; }
                catch (IOException e) {
                    if (stop || String.valueOf(e.getMessage()).startsWith("IM ") || readable(c, id, q.getInt(4) == 3)) throw e; // the network, not the file
                    key = "bad";
                }
                Set<String> bad = bad(p); if ("bad".equals(key)) { bad.add(String.valueOf(id)); p.edit().putLong("badSince", Math.min(q.getLong(5), p.getLong("badSince", Long.MAX_VALUE))).commit(); } else bad.remove(String.valueOf(id));
                SharedPreferences.Editor e = p.edit().putStringSet("bad", bad).putLong("mark", Math.max(id, p.getLong("mark", 0))).putStringSet("seen", Marks.add(seen(p), id, p.getLong("base", 0), Math.max(id, p.getLong("mark", 0)))).putLong("added", Math.max(q.getLong(5), p.getLong("added", 0)));
                if ("sent".equals(key) || "had".equals(key)) e.putInt(key, p.getInt(key, 0) + 1); if (bin) e.putInt("bin", p.getInt("bin", 0) + 1);
                synchronized (CHOICE) { if (!held.contains(dir)) e.putStringSet("fill", Dirs.done(fill(p), dir, id)); e.apply(); }
                done++; if ("sent".equals(key)) sentNow++; if ("bad".equals(key)) badNow++; before += Math.max(0, q.getLong(2)); bytes = before; Transfers.ping(false);
            }
            ok = !stop && error.length() == 0; synchronized (CHOICE) { if (mine != chosen) asked = true; else if (ok && held.isEmpty()) p.edit().remove("fill").apply(); } // a folder may have been added during the last file
        } catch (Exception e) { if (!stop) error = "PERMISSION".equals(e.getMessage()) ? "permission" : Errors.of(e); }
        finally {
            if (q != null) q.close();
            SharedPreferences.Editor e = p.edit().putString("error", error); if (ok) e.putLong("last", System.currentTimeMillis()); e.apply();
            current = ""; art = null; artAt = 0; running.set(false); Transfers.ping(true);
        }
        return ok;
    }
    /** Whether the gallery still has the picture. When it cannot say, it has. */
    private static boolean there(Context c, long id) { Cursor q = null; try { q = c.getContentResolver().query(FILES, new String[] { "_id" }, "_id=" + id, null, null); return q == null || q.getCount() > 0; } catch (RuntimeException e) { return true; } finally { if (q != null) q.close(); } }
    private static boolean readable(Context c, long id, boolean video) {
        try {
            InputStream i = c.getContentResolver().openInputStream(ContentUris.withAppendedId(Uri.parse("content://media/external/" + (video ? "video" : "images") + "/media"), id));
            try { byte[] b = new byte[65536]; while (i.read(b) > 0) { } return true; } finally { i.close(); }
        } catch (Exception e) { return false; }
    }
    private static boolean send(final Context c, Syno s, String space, String to, long id, String name, long size, long mtime, boolean video) throws IOException {
        final long from = bytes, size0 = size; final Uri u = ContentUris.withAppendedId(Uri.parse("content://media/external/" + (video ? "video" : "images") + "/media"), id);
        // Without this Android removes the place where the picture was taken.
        final boolean geo = c.checkSelfPermission("android.permission.ACCESS_MEDIA_LOCATION") == 0;
        Syno.Source src = new Syno.Source() { public InputStream open() throws IOException {
            InputStream i = null;
            if (geo) try { i = c.getContentResolver().openInputStream(u.buildUpon().appendQueryParameter("requireOriginal", "1").build()); } catch (RuntimeException e) { }
            if (i == null) try { i = c.getContentResolver().openInputStream(u); } catch (SecurityException e) { throw new FileNotFoundException(); }
            if (i == null) throw new FileNotFoundException();
            return i;
        } };
        Syno.Progress pr = new Syno.Progress() { long was; public void at(long d) throws IOException { if (stop) throw new Syno.Halt(); Throttle.take(d - was, s.atHome()); was = d; bytes = from + Math.min(d, Math.max(0, size0)); } };
        try { return to != null ? s.backupFile(to, name, size, mtime, src, pr) : s.backupPhoto(space, name, size, mtime, src, pr); }
        catch (Syno.SizeError e) {
            final File t = Transfers.spool(c, src, pr);
            Syno.Source whole = new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(t); } };
            try { return to != null ? s.backupFile(to, name, t.length(), mtime, whole, pr) : s.backupPhoto(space, name, t.length(), mtime, whole, pr); }
            finally { t.delete(); }
        }
    }
}
