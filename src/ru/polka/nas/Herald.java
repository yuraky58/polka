// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** Brings the notifications of DSM itself to the shade of the phone. The push of Synology goes through its servers to its own apps only, so Polka asks the NAS. */
final class Herald {
    private static final String API = "SYNO.Core.DSMNotify";
    static boolean on(Context c) { SharedPreferences p = WatchJob.prefs(c); return p.getBoolean("on", false) && p.getBoolean("dsm", true); }
    static boolean often(Context c) { if (!on(c) || !WatchJob.prefs(c).getBoolean("often", false)) return false; JSONArray l = new Store(c).list(); for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null && l.optJSONObject(i).has("pass")) return true; return false; }

    /** Returns how many were shown. */
    static synchronized int sweep(Context c) {
        if (!on(c)) return 0; int n = 0; Store store = new Store(c); JSONArray l = store.list();
        for (int i = 0; i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (o == null || !o.has("pass")) continue; try { n += look(c, store.syno(o.optString("id")), o); } catch (Exception e) { /* asked again next time, from the same moment on */ } }
        return n;
    }
    private static int look(Context c, Syno s, JSONObject o) throws IOException, JSONException {
        String id = o.optString("id"), at = "note:at:" + id; SharedPreferences p = WatchJob.prefs(c); if (!s.has(API)) return 0;
        JSONArray items = s.data(API, 1, "notify", new JSONObject().put("action", "load"), false).optJSONArray("items"); long last = p.getLong(at, -1), top = Note.newest(items);
        if (last < 0) { p.edit().putLong(at, top).apply(); return 0; } // what was there before is not news
        List<JSONObject> l = Note.after(items, last); if (l.isEmpty()) return 0;
        List<JSONObject> few = l.size() > Note.MOST ? l.subList(l.size() - Note.MOST, l.size()) : l; Map<String, String> tpl = texts(p, s, few), words = new HashMap<String, String>();
        words.put("dsm:volume:volume_storage_pool", Say.t("Пул")); words.put("dsm:volume:volume_disk", Say.t("Диск")); words.put("dsm:volume:volume", Say.t("Том"));
        StringBuilder t = new StringBuilder(); String first = ""; for (int i = few.size() - 1; i >= 0; i--) { String x = Note.text(few.get(i), tpl.get(few.get(i).optString("title")), words); if (first.length() == 0) first = x; t.append(t.length() > 0 ? "\n" : "").append(x); }
        if (l.size() > few.size()) t.append("\n").append(Say.t("И ещё {0}", l.size() - few.size()));
        p.edit().putLong(at, top).apply(); String name = o.optString("name").length() > 0 ? o.optString("name") : o.optString("model", "NAS"); JSONObject to = new JSONObject().put("k", "said").put("nas", id);
        // Its own place for every batch: a new one must not wipe an old one that has not been read.
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify("note:" + id, (int) (top % 1000000007L), TransferService.builder(c, "dsm", Say.t("Уведомления DSM"), 4).setSmallIcon(R.drawable.ic_note).setContentTitle(name).setContentText(first).setStyle(new Notification.BigTextStyle().bigText(t)).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 0x5000 + (id.hashCode() & 0xFFF), new Intent(c, MainActivity.class).putExtra("goto", to.toString()), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        return l.size();
    }
    /** The texts for these keys: from the phone, then the table of DSM, then that of the package that has sent the notification. */
    private static Map<String, String> texts(SharedPreferences p, Syno s, List<JSONObject> l) {
        boolean ru = Say.lang().equals("ru"); String at = "note:tpl:" + (ru ? "rus" : "enu"); JSONObject kept; try { kept = new JSONObject(p.getString(at, "{}")); } catch (JSONException e) { kept = new JSONObject(); } if (kept.length() > 200) kept = new JSONObject();
        Map<String, String> r = new HashMap<String, String>(); List<JSONObject> need = new ArrayList<JSONObject>(); for (JSONObject x : l) { String k = x.optString("title"); if (kept.has(k)) r.put(k, kept.optString(k)); else if (Note.own(x).length() == 0) need.add(x); } if (need.isEmpty()) return r;
        try {
            List<String> from = new ArrayList<String>(); from.add("dsm"); read(s, "dsm", ru ? "rus" : "enu", need, r, kept);
            if (!need.isEmpty()) { JSONArray pk = s.data("SYNO.Core.Package", 2, "list", new JSONObject().put("additional", new JSONArray().put("dsm_apps")), false).optJSONArray("packages"); for (JSONObject x : new ArrayList<JSONObject>(need)) { String w = Note.sender(x, pk); if (w.length() > 0 && !from.contains(w)) { from.add(w); read(s, w, ru ? "rus" : "enu", need, r, kept); } } }
            if (ru) for (String w : from) if (!need.isEmpty()) read(s, w, "enu", need, r, kept);
        } catch (IOException e) { /* the key itself is better than silence */ } catch (JSONException e) { }
        p.edit().putString(at, kept.toString()).apply(); return r;
    }
    private static void read(Syno s, String pkg, String lang, List<JSONObject> need, Map<String, String> r, JSONObject kept) throws IOException, JSONException {
        JSONObject t; try { t = s.data(API + ".Strings", 1, "get", new JSONObject().put("pkgName", pkg).put("lang", lang), false); } catch (Syno.ApiError e) { return; }
        for (Iterator<JSONObject> i = need.iterator(); i.hasNext(); ) { String k = i.next().optString("title"); JSONObject x = t.optJSONObject(k); String m = x == null ? "" : x.optString("msg"); if (m.length() > 0) { r.put(k, m); kept.put(k, m); i.remove(); } }
    }
}
