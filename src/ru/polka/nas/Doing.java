// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import android.os.SystemClock;
import org.json.*;

/** Work with containers and packages, which the page does step by step. This shows it outside the app and keeps Android from putting Polka to sleep in the middle. */
final class Doing {
    private static final int END = 9; private static final long QUIET = 3 * 60000L;
    static volatile boolean on, hidden; private static volatile String title = "", text = "", chip = "", nas = "", where = ""; private static volatile int pc = -1; private static volatile long heard;

    /** What the page tells: how it goes, or how it ended. */
    static synchronized void told(Context c, String id, JSONObject a) {
        String t = cut(a.optString("title"), 120), x = cut(a.optString("text"), 300); if (a.has("good")) { if (!on) return; on = false; nas = id; where = a.optString("where"); if (!Status.front) end(c, t, x, a.optBoolean("good")); return; }
        title = t; text = x; chip = cut(a.optString("chip"), 12); pc = Math.max(-1, Math.min(100, a.optInt("pc", -1))); nas = id; where = a.optString("where"); heard = SystemClock.elapsedRealtime(); if (on) return; on = true; hidden = false; ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(END); TransferService.start(c);
    }
    private static String cut(String s, int n) { return s.length() > n ? s.substring(0, n) : s; }
    /** The page is gone, or has been silent for long: nobody leads the work any more. */
    static synchronized void gone(Context c) { if (!on) return; on = false; if (where.equals("file")) { end(c, title, Say.t("Polka закрыта, NAS продолжает сам"), true); return; } end(c, Say.t("Polka закрылась посреди работы"), Say.t("{0}. Чем закончилось, посмотрите на NAS", title), false); }
    static void check(Context c) { if (on && SystemClock.elapsedRealtime() - heard > QUIET) gone(c); }
    private static void end(Context c, String t, String x, boolean good) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(END, TransferService.builder(c, "doing", Say.t("Работы на NAS"), 3).setSmallIcon(good ? R.drawable.ic_ok : R.drawable.ic_note).setColor(good ? 0xFF2E9E6B : 0xFFD9480F).setContentTitle(t).setContentText(x).setStyle(new Notification.BigTextStyle().bigText(x)).setAutoCancel(true).setContentIntent(open(c)).build());
    }
    private static PendingIntent open(Context c) { String to = "{\"k\":\"doing\"}"; try { to = new JSONObject().put("k", "doing").put("p", where).put("nas", nas).toString(); } catch (JSONException e) { } return PendingIntent.getActivity(c, 30, new Intent(c, MainActivity.class).putExtra("goto", to), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
    static String told() { return title + pc + chip + text; }
    static Notification note(Context c) {
        Tally.Out o = new Tally.Out(); o.title = title; o.text = text; o.pc = pc; o.chip = chip;
        return Status.face(c, o, null).setContentIntent(open(c)).setDeleteIntent(PendingIntent.getBroadcast(c, 12, new Intent(c, Status.Stop.class).setAction("hideDoing"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
    }
}
