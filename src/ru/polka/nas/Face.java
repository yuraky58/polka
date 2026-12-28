// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import org.json.*;

/** What of the state of the NAS fits into a widget of a given size. Pure Java. */
final class Face {
    static final int MINI = 0, STRIP = 1, BIG = 2;
    /** Sizes in dp. */
    static int kind(int w, int h) { return h < 130 ? w < 140 ? MINI : STRIP : w < 100 ? MINI : BIG; }
    /** How the height of a big one is shared out: the most useful first. */
    static final class Fit { boolean vols, buttons, ups, fans, usb, shots, copy; int rows, cols, lines; }
    static Fit fit(int w, int h, int text, int vols, int disks, boolean ups, boolean fans, boolean usb, boolean shots, boolean copy) {
        Fit f = new Fit(); f.lines = text * 6.6 > w - 28 ? 2 : 1; f.cols = w < 230 ? 4 : w < 420 ? 7 : 10; int left = h - 28 - 20 - 32 - 24 - 16 * f.lines;
        if (vols > 1 && vols <= 4 && left >= vols * 22 - 8) { f.vols = true; left -= vols * 22 - 8; }
        if (w >= 200 && left >= 58) { f.buttons = true; left -= 58; }
        int r = (disks + f.cols - 1) / f.cols; if (disks > 0 && left >= r * 44 + 8) { f.rows = r; left -= r * 44 + 8; }
        if (ups && left >= 21) { f.ups = true; left -= 21; } if (fans && left >= 21) { f.fans = true; left -= 21; } if (usb && left >= 21) { f.usb = true; left -= 21; } if (shots && left >= 21) { f.shots = true; left -= 21; } if (copy && left >= 21) f.copy = true; return f;
    }
    /** "Drive 10" is 10, "M.2 Drive 1" is M1, "Drive 3 (DX517-1)" is 3. */
    static String number(String name, String id) { String n = name.replaceFirst("(?i)m\\.2", "").replaceFirst("^\\D*(\\d+).*$", "$1"); if (!n.matches("\\d+")) n = "?"; return ((name + id).toLowerCase(Locale.ROOT).matches(".*(m\\.2|nvme|nvc).*") ? "M" : "") + n; }
    /** The part of the disk report that widgets show. */
    static JSONObject brief(JSONObject st) throws JSONException {
        JSONArray v = st.optJSONArray("volumes"), d = st.optJSONArray("disks"), vs = new JSONArray(), ds = new JSONArray(); double free = 0, total = 0; int hot = 0; Map<String, String> bad = Health.of(st, 55);
        for (int i = 0; v != null && i < v.length(); i++) { JSONObject x = v.optJSONObject(i), z = x == null ? null : x.optJSONObject("size"); if (z == null) continue; double t = z.optDouble("total", 0), f = t - z.optDouble("used", 0); total += t; free += f; vs.put(new JSONObject().put("n", x.optString("vol_path", x.optString("id")).replaceFirst("^/?volume_?", Say.t("Том "))).put("t", t).put("f", f)); }
        for (int i = 0; d != null && i < d.length(); i++) {
            JSONObject x = d.optJSONObject(i); if (x == null) continue; int t = x.optInt("temp"), s = 0; hot = Math.max(hot, t); String id = x.optString("id");
            for (String k : bad.keySet()) if (k.startsWith("disk:" + id + ":") || k.startsWith("smart:" + id + ":")) s = 2; else if (k.equals("hot:" + id) && s == 0) s = 1;
            ds.put(new JSONObject().put("n", number(x.optString("name", id), id)).put("t", t).put("s", s));
        }
        return new JSONObject().put("free", free).put("total", total).put("hot", hot).put("bad", bad.size()).put("first", bad.isEmpty() ? "" : bad.values().iterator().next()).put("vols", vs).put("disks", ds);
    }
    /** "Загрузка на NAS: 3 из 10" is "Загрузка 3 из 10" where there is little room. */
    static String brief(String title) { return title.replace(Say.t(" на NAS: "), " ").replaceFirst(": ", " "); }
    /** How fast the fans turn, by ARC Control: DSM itself tells only the mode. A header with nothing on it reads 0. */
    static String fans(JSONObject o) {
        JSONArray a = o.optJSONArray("fans"); List<Integer> l = new ArrayList<Integer>(); for (int i = 0; a != null && i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x != null && x.optInt("rpm") > 0) l.add(x.optInt("rpm")); }
        int n = l.size(); if (n == 0) return ""; StringBuilder b = new StringBuilder(n == 1 ? Say.t("Вентилятор: ") : Say.t("Вентиляторы: ")); if (n > 4) b.append(Say.t("от ")).append(Collections.min(l)).append(Say.t(" до ")).append(Collections.max(l)); else for (int i = 0; i < n; i++) b.append(i == 0 ? "" : i == n - 1 ? Say.t(" и ") : ", ").append(l.get(i)); return b.append(Say.t(" об/мин")).toString();
    }
    /** The UPS in one line. It starts with "!" when the mains is gone, otherwise with a space; nothing when there is no UPS. */
    static String ups(JSONObject u) {
        int c = u.optInt("charge"), r = u.optInt("runtime") / 60; if (!u.optBoolean("enable", true) || !u.optBoolean("usb_ups_connect") && c <= 0 && u.optString("model").trim().isEmpty()) return "";
        String s = u.optString("status").toLowerCase(Locale.ROOT); boolean bad = s.matches(".*(batt|_ob|_lb|discharg).*"); StringBuilder b = new StringBuilder(bad ? Say.t("!ИБП: нет сети") : s.matches(".*(online|_ol|line).*") ? Say.t(" ИБП: от сети") : Say.t(" ИБП:"));
        if (c > 0) b.append(b.charAt(b.length() - 1) == ':' ? Say.t(" заряд ") : Say.t(", заряд ")).append(c).append(" %"); if (r > 0) b.append(b.charAt(b.length() - 1) == ':' ? " " : ", ").append(r >= 60 ? Say.t("{0} ч{1}", r / 60, (r % 60 > 0 ? Say.t(" {0} мин", r % 60) : "")) : Say.t("{0} мин", r)); return b.charAt(b.length() - 1) == ':' ? Say.t(" ИБП подключён") : b.toString();
    }
    /** External disks in one line, from the answers about USB and eSATA. */
    static String usb(JSONObject o) {
        JSONArray l = o.optJSONArray("devices"); int n = 0; double free = 0; boolean known = true; String name = "";
        for (int i = 0; l != null && i < l.length(); i++) { JSONObject d = l.optJSONObject(i); if (d == null) continue; n++; name = d.optString("dev_title").trim(); JSONArray p = d.optJSONArray("partitions"); if (p == null || p.length() == 0) known = false;
            for (int j = 0; p != null && j < p.length(); j++) { JSONObject x = p.optJSONObject(j); if (x == null || x.isNull("used_size_mb") || x.optDouble("total_size_mb", 0) <= 0) known = false; else free += (x.optDouble("total_size_mb") - x.optDouble("used_size_mb", 0)) * 1048576; } }
        return n == 0 ? "" : (n > 1 ? Say.t("Внешние диски: {0}", n) : name.isEmpty() ? Say.t("Внешний диск") : name) + (known ? Say.t(", свободно {0}", Tally.size(free)) : "");
    }
    static int used(double total, double free) { return total > 0 ? (int) Math.round((total - free) / total * 100) : 0; }
    static String notes(int n) { return Say.n(n, "{0} замечание|{0} замечания|{0} замечаний"); }
}
