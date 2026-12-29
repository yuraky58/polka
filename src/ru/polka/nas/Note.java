// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** The notifications of DSM itself in words. DSM sends a key and values, the text for the key lies in its tables. Pure Java. */
final class Note {
    static final int MOST = 5;
    /** Those after the moment, the oldest first. */
    static List<JSONObject> after(JSONArray items, long last) {
        List<JSONObject> r = new ArrayList<JSONObject>(); for (int i = 0; items != null && i < items.length(); i++) { JSONObject x = items.optJSONObject(i); if (x != null && x.optString("title").length() > 0 && x.optLong("time") > last) r.add(x); }
        Collections.sort(r, new Comparator<JSONObject>() { public int compare(JSONObject a, JSONObject b) { return Long.compare(a.optLong("time"), b.optLong("time")); } }); return r;
    }
    static long newest(JSONArray items) { long t = 0; for (int i = 0; items != null && i < items.length(); i++) if (items.optJSONObject(i) != null) t = Math.max(t, items.optJSONObject(i).optLong("time")); return t; }
    static JSONObject vals(JSONObject x) { JSONArray m = x.optJSONArray("msg"); try { return new JSONObject(m == null ? "" : m.optString(0)); } catch (JSONException e) { return new JSONObject(); } }
    /** The loader ARC says everything in a value, a script may say it in plain words: no table is needed then. */
    static String own(JSONObject x) {
        JSONObject v = vals(x); if (x.optString("title").startsWith("arc_notify")) { String s = v.optString("%NOTIFICATION%", v.optString("%SUBJECT%")); if (s.length() > 0) return clean(s.replace("\\n", " ")); }
        JSONArray m = x.optJSONArray("msg"); StringBuilder t = new StringBuilder(); for (int i = 0; m != null && i < m.length(); i++) { String s = m.optString(i).trim(); if (s.length() > 0 && !s.startsWith("{") && !s.startsWith("[")) t.append(t.length() > 0 ? " " : "").append(s); } return clean(t.toString());
    }
    /** @param tpl the text of DSM for the key, or null when it has none; words: keys of DSM that stand in values */
    static String text(JSONObject x, String tpl, Map<String, String> words) {
        JSONObject v = vals(x); if (tpl != null && tpl.length() > 0) return clean(fill(tpl, v, words, 0));
        String own = own(x); if (own.length() > 0) return own; String key = x.optString("title");
        StringBuilder t = new StringBuilder(key.replaceAll("^.*:", "").replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("([A-Z])([A-Z][a-z])", "$1 $2").replaceAll("[_.-]+", " ").trim()); List<String> seen = new ArrayList<String>(); List<String> names = new ArrayList<String>(); for (Iterator<String> i = v.keys(); i.hasNext(); ) names.add(i.next()); Collections.sort(names);
        for (String k : names) { String s = clean(v.optString(k)); if (!k.matches("%[A-Z0-9_]+%") || k.matches(".*(LINK|HOST|URL|DATE|TIME|SN|%_).*") || s.length() == 0 || s.length() > 79 || s.matches("^(%|\\w+:\\w+:).*") || seen.contains(s) || seen.size() > 2) continue; seen.add(s); }
        for (int i = 0; i < seen.size(); i++) t.append(i == 0 ? ": " : ", ").append(seen.get(i)); return t.toString();
    }
    private static final Pattern VAR = Pattern.compile("%([A-Za-z0-9_]+)%"), KEY = Pattern.compile("(?<![\\w:])[a-z][a-z0-9]*(?:_[a-z0-9]+)*(?::[a-z0-9_]+){1,2}(?![\\w:])");
    private static String fill(String s, JSONObject v, Map<String, String> words, int deep) {
        Matcher m = VAR.matcher(s); StringBuffer r = new StringBuffer(); while (m.find()) { String k = m.group(), x = k.contains("LINK") || !v.has(k) ? "" : v.optString(k); if (words.containsKey(x)) x = words.get(x); else if (deep < 2) x = fill(x, v, words, deep + 1); m.appendReplacement(r, Matcher.quoteReplacement(x)); } m.appendTail(r);
        m = KEY.matcher(r.toString()); r = new StringBuffer(); while (m.find()) { String k = m.group(); m.appendReplacement(r, Matcher.quoteReplacement(words.containsKey(k) ? words.get(k) : k.contains("_") ? "" : k)); } m.appendTail(r); return r.toString();
    }
    static String clean(String s) { return s.replaceAll("(?s)<[a-zA-Z/!][^>]*>", " ").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").replaceAll("\\s+", " ").replaceAll(" ([.,])", "$1").trim(); }
    /** The package that has sent it: DSM names the program, and a package lists its programs. */
    static String sender(JSONObject x, JSONArray pkgs) {
        String who = x.optString("className"); for (int i = 0; who.length() > 0 && pkgs != null && i < pkgs.length(); i++) { JSONObject p = pkgs.optJSONObject(i), a = p == null ? null : p.optJSONObject("additional"); if (a != null && Arrays.asList(a.optString("dsm_apps").split("\\s+")).contains(who)) return p.optString("id"); } return "";
    }
}
