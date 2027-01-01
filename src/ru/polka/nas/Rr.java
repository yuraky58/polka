// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** The RR loader through its package, RR Manager. Only the works named here; the settings of the loader never reach the page, for they hold the serial number and the network addresses. Pure Java. */
final class Rr {
    private static final String NAME = "[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}", LINE = "\\s*(#.*)?|(\\s*)(\"[^\"]+\"|'[^']+'|[^\\s\"'#:\\-][^\"':]*):(\\s+(\"[^\"]*\"|'[^']*'|[^\"'\\s][^\"]*))?\\s*|\\s*-\\s.*";
    /** What an add-on was told when it was switched off: switched on again in the same run of Polka, it gets its words back. */
    private static final Map<String, String> KEPT = Collections.synchronizedMap(new HashMap<String, String>());
    private static final Object ONE = new Object(); // every question mounts the disk of the loader, two at once would be in each other's way

    static JSONObject run(Syno s, JSONObject a, String nas) throws IOException, JSONException {
        String op = a.getString("op"), lang = a.optString("lang", "ru"); if (op.equals("open")) return new JSONObject().put("open", s.rrOpen());
        synchronized (ONE) {
            if (op.equals("state")) return brief(s.rr("overview", null, lang));
            if (op.equals("log")) return new JSONObject().put("text", s.rr("log", null, lang).optString("log"));
            if (op.equals("list")) { String k = kind(a); JSONObject r = free(s.rr(k, null, lang)); JSONArray l = r.optJSONArray("items"); if (l == null) l = new JSONArray(); Map<String, String> has = words(config(s), k); for (int i = 0; i < l.length(); i++) { JSONObject o = l.getJSONObject(i); String w = has.get(o.optString("name")); if (w != null && w.length() > 0) o.put("words", true); } return new JSONObject().put("items", l); }
            if (op.equals("set")) return set(s, kind(a), a.getString("name"), a.getBoolean("on"), nas);
            if (op.equals("update") || op.equals("self")) { Map<String, String> p = new HashMap<String, String>(); JSONObject r = free(s.rr(op.equals("self") ? "start-rrm-update-online" : "start-rr-update-online", p, lang)); return new JSONObject().put("to", r.optString("latestVersion")); }
        }
        throw new Syno.ApiError(102, "RR");
    }
    private static String kind(JSONObject a) throws JSONException { String k = a.getString("kind"); if (!k.equals("addons") && !k.equals("modules")) throw new JSONException("kind"); return k; }
    /** "Busy" comes with "ok": nothing has been done then. */
    private static JSONObject free(JSONObject r) throws IOException { if (r.optBoolean("busy") || r.optBoolean("retry")) throw new IOException("RR busy"); return r; }

    /** What the page needs to know, without the serial number and the network addresses. */
    static JSONObject brief(JSONObject r) throws JSONException {
        JSONObject b = r.optJSONObject("boot"), h = r.optJSONObject("hardware"); if (b == null) b = new JSONObject(); if (h == null) h = new JSONObject(); String st = r.optString("updateState", "idle"); boolean run = r.optBoolean("updateRunning"), self = r.optString("updateMessage").matches("(?is).*(RR Manager|rr-manager|\\.spk).*"); // the package renewing itself, not the loader
        return new JSONObject().put("self", self).put("version", known(r.optString("currentVersion"))).put("pkg", r.optString("currentPackageVersion")).put("running", run).put("state", run ? "running" : st.equals("running") || st.equals("queued") ? "cut" : st.equals("success") && self ? "idle" : st.equals("reboot-required") || st.equals("success") ? "pending-reboot" : st).put("message", r.optString("updateMessage"))
            .put("mount", b.optString("mountStatus")).put("mountSay", b.optString("mountMessage")).put("model", known(b.optString("model"))).put("dsm", known(b.optString("version"))).put("kernel", known(b.optString("kernel"))).put("lkm", known(b.optString("lkm"))).put("type", known(b.optString("bootType"))).put("cpu", known(h.optString("cpuModel"))).put("firmware", known(h.optString("firmwareMode")));
    }
    private static String known(String s) { return s.equals("unknown") ? "" : s.replaceFirst("^[vV](?=\\d)", ""); }
    /** In the words of ARC Control, so that one watch serves both. */
    static JSONObject status(JSONObject b) throws JSONException { String s = b.optBoolean("self") ? "idle" : b.optString("state"); return new JSONObject().put("job", "update").put("status", s.equals("running") ? "running" : s.equals("failed") || s.equals("cut") ? "error" : s.equals("pending-reboot") ? "success" : "idle").put(s.equals("failed") ? "error" : "message", say(b.optString("message"))); }
    private static String say(String m) {
        if (m.startsWith("Downloading")) return Say.t("Скачивается новая версия"); if (m.startsWith("Preparing") || m.startsWith("Queued")) return Say.t("Подготовка"); if (m.startsWith("Applying")) return Say.t("Записывается на диск загрузчика"); if (m.startsWith("Failed to download")) return Say.t("Не удалось скачать"); return m.startsWith("RR update failed") ? "" : m;
    }

