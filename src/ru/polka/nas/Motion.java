// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** "Something moved": asks Surveillance Station how many recordings the cameras have made because they noticed something. Names of cameras go to the notification and nowhere else. */
final class Motion {
    static boolean on(Context c) { SharedPreferences p = WatchJob.prefs(c); return p.getBoolean("on", false) && p.getBoolean("cams", false); }
    static boolean often(Context c) { if (!on(c) || !WatchJob.prefs(c).getBoolean("camsOften", false)) return false; JSONArray l = new Store(c).list(); for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null && l.optJSONObject(i).has("pass")) return true; return false; } // signed out everywhere: nothing to ask
    /** Cameras that stay silent, by the number they have on their NAS. */
    static Set<String> mute(Context c, String nas) { return new HashSet<String>(WatchJob.prefs(c).getStringSet("camoff:" + nas, new HashSet<String>())); }
    static void mute(Context c, String nas, int cam, boolean off) { Set<String> s = mute(c, nas); if (off) s.add(String.valueOf(cam)); else s.remove(String.valueOf(cam)); WatchJob.prefs(c).edit().putStringSet("camoff:" + nas, s).apply(); }
    static void forget(Context c, String nas) { WatchJob.prefs(c).edit().remove("camoff:" + nas).remove("camat:" + nas).remove("camno:" + nas).apply(); }

    static synchronized void sweep(Context c) {
        if (!on(c)) return; Store store = new Store(c); JSONArray l = store.list();
        for (int i = 0; i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (o == null || !o.has("pass")) continue; try { look(c, store.syno(o.optString("id")), o); } catch (Exception e) { /* asked again next time, from the same moment on */ } }
    }
    private static void look(Context c, Syno s, JSONObject o) throws IOException, JSONException {
        String id = o.optString("id"); SharedPreferences p = WatchJob.prefs(c); long now = System.currentTimeMillis() / 1000, from = p.getLong("camat:" + id, 0);
        if (!s.has(Cams.CAM)) return; if (from == 0 || from > now || now - from > 86400) { p.edit().putLong("camat:" + id, now).apply(); return; } // the first time there is nothing to compare with
        JSONArray l = Cams.list(s); Set<String> off = mute(c, id); List<String> say = new ArrayList<String>(); JSONObject first = null;
        for (int i = 0; i < l.length(); i++) { JSONObject x = l.getJSONObject(i); if (off.contains(String.valueOf(x.getInt("id"))) || x.optInt("st") != 1) continue; int n;
            try { n = Cams.noticed(s, x.getInt("id"), from, now); } catch (Syno.ApiError e) { if (e.code == 105) continue; p.edit().putBoolean("camno:" + id, true).apply(); return; }
            if (n > 0) { say.add(x.getString("name") + (n > 1 ? Say.t(": записей {0}", n) : "")); if (first == null) first = x; } }
        p.edit().putLong("camat:" + id, now).remove("camno:" + id).apply(); if (say.isEmpty()) return; List<String> told = new ArrayList<String>(); for (String x : say) told.add(Say.t("Движение: {0}", x)); Said.add(Said.file(c.getFilesDir(), id), told, "cam", System.currentTimeMillis());
        StringBuilder t = new StringBuilder(); for (String x : say) t.append(t.length() > 0 ? "\n" : "").append(x); boolean one = say.size() == 1; JSONObject to = new JSONObject().put("k", one ? "cam" : "cams").put("p", one ? String.valueOf(first.getInt("id")) : "").put("n", one ? first.getString("name") : "").put("nas", id);
        // The time is said by the notification itself. On a locked screen Android hides the text if the person has chosen so.
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify("cams:" + id, 3, TransferService.builder(c, "cams", Say.t("Движение на камерах"), 4).setSmallIcon(R.drawable.ic_note).setContentTitle(one ? Say.t("Движение: {0}", say.get(0)) : Say.t("Движение на камерах: {0}", say.size())).setContentText(one ? null : t.toString().replace("\n", ", ")).setStyle(one ? null : new Notification.BigTextStyle().bigText(t)).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 0x3000 + (id.hashCode() & 0xFFF), new Intent(c, MainActivity.class).putExtra("goto", to.toString()), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
    }
}
