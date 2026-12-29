// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.IOException;
import java.util.regex.*;
import org.json.*;

/** What GitHub says about the newest release of Polka. Only the number, the words and whether there is a file are taken from it: the addresses are made here. No Android classes. */
final class News {
    static String API = "https://api.github.com/repos/yuraky58/polka/releases/latest"; static final String HOME = "https://github.com/yuraky58/polka/releases";
    private static final Pattern TAG = Pattern.compile("Polka-(\\d{1,4}(?:\\.\\d{1,4}){1,3})");
    static JSONObject ask() throws IOException, JSONException { return read(new String(Arc.read(API, 512 << 10), "UTF-8")); }
    static JSONObject read(String json) throws IOException, JSONException {
        JSONObject o = new JSONObject(json); Matcher m = TAG.matcher(o.optString("tag_name")); if (!m.matches() || o.optBoolean("draft") || o.optBoolean("prerelease")) throw new IOException("BADNEWS"); String v = m.group(1), f = "Polka-" + v + ".apk"; boolean file = false; JSONArray l = o.optJSONArray("assets");
        for (int i = 0; l != null && i < l.length(); i++) if (l.optJSONObject(i) != null && f.equals(l.optJSONObject(i).optString("name"))) file = true;
        return new JSONObject().put("ver", v).put("text", words(part(o.optString("body"), Say.lang()))).put("page", HOME + "/tag/Polka-" + v).put("file", file ? HOME + "/download/Polka-" + v + "/" + f : JSONObject.NULL);
    }
    /** The notes are written in two languages, each under its own heading. Notes without such headings are taken whole. */
    static String part(String b, String lang) { String s = b.replace("\r", ""); Matcher m = Pattern.compile("(?ms)^#+ *(English|\u0420\u0443\u0441\u0441\u043a\u0438\u0439)[ \t]*$(.*?)(?=^#+ *(?:English|\u0420\u0443\u0441\u0441\u043a\u0438\u0439)[ \t]*$|\\z)").matcher(s); String any = null; while (m.find()) { if (m.group(1).equals("English") != lang.equals("ru")) return m.group(2); any = m.group(2); } return any == null ? s : any; }
    /** The description without the marks of Markdown and without the checksum. */
    static String words(String b) {
        String s = b.replace("\r", ""); int k = s.indexOf("SHA-256"); if (k >= 0) s = s.substring(0, k); s = s.replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "").replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1").replaceAll("(?m)^#+\\s*", "").replaceAll("(?m)^[-*]\\s+", "\u2022 ").replaceAll("[*`]", "").replaceAll("\n{3,}", "\n\n").trim(); return s.length() > 1500 ? s.substring(0, 1500) + "\u2026" : s;
    }
    /** 8.10 comes after 8.9, and 8.9.1 after 8.9. */
    static boolean newer(String a, String b) { String[] x = a.split("\\."), y = b.split("\\."); for (int i = 0; i < Math.max(x.length, y.length); i++) { int d = num(x, i) - num(y, i); if (d != 0) return d > 0; } return false; }
    private static int num(String[] s, int i) { try { return i < s.length ? Integer.parseInt(s[i]) : 0; } catch (NumberFormatException e) { return 0; } }
}
