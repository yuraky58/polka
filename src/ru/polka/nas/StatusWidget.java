// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.util.*;
import android.view.View;
import android.widget.RemoteViews;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** Home screen widgets: from a ring of one cell to a full report. All of them are one widget: what it shows follows from its size, the entries of the list only start with different ones. */
public class StatusWidget extends AppWidgetProvider {
    public static final class Mini extends StatusWidget { } public static final class Strip extends StatusWidget { } public static final class Full extends StatusWidget { }
    private static final Class<?>[] ALL = { StatusWidget.class, Mini.class, Strip.class, Full.class };
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("widget", Context.MODE_PRIVATE); }
    static boolean any(Context c) { for (Class<?> k : ALL) if (AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, k)).length > 0) return true; return false; }
    @Override public void onEnabled(Context c) { WatchJob.schedule(c); WatchJob.soon(c, 0); }
    @Override public void onDisabled(Context c) { WatchJob.schedule(c); }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { draw(c); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { draw(c); }
    @Override public void onReceive(final Context c, Intent i) {
        String a = String.valueOf(i.getAction());
        if (a.equals("fresh")) { boolean net = ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetwork() != null; prefs(c).edit().putString("word", net ? Say.t("Обновляем") : Say.t("Нет сети")).putLong("wordAt", System.currentTimeMillis()).commit(); if (net) WatchJob.soon(c, 0); draw(c); }
        else if (a.equals("wake")) { final PendingResult r = goAsync(); new Thread() { public void run() { try { boolean ok = false; try { List<String> l = macs(c); if (!l.isEmpty()) { Wol.send(c, l); ok = true; } } catch (IOException e) { } catch (JSONException e) { } prefs(c).edit().putString("word", ok ? Say.t("Сигнал отправлен") : Say.t("Не вышло")).putLong("wordAt", System.currentTimeMillis()).commit(); draw(c); if (ok) WatchJob.soon(c, 90000); } finally { r.finish(); } } }.start(); }
        else super.onReceive(c, i);
    }
    private static List<String> macs(Context c) { Store s = new Store(c); JSONObject o = s.find(s.currentId()); JSONArray l = o == null ? null : o.optJSONArray("macs"); List<String> r = new ArrayList<String>(); for (int i = 0; l != null && i < l.length(); i++) r.add(l.optString(i)); return r; }

    static void report(Context c, String id, JSONObject st) {
        Past.add(Past.file(c.getFilesDir(), id), st, System.currentTimeMillis());
        try { prefs(c).edit().putString(id, Face.brief(st).put("time", System.currentTimeMillis()).toString()).apply(); } catch (JSONException e) { }
        WatchJob.prefs(c).edit().remove("miss:" + id).apply(); draw(c);
    }
    static void copies(Context c, String id, String line) { prefs(c).edit().putString("copy:" + id, line).apply(); }
    static void fans(Context c, String id, String line) { SharedPreferences p = prefs(c); if (line.equals(p.getString("fans:" + id, ""))) return; p.edit().putString("fans:" + id, line).apply(); draw(c); }
    /** Without ARC Control there is nobody to ask, so one refusal is enough for a day. */
    static void fans(Context c, String id, Syno s) { SharedPreferences p = prefs(c); if (System.currentTimeMillis() - p.getLong("nofan:" + id, 0) < 86400000L) return; try { fans(c, id, Face.fans(s.arc("getFanCurves.cgi", null))); } catch (Exception e) { if ("NOARC".equals(e.getMessage())) { p.edit().putLong("nofan:" + id, System.currentTimeMillis()).apply(); fans(c, id, ""); } } }
    private static void line(Context c, String key, String v) { SharedPreferences p = prefs(c); if (v.equals(p.getString(key, ""))) return; p.edit().putString(key, v).apply(); draw(c); }
    /** What the page has just read about the UPS or the external disks. The disks are never asked about from here: DSM wakes them to answer. */
    static void heard(Context c, String id, String api, JSONObject r) { if (api.equals("SYNO.Core.ExternalDevice.UPS") && r.has("status")) line(c, "ups:" + id, Face.ups(r)); else if (api.equals("SYNO.Core.ExternalDevice.Storage.USB")) line(c, "usb:" + id, Face.usb(r)); }
    static void ups(Context c, String id, Syno s) { try { line(c, "ups:" + id, Face.ups(s.call("SYNO.Core.ExternalDevice.UPS", 1, "get", new HashMap<String, String>()))); } catch (Syno.ApiError e) { line(c, "ups:" + id, ""); } catch (IOException e) { /* not known this time */ } }
    /** Lines kept in the language of before; what they say is asked for anew. */
    static void respeak(Context c) { SharedPreferences p = prefs(c); SharedPreferences.Editor e = p.edit(); for (String k : p.getAll().keySet()) if (k.equals("word") || k.matches("(copy|fans|nofan|ups|usb):.*")) e.remove(k); e.apply(); draw(c); }
    /** The look that was asked for is over. */
    static void settled(Context c) { if (Say.t("Обновляем").equals(prefs(c).getString("word", ""))) prefs(c).edit().remove("word").apply(); draw(c); }

    static void draw(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c); Look k = null;
        for (Class<?> p : ALL) for (int id : m.getAppWidgetIds(new ComponentName(c, p))) { if (k == null) k = new Look(c); try { m.updateAppWidget(id, sized(c, k, m.getAppWidgetOptions(id))); } catch (RuntimeException e) { /* a home screen that does not take it must not stop the transfers */ } }
    }
    /** Upright and lying phone, a folded and an unfolded one: the home screen picks the picture that fits. */
    private static RemoteViews sized(Context c, Look k, Bundle o) {
        @SuppressWarnings("unchecked") List<SizeF> l = o == null ? null : (List<SizeF>) o.get("appWidgetSizes");
        if (l != null && !l.isEmpty() && l.size() <= 8) try { Map<SizeF, RemoteViews> r = new HashMap<SizeF, RemoteViews>(); for (SizeF z : l) r.put(z, view(c, k, (int) z.getWidth(), (int) z.getHeight())); return RemoteViews.class.getConstructor(Map.class).newInstance(r); } catch (Exception e) { /* before Android 12 */ }
        int w = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT); if (w <= 0 || h <= 0) return view(c, k, 170, 170);
        return new RemoteViews(view(c, k, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)), view(c, k, w, h));
    }
    /** Everything there is to say, read once for all the widgets. */
    private static final class Look {
        String name, free, brief, state, time, label, shots = "", copy = "", fans = "", ups = "", usb = ""; boolean upsBad; boolean bad, gone, wake, copyBad; int pct = -1; JSONArray vols = new JSONArray(), disks = new JSONArray(); final Tally.Out going = Status.last;
        Look(Context c) {
            Store s = new Store(c); String id = s.currentId(); JSONObject n = s.find(id), o = null; SharedPreferences p = prefs(c); try { o = new JSONObject(p.getString(id, "")); } catch (JSONException e) { }
            name = n == null ? "Polka" : n.optString("name").length() > 0 ? n.optString("name") : n.optString("model").length() > 0 ? n.optString("model") : "NAS"; java.text.DateFormat f = android.text.format.DateFormat.getTimeFormat(c); gone = WatchJob.prefs(c).getInt("miss:" + id, 0) >= 2; wake = gone && !macs(c).isEmpty();
            if (o == null) { free = Say.t("Нет данных"); state = Say.t("Откройте Polka"); time = ""; label = Say.t("нет данных"); pct = 0; }
            else {
                double t = o.optDouble("total", 0), v = o.optDouble("free", 0); int b = o.optInt("bad"); long at = o.optLong("time"); boolean today = android.text.format.DateUtils.isToday(at); String when = f.format(new Date(at)); if (!today) when = new java.text.SimpleDateFormat("dd.MM", Locale.ROOT).format(new Date(at)) + ", " + when;
                free = Say.t("Свободно {0}", Tally.size(v)); pct = Face.used(t, v); time = when; bad = b > 0 || gone; brief = Tally.size(v); state = gone ? Say.t("NAS не отвечает") : b == 0 ? Say.t("Диски в порядке, до {0}°", o.optInt("hot")) : b == 1 ? o.optString("first") : Say.t("Замечаний: {0}", b); label = gone ? Say.t("нет связи") : b > 0 ? Face.notes(b) : Say.t("занято");
                if (o.has("vols")) vols = o.optJSONArray("vols"); if (o.has("disks")) disks = o.optJSONArray("disks");
            }
            if (going != null) { free = going.title; brief = Face.brief(going.title); pct = going.pc; state = going.text.length() > 0 ? going.text : Say.t("Начинаем"); label = going.end ? Say.t("готово") : going.down ? Say.t("скачивание") : Say.t("загрузка"); bad = false; }
            if (System.currentTimeMillis() - p.getLong("wordAt", 0) < 60000 && p.getString("word", "").length() > 0) time = p.getString("word", "");
            if (!gone) { fans = p.getString("fans:" + id, ""); usb = p.getString("usb:" + id, ""); String u = p.getString("ups:" + id, ""); if (u.length() > 1) { upsBad = u.charAt(0) == '!'; ups = u.substring(1); } } String y = p.getString("copy:" + id, ""); if (y.length() > 1) { copyBad = y.charAt(0) == '!'; copy = y.substring(1); }
            SharedPreferences b = Backup.prefs(c); if (b.getBoolean("on", false) && id != null && id.equals(b.getString("nas", ""))) { long at = b.getLong("last", 0); shots = b.getString("error", "").length() > 0 ? Say.t("Автозагрузка фото остановилась") : at == 0 ? Say.t("Автозагрузка фото включена") : Say.t("Фото проверены {0}, отправлено {1}", (android.text.format.DateUtils.isToday(at) ? Say.t("в {0}", f.format(new Date(at))) : new java.text.SimpleDateFormat("dd.MM", Locale.ROOT).format(new Date(at))), b.getInt("sent", 0)); }
        }
    }
    private static void show(RemoteViews v, int id, boolean on) { v.setViewVisibility(id, on ? View.VISIBLE : View.GONE); }
    /** One of two views, because the colours of the theme live in the layout and not here. */
    private static void two(RemoteViews v, int good, int bad, boolean b, String t) { show(v, good, !b); show(v, bad, b); v.setTextViewText(b ? bad : good, t); }
    private static void bar(RemoteViews v, int good, int bad, boolean b, int pc) { show(v, good, !b); show(v, bad, b); v.setProgressBar(b ? bad : good, 100, Math.max(0, pc), false); }
    private static PendingIntent open(Context c, int code, Intent i) { return PendingIntent.getActivity(c, code, i.setClass(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
    private static PendingIntent tell(Context c, int code, String a) { return PendingIntent.getBroadcast(c, code, new Intent(c, StatusWidget.class).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }

    private static RemoteViews view(Context c, Look k, int w, int h) {
        int kind = Face.kind(w, h); RemoteViews v = new RemoteViews(c.getPackageName(), kind == Face.MINI ? R.layout.w_mini : kind == Face.STRIP ? R.layout.w_strip : R.layout.w_big); boolean go = k.going != null, full = !go && k.pct >= 90;
        v.setOnClickPendingIntent(R.id.w_root, open(c, 3, new Intent().putExtra("tab", go ? "transfers" : "nas")));
        if (kind != Face.BIG) { bar(v, R.id.w_ring, R.id.w_ring2, full || k.bad, k.pct); v.setTextViewText(R.id.w_pct, k.pct < 0 ? "…" : k.pct + "%"); }
        if (kind == Face.MINI) { two(v, R.id.w_label, R.id.w_label2, k.bad, k.label); if (h < 92) { show(v, R.id.w_label, false); show(v, R.id.w_label2, false); } v.setContentDescription(R.id.w_root, k.name + ": " + k.free + ". " + k.state); return v; }
        v.setOnClickPendingIntent(R.id.w_free, go ? open(c, 3, new Intent().putExtra("tab", "transfers")) : open(c, 27, new Intent().putExtra("goto", "{\"k\":\"space\"}")));
        v.setTextViewText(R.id.w_name, k.name); v.setTextViewText(R.id.w_time, k.time); v.setTextViewText(R.id.w_free, k.free); two(v, R.id.w_state, R.id.w_state2, k.bad, k.state); v.setContentDescription(R.id.w_fresh, Say.t("Обновить")); v.setOnClickPendingIntent(R.id.w_fresh, tell(c, 21, "fresh"));
        if (kind == Face.STRIP && w < 260) { // two cells: no room for whole phrases
            show(v, R.id.w_fresh, false); if (k.brief != null) v.setTextViewText(R.id.w_free, k.brief); if (k.brief != null && !go) two(v, R.id.w_state, R.id.w_state2, k.bad, k.bad ? k.label : Say.t("свободно")); } else show(v, R.id.w_fresh, true);
        if (kind == Face.BIG && go && w < 300) v.setTextViewText(R.id.w_free, k.brief);
        boolean buttons = w >= 300; if (kind == Face.BIG) buttons = big(c, v, k, w, h, full);
        show(v, R.id.w_btns, buttons); if (!buttons) return v; show(v, R.id.w_wake, k.wake); show(v, kind == Face.BIG ? R.id.w_note : R.id.w_up, !k.wake);
        v.setContentDescription(R.id.w_photo, Say.t("Фото")); v.setContentDescription(R.id.w_up, Say.t("Загрузить")); v.setContentDescription(R.id.w_wake, Say.t("Разбудить NAS"));
        v.setOnClickPendingIntent(R.id.w_photo, open(c, 22, new Intent().putExtra("tab", "photos"))); v.setOnClickPendingIntent(R.id.w_up, open(c, 23, new Intent().putExtra("goto", "{\"k\":\"up\"}"))); v.setOnClickPendingIntent(R.id.w_wake, tell(c, 24, "wake"));
        if (kind == Face.BIG) { v.setTextViewText(R.id.w_files_t, Say.t("Файлы")); v.setTextViewText(R.id.w_photos_t, Say.t("Фото")); v.setTextViewText(R.id.w_up_t, Say.t("Загрузить")); v.setTextViewText(R.id.w_note_t, Say.t("Заметки")); v.setTextViewText(R.id.w_wake_t, Say.t("Разбудить")); v.setOnClickPendingIntent(R.id.w_files, open(c, 25, new Intent().putExtra("tab", "files"))); v.setOnClickPendingIntent(R.id.w_note, open(c, 26, new Intent().putExtra("tab", "notes"))); }
        return v;
    }
    private static boolean big(Context c, RemoteViews v, Look k, int w, int h, boolean full) {
        String p = c.getPackageName(); Face.Fit f = Face.fit(w, h, k.state.length(), k.going != null ? 0 : k.vols.length(), k.disks.length(), k.ups.length() > 0, k.fans.length() > 0, k.usb.length() > 0, k.shots.length() > 0, k.copy.length() > 0);
        v.setTextViewTextSize(R.id.w_free, TypedValue.COMPLEX_UNIT_SP, k.going != null ? w < 230 ? 15 : 17 : w < 190 ? 17 : 22);
        show(v, R.id.w_total, !f.vols); bar(v, R.id.w_bar, R.id.w_bar2, full, k.pct); show(v, R.id.w_vols, f.vols); show(v, R.id.w_disks, f.rows > 0); show(v, R.id.w_ups, false); show(v, R.id.w_ups2, false); if (f.ups) two(v, R.id.w_ups, R.id.w_ups2, k.upsBad, k.ups); show(v, R.id.w_usb, f.usb); if (f.usb) v.setTextViewText(R.id.w_usb, k.usb); show(v, R.id.w_fans, f.fans); show(v, R.id.w_shots, f.shots); show(v, R.id.w_copy, false); show(v, R.id.w_copy2, false);
        if (f.vols) { v.removeAllViews(R.id.w_vols); for (int i = 0; i < k.vols.length(); i++) { JSONObject x = k.vols.optJSONObject(i); int u = Face.used(x.optDouble("t"), x.optDouble("f")); RemoteViews r = new RemoteViews(p, u >= 90 ? R.layout.w_vol2 : R.layout.w_vol); r.setTextViewText(R.id.v_name, x.optString("n")); r.setProgressBar(R.id.v_bar, 100, u, false); r.setTextViewText(R.id.v_free, Tally.size(x.optDouble("f"))); v.addView(R.id.w_vols, r); } }
        if (f.rows > 0) {
            v.removeAllViews(R.id.w_disks); int n = k.disks.length(), cols = Math.min(f.cols, (n + f.rows - 1) / f.rows);
            for (int i = 0; i < f.rows; i++) { RemoteViews r = new RemoteViews(p, R.layout.w_row); for (int j = 0; j < cols; j++) { JSONObject x = k.disks.optJSONObject(i * cols + j); if (x == null) { r.addView(R.id.d_row, new RemoteViews(p, R.layout.w_gap)); continue; } int s = x.optInt("s"), t = x.optInt("t"); RemoteViews d = new RemoteViews(p, s == 2 ? R.layout.w_disk2 : s == 1 ? R.layout.w_disk1 : R.layout.w_disk); d.setTextViewText(R.id.d_temp, t > 0 ? t + "°" : "–"); d.setTextViewText(R.id.d_name, x.optString("n")); r.addView(R.id.d_row, d); } v.addView(R.id.w_disks, r); }
        }
        if (f.fans) { v.setTextViewText(R.id.w_fans, k.fans); v.setOnClickPendingIntent(R.id.w_fans, open(c, 28, new Intent().putExtra("goto", "{\"k\":\"fans\"}"))); }
        if (f.shots) v.setTextViewText(R.id.w_shots, k.shots); if (f.copy) two(v, R.id.w_copy, R.id.w_copy2, k.copyBad, k.copy); return f.buttons;
    }
}
