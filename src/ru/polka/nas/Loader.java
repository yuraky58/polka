// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** Watches ARC Control or RR Manager at work on the loader, so that the shade shows how far it is and how it ended even with Polka closed. Only looks: the work goes on by itself on the NAS. */
final class Loader {
    private static final int END = 8; private static final long GIVE_UP = 10 * 60000L, LONGEST = 2 * 3600000L;
    static volatile boolean on, hidden; private static volatile String nas = "", title = "", text = ""; private static volatile int pc = -1; private static Thread eye;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("loader", Context.MODE_PRIVATE); }
    private static String kind(Context c, String id) { try { return new JSONObject(WatchJob.prefs(c).getString("arc:" + id, "")).optString("kind"); } catch (JSONException e) { return ""; } }

    /** Called with every state the page reads: the first one that says "running" starts the watch, the last one ends it. */
    static void seen(Context c, String id, Syno s, JSONObject st) {
        int n = Arc.state(st); if (n == 1) { say(c, id, st); start(c, id, s); } else if (n > 1) over(c, id, st);
    }
    private static JSONObject state(Context c, String id, Syno s) throws IOException { if (!kind(c, id).equals("rr")) return s.arc("loaderUpdate.cgi?action=status", null); try { return Rr.status(Rr.run(s, new JSONObject().put("op", "state"), id)); } catch (JSONException e) { throw new IOException(e); } }
    private static void say(Context c, String id, JSONObject st) { title = Arc.job(st, kind(c, id)); text = Arc.step(st); pc = st.has("percent") ? Math.max(0, Math.min(100, st.optInt("percent"))) : -1; }
    private static synchronized void start(final Context app, final String id, final Syno s) {
        final Context c = app.getApplicationContext(); if (on) return; on = true; hidden = false; nas = id;
        prefs(c).edit().putString("nas", id).commit(); WatchJob.soon(c, 15 * 60000L); // if Android ends Polka meanwhile, that look tells how it ended
        TransferService.start(c);
        eye = new Thread("loader") { public void run() {
            long from = System.currentTimeMillis(), heard = from; int odd = 0;
            try { while (prefs(c).contains("nas")) {
                Thread.sleep(4000); if (!id.equals(prefs(c).getString("nas", ""))) return; long now = System.currentTimeMillis();
                try { JSONObject st = state(c, id, s); heard = now; int n = Arc.state(st); if (n == 1) { odd = 0; say(c, id, st); } else if (n > 1 || ++odd > 2) { over(c, id, st); return; } }
                catch (Exception e) { text = Say.t("Нет связи с NAS, ждём ответа"); }
                if (now - heard > GIVE_UP || now - from > LONGEST) { lost(c, id); return; }
            } } catch (InterruptedException e) { } finally { on = false; }
        } }; eye.start();
    }
    /** The person has left this NAS: no more questions to it, they would sign in again. The work itself goes on there. */
    static synchronized void forget(Context c, String id) { if (!id.equals(prefs(c).getString("nas", ""))) return; prefs(c).edit().clear().commit(); if (eye != null) eye.interrupt(); }
    /** Says how it ended, once. */
    private static synchronized void over(Context c, String id, JSONObject st) {
        if (!id.equals(prefs(c).getString("nas", ""))) return; prefs(c).edit().clear().commit(); if (Arc.state(st) < 2) return; // put away by hand
        String[] e = Arc.end(st, kind(c, id)); tell(c, id, e[0], e[1], Arc.state(st) == 2);
    }
    private static synchronized void lost(Context c, String id) { if (!prefs(c).contains("nas")) return; prefs(c).edit().clear().commit(); tell(c, id, Say.t("Чем закончилось обновление загрузчика, неизвестно"), Say.t("NAS не отвечает. Не выключайте его. Откройте Polka, когда он вернётся"), false); }
    private static void tell(Context c, String id, String t, String x, boolean good) {
        Said.add(Said.file(c.getFilesDir(), id), Collections.singletonList(t + ". " + x), "nas", System.currentTimeMillis());
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(END, TransferService.builder(c, "loader", Say.t("Обновление загрузчика"), 4).setSmallIcon(good ? R.drawable.ic_ok : R.drawable.ic_note).setColor(good ? 0xFF2E9E6B : 0xFFD9480F).setContentTitle(t).setContentText(x).setStyle(new Notification.BigTextStyle().bigText(x)).setAutoCancel(true).setContentIntent(open(c, id)).build());
    }
    /** From the regular look: Polka was not there when the work ended. */
    static void late(Context c, String id, Syno s) {
        if (on || !id.equals(prefs(c).getString("nas", ""))) return;
        try { JSONObject st = state(c, id, s); if (Arc.state(st) == 1) WatchJob.soon(c, 5 * 60000L); else over(c, id, st); } catch (IOException e) { WatchJob.soon(c, 10 * 60000L); }
    }
    private static PendingIntent open(Context c, String id) { String to = "{\"k\":\"loader\"}"; try { to = new JSONObject().put("k", "loader").put("nas", id).toString(); } catch (JSONException e) { } return PendingIntent.getActivity(c, 29, new Intent(c, MainActivity.class).putExtra("goto", to), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
    /** Changes only when there is something new to show. */
    static String told() { return title + pc + text; }
    static Notification note(Context c) {
        Tally.Out o = new Tally.Out(); o.title = title; o.text = text; o.pc = pc; o.chip = pc < 0 ? "" : pc + " %";
        return Status.face(c, o, null).setContentIntent(open(c, nas)).setDeleteIntent(PendingIntent.getBroadcast(c, 11, new Intent(c, Status.Stop.class).setAction("hideLoader"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
    }
}
