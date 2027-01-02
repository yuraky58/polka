// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** The list of known holes: names, words and versions where they are closed. Nothing in it is ever run. One copy comes with the app, a newer one is taken from GitHub when the person has agreed to it. No Android classes. */
final class Threats {
    static String URL = "https://raw.githubusercontent.com/yuraky58/polka/main/assets/threats.json"; static final int MAX = 128 << 10;
    static JSONObject ask() throws IOException, JSONException { byte[] b; try { b = Arc.read(URL, MAX); } catch (IOException e) { if (String.valueOf(e.getMessage()).startsWith("HTTP 4")) throw new IOException("NOLIST"); throw e; } try { return read(new String(b, "UTF-8")); } catch (JSONException e) { throw new IOException("BADLIST"); } }
    /** Only a list of the form that this version knows. */
    static JSONObject read(String s) throws IOException, JSONException {
        JSONObject o = new JSONObject(s); JSONArray l = o.optJSONArray("list"); if (o.optInt("v") != 1 || !o.optString("date").matches("20\\d\\d-[01]\\d-[0-3]\\d") || l == null || l.length() == 0 || l.length() > 200) throw new IOException("BADLIST");
        for (int i = 0; i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x == null || !x.optString("id").matches("[a-z0-9-]{1,40}") || !x.optString("lv").matches("bad|soso") || words(x, "ru") || words(x, "en") || x.optJSONArray("dsm") == null && x.optJSONArray("packs") == null) throw new IOException("BADLIST"); }
        return o;
    }
    private static boolean words(JSONObject x, String k) { JSONArray a = x.optJSONArray(k); return a == null || a.length() != 2 || a.optString(0).length() == 0 || a.optString(0).length() > 120 || a.optString(1).length() > 800; }
    private static int[] nums(String s) { String[] p = s.split("[._-]"); int[] n = new int[p.length]; for (int i = 0; i < n.length; i++) { Matcher m = Pattern.compile("^\\d{1,9}").matcher(p[i]); n[i] = m.find() ? Integer.parseInt(m.group()) : 0; } return n; }
    /** As many numbers as the fix names, as in threats.js (pkgCmp). */
    static int cmp(String have, String fix) { int[] a = nums(have), b = nums(fix); for (int i = 0; i < b.length; i++) { int x = i < a.length ? a[i] : 0; if (x != b[i]) return x < b[i] ? -1 : 1; } return 0; }
    private static int two(String v) { int[] n = nums(v); return n[0] * 100 + (n.length > 1 ? n[1] : 0); }
    private static String full(String v) { return v.split("\\.").length < 3 ? v + ".0" : v; }
    private static String dsm(JSONArray r) { return "DSM " + r.optString(0).replaceAll("^(\\d+\\.\\d+)\\.0$", "$1") + "-" + r.optInt(1) + (r.optInt(2) > 0 ? " Update " + r.optInt(2) : ""); }
    /** The row to go up to, or null when it is closed here or nothing is known about so old a DSM. The same rules as in threats.js (dsmHole). */
    private static JSONArray hole(String ver, int build, int up, JSONArray t) {
        List<JSONArray> rows = new ArrayList<JSONArray>(); for (int i = 0; i < t.length(); i++) if (t.optJSONArray(i) != null) rows.add(t.optJSONArray(i));
        Collections.sort(rows, new Comparator<JSONArray>() { public int compare(JSONArray a, JSONArray b) { return cmp(full(a.optString(0)), full(b.optString(0))); } });
        if (rows.isEmpty() || two(ver) < two(rows.get(0).optString(0))) return null;
        for (int i = 0; i < rows.size(); i++) { JSONArray r = rows.get(i); String v = full(r.optString(0)); int c = cmp(ver, v); if (c == 0) return build > r.optInt(1) || build == r.optInt(1) && up >= r.optInt(2) ? null : r; if (c < 0) return r; if (two(ver) == two(v) && (i + 1 == rows.size() || two(rows.get(i + 1).optString(0)) != two(v))) return null; }
        return null;
    }
    private static boolean later(JSONArray a, JSONArray b) { int c = cmp(full(a.optString(0)), full(b.optString(0))); return c > 0 || c == 0 && (a.optInt(1) > b.optInt(1) || a.optInt(1) == b.optInt(1) && a.optInt(2) > b.optInt(2)); }
    /** What to tell this NAS about: only the grave ones, only what is open here, each in a few calm words. firmware: as DSM writes it; own: its packages. */
    static Map<String, String> of(JSONObject list, String firmware, JSONArray own) throws IOException {
        Matcher m = Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)?)-(\\d{1,9})(?:-\\d+)?(?:.*?[Uu]pdate\\s*(\\d{1,6}))?").matcher(firmware == null ? "" : firmware); if (!m.find() || nums(m.group(1))[0] < 5) throw new IOException("JSON");
        String ver = full(m.group(1)); int build = Integer.parseInt(m.group(2)), up = m.group(3) == null ? 0 : Integer.parseInt(m.group(3)); Map<String, String> out = new LinkedHashMap<String, String>(); JSONArray l = list.optJSONArray("list");
        JSONArray top = null; int count = 0; /* one update closes them all, so DSM is told of once, and again only when a higher version is needed */
        for (int i = 0; i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (!"bad".equals(x.optString("lv"))) continue; String id = "thr:" + x.optString("id");
            if (x.optJSONArray("dsm") != null) { JSONArray r = hole(ver, build, up, x.optJSONArray("dsm")); if (r != null) { count++; if (top == null || later(r, top)) top = r; } }
            JSONArray ps = x.optJSONArray("packs"); if (ps != null && own != null) for (int j = 0; j < ps.length(); j++) { JSONObject p = ps.optJSONObject(j), fix = p == null ? null : p.optJSONObject("fix"); if (fix == null) continue;
                for (int k = 0; k < own.length(); k++) { JSONObject o = own.optJSONObject(k); if (o == null || !o.optString("id").equalsIgnoreCase(p.optString("id"))) continue; String best = null; for (Iterator<String> it = fix.keys(); it.hasNext(); ) { String v = it.next(); if (two(v) <= two(ver) && (best == null || two(v) > two(best))) best = v; } if (best == null) continue;
                    String to = fix.optString(best), title = o.optString("name").length() > 0 ? o.optString("name") : o.optString("id"); if (to.length() == 0) out.put(id + ":" + o.optString("id"), Say.t("Пакет {0} больше не исправляют, а дыра в нём известна. Если он не нужен, удалите его", title)); else if (cmp(o.optString("version"), to) < 0) out.put(id + ":" + o.optString("id"), Say.t("Есть важное исправление пакета {0}: обновите до {1}", title, to)); } } }
        if (top == null) return out; Map<String, String> all = new LinkedHashMap<String, String>(); all.put("thr:dsm:" + dsm(top), Say.t("Есть важное исправление DSM: обновите до {0} или новее. Закроет опасных дыр: {1}", dsm(top).substring(4), count)); all.putAll(out); return all;
    }
    /** The newer of the two; a kept copy that went bad is as if there were none. */
    static JSONObject newer(String own, String kept) throws IOException, JSONException { JSONObject a = read(own), b = null; if (kept != null) try { b = read(kept); } catch (IOException e) { } catch (JSONException e) { } return b != null && b.getString("date").compareTo(a.getString("date")) > 0 ? b : a; }
}
