// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.json.*;

/** What is new at the Arc loader and which DSM builds it can boot. Reads only public files of the project on GitHub; nothing about the NAS is sent. Pure Java. */
final class Arc {
    static String WEB = "https://github.com/AuxXxilium/", API = "https://api.github.com/repos/AuxXxilium/", RAW = "https://raw.githubusercontent.com/AuxXxilium/";

    private static final Map<String, String> NAMES = new HashMap<String, String>(); static { NAMES.put("arc", "Arc"); NAMES.put("arx", "Arx"); NAMES.put("rr", "RR"); }
    private static String org(String u, String repo) { return repo.equals("rr") || repo.equals("RRManager") ? u.replace("AuxXxilium", "RROrg") : u; }

    /** Work of ARC Control on the loader, in words. State: 1 goes on, 2 done, 3 failed, 0 nothing. */
    static int state(JSONObject s) { String a = s.optString("status"); return a.equals("running") ? 1 : a.matches(".*(fail|error).*") ? 3 : a.matches(".*(success|done|finished).*") ? 2 : 0; }
    /** What to tell about new versions, by key; mark: the loader, its kind and the version of ARC Control on the NAS. Arc and Arx are only compared with their own. */
    static Map<String, String> news(JSONObject mark, String loader, String control) {
        Map<String, String> n = new LinkedHashMap<String, String>(); String kind = mark.optString("kind"), mine = mark.isNull("loader") ? "" : mark.optString("loader"), ctl = mark.isNull("control") ? "" : mark.optString("control");
        if (kind.matches("arc|arx|rr") && loader.length() > 0 && mine.length() > 0 && cmp(mine, loader) < 0) n.put("arc:l" + loader, Say.t("Вышел загрузчик {0}{1}, у вас {2}", NAMES.get(kind) + " ", loader, mine));
        if (ctl.length() > 0 && control.length() > 0 && cmp(ctl, control) < 0) n.put("arc:c" + control, kind.equals("rr") ? Say.t("Вышел RR Manager {0}", control) : Say.t("Вышел ARC Control {0}", control)); return n;
    }
    static String job(JSONObject s, String kind) { String n = NAMES.containsKey(kind) ? NAMES.get(kind) : Say.t("загрузчика"), j = s.optString("job"); return (j.equals("rebuild") ? Say.t("Пересборка ") : Say.t("Обновление ")) + n; }
    static String step(JSONObject s) { String m = s.optString("message").trim(); return m.length() > 0 ? m : s.optString("step").trim().length() > 0 ? s.optString("step").trim() : Say.t("Идёт работа на NAS"); }
    /** Title and text for the end. */
    static String[] end(JSONObject s, String kind) {
        boolean made = s.optString("job").equals("rebuild"); String n = NAMES.containsKey(kind) ? NAMES.get(kind) : Say.t("Загрузчик");
        if (state(s) == 2) return new String[] { n + (made ? Say.t(" пересобран") : Say.t(" обновлён")), Say.t("Перезагрузите NAS, чтобы изменения заработали") };
        String e = s.optString("error").trim(); if (e.length() == 0) e = s.optString("message").trim(); return new String[] { n + (made ? Say.t(" не пересобран") : Say.t(" не обновлён")), Say.t("{0}Не перезагружайте NAS, сначала посмотрите журнал", (e.length() > 0 ? e + ". " : "")) };
    }