    // ---- the settings of the loader
    static String config(Syno s) throws IOException {
        Map<String, String> p = new HashMap<String, String>(); p.put("file", "user-config"); String t = free(s.rr("read", p, null)).optString("content"); if (!Pattern.compile("(?m)^model:").matcher(t).find()) throw new IOException("RR odd"); return t;
    }
    /** Names of a section with what each was told. */
    static Map<String, String> words(String t, String section) { Map<String, String> r = new LinkedHashMap<String, String>(); boolean in = false; for (String l : t.split("\n", -1)) { if (l.matches("\\S.*")) { in = l.startsWith(section + ":"); continue; } Matcher m = Pattern.compile("\\s+(?:\"([^\"]+)\"|'([^']+)'|([^\\s\"':][^:]*)):\\s*(.*?)\\s*").matcher(l); if (in && m.matches()) r.put(m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3), m.group(4).replaceAll("^([\"'])(.*)\\1$", "$2")); } return r; }
    /** Changes one line and leaves every other as it is. The package's own way writes the whole section anew and loses what the add-ons were told. Anything unusual in the file is a reason to refuse. */
    static String with(String t, String section, String name, boolean on, String value) throws IOException {
        if (!name.matches(NAME) || t.indexOf('\\') >= 0 || t.indexOf('\t') >= 0) throw new IOException("RR odd"); List<String> l = new ArrayList<String>(Arrays.asList(t.replaceAll("\\s+$", "").split("\n", -1))); int at = -1;
        for (int i = 0; i < l.size(); i++) { String x = l.get(i); if (!x.matches(LINE)) throw new IOException("RR odd"); if (x.startsWith(section + ":")) { if (at >= 0 || !x.matches(section + ":\\s*(\\{\\s*\\})?\\s*")) throw new IOException("RR odd"); at = i; } }
        if (at < 0) throw new IOException("RR odd"); int end = at + 1, mine = -1; String pad = null; while (end < l.size() && !l.get(end).matches("\\S.*")) { String x = l.get(end); if (x.trim().length() > 0 && !x.trim().startsWith("#")) { String p = x.replaceAll("\\S.*", ""); if (pad == null) pad = p; if (!p.equals(pad) || x.trim().startsWith("- ")) throw new IOException("RR odd"); String k = x.trim().replaceFirst("^(\"[^\"]+\"|'[^']+'|[^:]+):.*$", "$1").replaceAll("^[\"']|[\"']$", ""); if (k.equals(name)) { if (mine >= 0) throw new IOException("RR odd"); mine = end; } } end++; }
        if (on == mine >= 0) return t; boolean empty = pad == null;
        if (on) { if (empty) { l.set(at, section + ":"); pad = "  "; } l.add(at + 1, pad + "\"" + name + "\": " + (value == null || value.length() == 0 ? "\"\"" : value)); }
        else { l.remove(mine); boolean left = false; for (int i = at + 1; i < end - 1; i++) if (l.get(i).trim().length() > 0 && !l.get(i).trim().startsWith("#")) left = true; if (!left) l.set(at, section + ": {}"); }
        StringBuilder b = new StringBuilder(); for (String x : l) b.append(x).append('\n'); return b.toString();
    }
    /** What stands after the name, as it is written. */
    private static String raw(String t, String section, String name) { boolean in = false; for (String x : t.split("\n", -1)) { if (x.matches("\\S.*")) { in = x.startsWith(section + ":"); continue; } Matcher m = Pattern.compile("\\s+[\"']?" + Pattern.quote(name) + "[\"']?:\\s*(.*?)\\s*").matcher(x); if (in && m.matches()) return m.group(1); } return ""; }
    private static String bare(String t) { return t.replaceAll("\\s+$", ""); }
    /** Read, change one line, write, read again: what has not arrived as it was sent is told at once. The package keeps a copy of the former file. */
    private static JSONObject set(Syno s, String section, String name, boolean on, String nas) throws IOException, JSONException {
        String was = config(s), key = nas + "/" + section + "/" + name, now = with(was, section, name, on, on ? KEPT.get(key) : null); if (bare(now).equals(bare(was))) return new JSONObject().put("same", true); if (!on) KEPT.put(key, raw(was, section, name));
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("file", "user-config"); p.put("content", now); free(s.rr("write", p, null));
        if (!bare(config(s)).equals(bare(now))) throw new IOException("RR differs"); return new JSONObject().put("same", false);
    }
    /** As the package reads it: by turning each %XX into a byte. So everything but letters, digits and the plainest signs goes as %XX. */
    static String form(Map<String, String> p) throws IOException { StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : p.entrySet()) { if (b.length() > 0) b.append('&'); b.append(e.getKey()).append('='); for (byte c : e.getValue().getBytes("UTF-8")) if (c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z') b.append((char) c); else b.append(String.format(Locale.ROOT, "%%%02X", c & 255)); } return b.toString(); }
}
