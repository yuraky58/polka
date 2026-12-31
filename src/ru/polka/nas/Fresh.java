// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.app.job.*;
import android.content.*;
import org.json.*;

/** A new version of Polka, if the person has agreed to ask GitHub about it: the app itself looks when it is opened and shows a line; a notification comes only if that was switched on too. Nothing is downloaded or installed by itself. */
final class Fresh {
    static final int JOB = 15; private static final long DAY = 24 * 3600000L;
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("news", Context.MODE_PRIVATE); }
    static String mine(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return "0"; } }
    /** Which build this is: two with the same number are told apart by it. */
    static String build(Context c) { try { java.io.InputStream i = c.getAssets().open("build.txt"); try { byte[] b = new byte[60]; int n = i.read(b); return n < 1 ? "" : new String(b, 0, n, "UTF-8").trim(); } finally { i.close(); } } catch (java.io.IOException e) { return ""; } }
    static JSONObject json(Context c) throws JSONException {
        SharedPreferences p = prefs(c); JSONObject l = null; try { l = new JSONObject(p.getString("last", "")); if (!News.newer(l.optString("ver"), mine(c))) l = null; } catch (JSONException e) { }
        return new JSONObject().put("mine", mine(c)).put("build", build(c)).put("asked", p.contains("on")).put("on", p.getBoolean("on", false)).put("push", push(c)).put("at", p.getLong("at", 0)).put("last", l == null ? JSONObject.NULL : l);
    }
    private static boolean push(Context c) { return prefs(c).getBoolean("on", false) && prefs(c).getBoolean("push", false); }
    static void set(Context c, boolean on, boolean push) { prefs(c).edit().putBoolean("on", on).putBoolean("push", on && push).commit(); schedule(c); }
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE); if (!push(c)) { js.cancel(JOB); return; }
        for (JobInfo o : js.getAllPendingJobs()) if (o.getId() == JOB) return;
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, WatchJob.class)).setPeriodic(DAY).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }
    /** By hand always, by itself no more than once in twenty hours and only with consent. */
    /** gap: how fresh, in ms, the last answer must be not to ask again; 0 is the person's own wish, which needs no other consent. */
    static synchronized void look(Context c, long gap) throws Exception {
        SharedPreferences p = prefs(c); long now = System.currentTimeMillis(); if (gap > 0 && (!p.getBoolean("on", false) || Math.abs(now - p.getLong("at", 0)) < gap)) return;
        JSONObject o = News.ask(); p.edit().putString("last", o.toString()).putLong("at", now).commit();
    }
    /** The person has seen it in the app: no notification about it any more. */
    static void seen(Context c, String ver) { prefs(c).edit().putString("said", ver).commit(); ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel("news", 15); }
    static void job(Context c) {
        try { look(c, 20 * 3600000L); JSONObject l = json(c).optJSONObject("last"); if (l == null || !push(c) || l.optString("ver").equals(prefs(c).getString("said", ""))) return;
            ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify("news", 15, TransferService.builder(c, "news", Say.t("Новые версии Polka"), 3).setSmallIcon(R.drawable.ic_note).setContentTitle(Say.t("Вышла Polka {0}", l.optString("ver"))).setContentText(Say.t("У вас {0}. Нажмите, чтобы посмотреть, что нового", mine(c))).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 15, new Intent(c, MainActivity.class).putExtra("tab", "nas"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build()); prefs(c).edit().putString("said", l.optString("ver")).commit();
        } catch (Exception e) { /* tomorrow again */ }
    }
}