    /** 5.0.9 < 5.0.16, 5.1.0b2 < 5.1.0b10 < 5.1.0. Unknown (empty) is older than anything. */
    static int cmp(String a, String b) {
        List<Long> x = parts(a), y = parts(b);
        for (int i = 0; i < 6; i++) { long p = i < x.size() ? x.get(i) : 0, q = i < y.size() ? y.get(i) : 0; if (p != q) return p < q ? -1 : 1; } return 0;
    }
    private static List<Long> parts(String s) {
        List<Long> l = new ArrayList<Long>(); Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)*)(?:[-.]?(?:b|beta|rc)[-.]?(\\d*))?(?:-(\\d+))?").matcher(s == null ? "" : s); if (!m.find()) return l;
        for (String p : m.group(1).split("\\.")) if (l.size() < 4) l.add(Long.parseLong(p.length() > 12 ? p.substring(0, 12) : p)); while (l.size() < 4) l.add(0L);
        l.add(m.group(0).matches(".*(b|beta|rc).*") ? m.group(2) == null || m.group(2).length() == 0 ? 0 : Long.parseLong(m.group(2)) : 1000000L); l.add(m.group(3) == null ? 0 : Long.parseLong(m.group(3))); return l;
    }
    /** The tag of the newest release: the page of the latest release leads to it. The API has an hourly limit, so it comes second. */
    static String latest(String repo) throws IOException {
        IOException bad = null;
        try { HttpURLConnection c = open(org(WEB, repo) + repo + "/releases/latest", false); try { int r = c.getResponseCode(); String l = c.getHeaderField("Location"); if (r / 100 == 3 && l != null) { Matcher m = Pattern.compile("/releases/tag/([^/?#]+)").matcher(l); if (m.find()) return URLDecoder.decode(m.group(1), "UTF-8"); } bad = new IOException("HTTP " + r); } finally { c.disconnect(); } }
        catch (IOException e) { bad = e; }
        try { return new JSONObject(new String(read(org(API, repo) + repo + "/releases/latest", 2 << 20), "UTF-8")).getString("tag_name"); } catch (JSONException e) { throw bad; } catch (IOException e) { throw bad instanceof UnknownHostException ? bad : e; }
    }
    /** arc-control_x64_5.1.41-0 gives 5.1.41-0 */
    static String bare(String tag) { return tag.replaceFirst("^arc-control[A-Za-z0-9.-]*?_(?:x64[^_]*_)?", "").replaceFirst("^[vV]", ""); }

    /** Arc and Arx are two loaders with numbers of their own: Arx 2.x goes with Arc 5.x, and neither can be updated to the other. kind: arc, arx, or empty when it is not known; then nothing is said about new versions. */
    static JSONObject look(String model, String kind) throws IOException { if (kind.equals("rr")) return rr(model); try {
        JSONObject o = new JSONObject().put("kind", kind); String loader = kind.equals("arc") || kind.equals("arx") ? bare(latest(kind)) : ""; o.put("loader", loader);
        try { String t = latest("arc-control"); o.put("control", bare(t)).put("controlTag", t); } catch (IOException e) { o.put("controlError", Errors.of(e)); }
        try { String t = latest("arc-configs"); JSONObject b = builds(new ByteArrayInputStream(read(WEB + "arc-configs/releases/download/" + t + "/configs-" + t + ".zip", 8 << 20)), model); o.put("platform", b.optString("platform")).put("builds", b.getJSONArray("builds")).put("table", t); } catch (IOException e) { o.put("tableError", Errors.of(e)); }
        if (loader.length() == 0) o.put("notes", ""); else try { o.put("notes", section(new String(read(RAW + kind + "/main/CHANGELOG.md", 2 << 20), "UTF-8"), loader)); } catch (IOException e) { o.put("notes", ""); }
        if (o.has("control")) try { o.put("controlNotes", section(new String(read(RAW + "arc-control/main/CHANGELOG.md", 2 << 20), "UTF-8"), o.getString("control").replaceFirst("-\\d+$", ""))); } catch (IOException e) { o.put("controlNotes", ""); }
        return o.put("model", model).put("at", System.currentTimeMillis());
    } catch (JSONException e) { throw new IOException(e); } }

    /** RR numbers itself by the year and the month. Which DSM it takes is said by two lists of the project: the builds Synology has for a model, and the versions each platform is ready for in this very release. */
    private static JSONObject rr(String model) throws IOException { try {
        String tag = latest("rr"); JSONObject o = new JSONObject().put("kind", "rr").put("loader", bare(tag)); if (!tag.matches("[A-Za-z0-9._-]{1,40}")) throw new IOException("ARCFORM");
        try { o.put("control", bare(latest("RRManager"))); } catch (IOException e) { o.put("controlError", Errors.of(e)); }
        try { JSONObject m = new JSONObject(new String(read(org(RAW, "rr") + "rr/" + tag + "/docs/models.json", 4 << 20), "UTF-8")), p = new JSONObject(new String(read(org(RAW, "rr") + "rr/main/docs/pats.json", 8 << 20), "UTF-8")); String f = ""; Set<String> can = new HashSet<String>(); JSONArray l = new JSONArray();
            for (Iterator<String> i = m.keys(); i.hasNext(); ) { String k = i.next(); JSONObject x = m.getJSONObject(k); JSONArray ms = x.optJSONArray("models"); for (int j = 0; ms != null && j < ms.length(); j++) if (ms.optString(j).equalsIgnoreCase(model)) { f = k; for (Iterator<String> v = x.getJSONObject("productvers").keys(); v.hasNext(); ) can.add(v.next()); } }
            for (Iterator<String> i = p.keys(); i.hasNext(); ) { String k = i.next(); if (!k.equalsIgnoreCase(model)) continue; for (Iterator<String> v = p.getJSONObject(k).keys(); v.hasNext(); ) { String b = v.next(); if (b.matches("\\d+\\.\\d+(\\.\\d+)?-\\d+(-\\d+)?") && can.contains(b.replaceFirst("^(\\d+\\.\\d+).*", "$1"))) l.put(b); } }
            o.put("platform", f).put("builds", l); } catch (IOException e) { o.put("tableError", Errors.of(e)); } catch (JSONException e) { o.put("tableError", "arcfile"); }
        try { o.put("notes", latin(new JSONObject(new String(read(org(API, "rr") + "rr/releases/tags/" + tag, 2 << 20), "UTF-8")).optString("body"))); } catch (IOException e) { o.put("notes", ""); }
        return o.put("model", model).put("at", System.currentTimeMillis());
    } catch (JSONException e) { throw new IOException(e); } }
    /** The notes of RR say everything twice, in Chinese and in English. */
    static String latin(String s) { StringBuilder b = new StringBuilder(); for (String l : s.replace("\r", "").replaceAll("(?s)<[^>]*>", "").split("\n")) if (!l.matches(".*[\\u2E80-\\u9FFF\\uFF00-\\uFFEF].*")) b.append(l).append('\n'); String t = b.toString().replaceAll("\n{3,}", "\n\n").trim(); return t.length() > 6000 ? t.substring(0, 6000) + "…" : t; }

    /** data.yml lists platform, then model, then the builds with their files. */
    static JSONObject builds(InputStream zip, String model) throws IOException, JSONException {
        ZipInputStream z = new ZipInputStream(zip); JSONArray l = new JSONArray(); String platform = ""; boolean seen = false;
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) { if (!e.getName().replaceFirst("^.*/", "").equals("data.yml")) continue; seen = true;
            BufferedReader r = new BufferedReader(new InputStreamReader(z, "UTF-8")); String s, p = ""; boolean in = false;
            while ((s = r.readLine()) != null) { if (s.length() > 4000) throw new IOException("ARCFORM"); int d = 0; while (d < s.length() && s.charAt(d) == ' ') d++; String t = s.trim(); if (!t.endsWith(":") || t.startsWith("#")) continue; t = t.substring(0, t.length() - 1).replaceAll("^[\"']|[\"']$", "");
                if (d == 0) { p = t; in = false; } else if (d == 2) { in = t.equalsIgnoreCase(model); if (in) platform = p; } else if (d == 4 && in && t.matches("\\d+\\.\\d+(\\.\\d+)?-\\d+(-\\d+)?")) l.put(t); } break; }
        if (!seen) throw new IOException("ARCFORM");
        return new JSONObject().put("platform", platform).put("builds", l);
    }
    /** The part of a changelog about one version. */
    static String section(String log, String ver) {
        Matcher m = Pattern.compile("(?m)^##+\\s*\\[?v?" + Pattern.quote(ver) + "\\]?(?:\\s.*)?$").matcher(log); if (!m.find()) return ""; int a = m.end();
        Matcher n = Pattern.compile("(?m)^##\\s").matcher(log); int z = n.find(a) ? n.start() : log.length(); String s = log.substring(a, z).trim(); return s.length() > 6000 ? s.substring(0, 6000) + "…" : s;
    }
    private static HttpURLConnection open(String u, boolean follow) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setInstanceFollowRedirects(follow); c.setConnectTimeout(12000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "Polka"); return c; }
    static byte[] read(String u, int max) throws IOException {
        HttpURLConnection c = open(u, true);
        try { int r = c.getResponseCode(); if (r != 200) throw new IOException(r == 403 || r == 429 ? "GITHUB" : "HTTP " + r); InputStream i = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[32768]; int n; while ((n = i.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new IOException("BIG"); } return o.toByteArray(); } finally { c.disconnect(); }
    }
}
