// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Sonarr, Radarr, Lidarr (address and API key), Seerr (API key, or an account of its own) and TorrServer (kind torr: open, or with a login).
 *  The page names a request, this class says whether it may be made, adds the key and takes other people's secrets out of the answer. */
final class Arr {
    static final int BIG = 32 << 20;
    final String kind, base; private final String key, user, pass; private final boolean jelly; private final Syno net; private volatile String cookie; private volatile boolean direct;
    /** Whose service this is: over http the key goes only where that NAS answers. */
    volatile Syno nas; private final Near near = new Near();
    /** key: the API key, or empty for Seerr with an account; jelly: the account is that of Jellyfin or Emby. */
    Arr(String kind, String base, String key, String user, String pass, boolean jelly, String pin) throws IOException {
        if (!kind.matches("sonarr|radarr|lidarr|seerr|torr")) throw new IOException("ARR kind"); if (!base.matches("(?i)https?://[^\\s/?#@\\\\]+(/[^\\s?#\\\\]*)?")) throw new IOException("ARR none");
        if (key.length() > 0 && !key.matches("[\\x21-\\x7e]{8,200}")) throw new IOException("ARR key"); if (key.length() == 0 && !kind.equals("torr") && (!kind.equals("seerr") || user.length() == 0 || pass.length() == 0)) throw new IOException("ARR key");
        this.kind = kind; this.base = base.replaceAll("/+$", ""); this.key = key; this.user = user; this.pass = pass; this.jelly = jelly; net = new Syno(this.base, "", "", null, pin);
    }
    private boolean seerr() { return kind.equals("seerr"); }
    private boolean torr() { return kind.equals("torr"); }
    private String root() { return torr() ? "/" : kind.equals("sonarr") || kind.equals("radarr") ? "/api/v3/" : "/api/v1/"; }

    /* ---- what may be asked ---- */
    private static final Set<String> ARR = new HashSet<String>(Arrays.asList("series season seasonpass movie artist album albumstudio track episode episodefile moviefile trackfile queue history wanted calendar release command manualimport rename retag rootfolder qualityprofile qualitydefinition metadataprofile language customformat releaseprofile delayprofile indexer downloadclient notification importlist metadata tag importlistexclusion exclusions remotepathmapping blocklist search collection diskspace health log system config filesystem extrafile".split(" ")));
    private static final Set<String> SEERR = new HashSet<String>(Arrays.asList("status auth user search discover request media movie tv issue issueComment service genres blocklist watchlist".split(" ")));
    /** Neither the passwords of the service, nor what replaces its database or shuts it down, nor other people's accounts. */
    static boolean may(String kind, String m, String p) {
        if (!m.matches("GET|POST|PUT|DELETE") || !p.matches("[A-Za-z0-9][A-Za-z0-9/_-]*") || p.contains("//") || p.endsWith("/")) return false; boolean get = m.equals("GET"); String l = p.toLowerCase(Locale.ROOT); String[] s = p.split("/");
        if (kind.equals("torr")) return get ? p.equals("echo") : m.equals("POST") && p.matches("torrents|viewed|settings|cache");
        if (kind.equals("seerr")) { if (!SEERR.contains(s[0])) return false; if (s[0].equals("auth")) return get && p.equals("auth/me"); if (s[0].equals("user")) return get && p.matches("user(/\\d+(/(quota|requests))?)?"); return true; }
        if (!ARR.contains(s[0])) return false;
        if (s[0].equals("system")) return get ? p.matches("system/(status|task|backup)") : m.equals("POST") ? p.equals("system/restart") : m.equals("DELETE") && p.matches("system/backup/\\d+");
        if (s[0].equals("config")) return p.matches("config/(mediamanagement|naming|indexer|downloadclient|importlist|metadataprovider)(/\\d+|/examples)?");
        if (s[0].equals("log")) return get && p.equals("log"); if (s[0].equals("filesystem")) return get && p.equals("filesystem"); return !l.contains("/bulk") || m.equals("DELETE");
    }

    /* ---- the wire ---- */
    private HttpURLConnection open(String m, String path, int wait) throws IOException {
        HttpURLConnection c = net.conn(base, path, false); c.setConnectTimeout(8000); c.setReadTimeout(wait); c.setRequestMethod(m); c.setRequestProperty("Accept", "application/json");
        if (torr()) { if (user.length() > 0) c.setRequestProperty("Authorization", "Basic " + basic(user + ":" + pass)); } else if (key.length() > 0) c.setRequestProperty("X-Api-Key", key); else { String k = cookie; if (k != null) c.setRequestProperty("Cookie", k); } return c;
    }
    /** Base64 by hand: java.util.Base64 is there since Android 8, android.util.Base64 is not there in the tests. */
    static String basic(String t) throws IOException { byte[] b = t.getBytes("UTF-8"); String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder o = new StringBuilder(); for (int i = 0; i < b.length; i += 3) { int n = (b[i] & 255) << 16 | (i + 1 < b.length ? (b[i + 1] & 255) << 8 : 0) | (i + 2 < b.length ? b[i + 2] & 255 : 0); o.append(a.charAt(n >> 18)).append(a.charAt(n >> 12 & 63)).append(i + 1 < b.length ? a.charAt(n >> 6 & 63) : '=').append(i + 2 < b.length ? a.charAt(n & 63) : '='); } return o.toString(); }
    private static byte[] all(HttpURLConnection c, int most) throws IOException {
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream(); if (in == null) return new byte[0]; ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[32768]; int n;
        try { while ((n = in.read(b)) > 0) { if (o.size() + n > most) throw new IOException("ARR big"); o.write(b, 0, n); } } finally { in.close(); } return o.toByteArray();
    }
    private static void send(HttpURLConnection c, byte[] b) throws IOException { c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.length); OutputStream o = c.getOutputStream(); try { o.write(b); } finally { o.close(); } }
    private synchronized void login(String stale) throws IOException {
        if (cookie != null && !cookie.equals(stale)) return; cookie = null; HttpURLConnection c = open("POST", root() + (jelly ? "auth/jellyfin" : "auth/local"), 25000);
        try {
            send(c, new JSONObject().put(jelly ? "username" : "email", user).put("password", pass).toString().getBytes("UTF-8")); int r = c.getResponseCode();
            if (r / 100 == 3) throw new IOException("REDIRECT " + c.getHeaderField("Location")); if (r == 401 || r == 403) throw new IOException("ARR auth"); if (r == 404) throw new IOException("ARR none"); if (r / 100 != 2) throw new IOException("ARR say " + word(all(c, 1 << 20), r));
            StringBuilder k = new StringBuilder(); for (Map.Entry<String, List<String>> e : c.getHeaderFields().entrySet()) if ("set-cookie".equalsIgnoreCase(e.getKey())) for (String v : e.getValue()) { if (k.length() > 0) k.append("; "); k.append(v.split(";")[0].trim()); }
            if (k.length() == 0) throw new IOException("ARR none"); cookie = k.toString();
        } catch (JSONException e) { throw new IOException("ARR none"); } catch (IOException e) { throw net.map(e); } finally { c.disconnect(); }
    }
    /** The service says in words what it did not like: [{errorMessage}] or {message}. */
    static String word(byte[] b, int code) {
        String t = ""; try { String s = new String(b, "UTF-8").trim(); if (s.startsWith("[")) { JSONArray a = new JSONArray(s); StringBuilder o = new StringBuilder(); for (int i = 0; i < a.length() && i < 4; i++) { JSONObject x = a.optJSONObject(i); if (x != null) o.append(o.length() > 0 ? " " : "").append(x.optString("errorMessage")); } t = o.toString(); } else if (s.startsWith("{")) { JSONObject x = new JSONObject(s); t = x.optString("message"); if (t.length() == 0) t = x.optString("error"); if (t.length() == 0) t = x.optString("title"); JSONObject er = x.optJSONObject("errors"); if (er != null && er.length() > 0) t = String.valueOf(er.optJSONArray(String.valueOf(er.keys().next()))); } } catch (Exception e) { }
        t = URLS.matcher(t).replaceAll("$1").replaceAll("[\\p{Cntrl}]+", " ").trim(); return t.length() == 0 ? "HTTP " + code : t.length() > 300 ? t.substring(0, 300) : t;
    }
    /** An address in a message may carry a key after the question mark. */
    private static final Pattern URLS = Pattern.compile("(https?://[^\\s?\"']+)\\?[^\\s\"')]*");
    private Object raw(String m, String p, JSONObject q, String body) throws IOException, JSONException {
        near.check(nas, base, "ARR"); StringBuilder u = new StringBuilder(root()).append(p); char sep = '?';
        if (q != null) for (Iterator<String> i = q.keys(); i.hasNext(); ) { String k = i.next(); Object v = q.get(k); JSONArray l = v instanceof JSONArray ? (JSONArray) v : new JSONArray().put(v); for (int j = 0; j < l.length(); j++) { u.append(sep).append(enc(k)).append('=').append(enc(String.valueOf(l.get(j)))); sep = '&'; } }
        int wait = p.equals("release") || p.endsWith("/test") || p.equals("manualimport") || p.startsWith("indexer") ? 150000 : p.endsWith("lookup") || seerr() ? 60000 : 40000;
        for (int i = 0; ; i++) {
            boolean own = key.length() == 0 && seerr(); if (own && cookie == null) login(null); String was = cookie; HttpURLConnection c = open(m, u.toString(), wait);
            try {
                if (body != null) send(c, body.getBytes("UTF-8")); int r = c.getResponseCode();
                if (own && i == 0 && (r == 401 || r == 403)) { String me = p.equals("auth/me") ? "" : null; if (me != null || !alive()) { login(was); continue; } }
                if (r / 100 == 3) throw new IOException("REDIRECT " + c.getHeaderField("Location")); if (r == 401) throw new IOException("ARR auth"); if (r == 403) throw new IOException(p.equals("auth/me") ? "ARR auth" : "ARR deny"); byte[] b = all(c, BIG); /* 503 with words comes from the program itself: it runs, but its own source is away */ if ((r == 502 || r == 503 || r == 504) && !(has(b) && !word(b, r).startsWith("HTTP "))) throw new IOException("HTTP " + r); if (r == 404 && !has(b)) throw new IOException("ARR none"); if (r / 100 != 2) throw new IOException("ARR say " + word(b, r));
                String t = new String(b, "UTF-8").trim(); if (t.length() == 0) return JSONObject.NULL; char f = t.charAt(0); if (f == '<') throw new IOException("ARR none"); return f == '{' ? new JSONObject(t) : f == '[' ? new JSONArray(t) : (Object) t;
            } catch (JSONException e) { throw new IOException("ARR none"); } catch (OutOfMemoryError e) { throw new IOException("ARR big"); } catch (IOException e) { throw net.map(e); } finally { c.disconnect(); }
        }
    }
    /** The session of Seerr ends together with the connection. */
    void bye() { if (!seerr() || key.length() > 0 || cookie == null) return; HttpURLConnection c = null; try { near.check(nas, base, "ARR"); c = open("POST", root() + "auth/logout", 5000); send(c, new byte[0]); c.getResponseCode(); } catch (IOException e) { } finally { cookie = null; if (c != null) c.disconnect(); } }
    private static boolean has(byte[] b) { return b.length > 0 && b[0] == '{'; }
    /** Is it the session that has ended, or only the right to this one thing that is missing? */
    private boolean alive() { HttpURLConnection c = null; try { c = open("GET", root() + "auth/me", 15000); return c.getResponseCode() == 200; } catch (IOException e) { return true; } finally { if (c != null) c.disconnect(); } }
    static String enc(String s) throws IOException { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }

    /* ---- one request of the page ---- */
    /** GET, POST, PUT, DELETE as they are. PATCH: reads the thing whole, changes what is given, writes it back. TEST: the same thing with changes is tried and not written. */
    Object call(String m, String p, JSONObject q, Object body) throws IOException, JSONException {
        boolean patch = m.equals("PATCH"), test = m.equals("TEST"); String one = p.replaceAll("/\\d+$", "");
        if (torr() && patch && p.equals("settings")) { // written only whole: what is not changed stays as it was
            Object now = raw("POST", p, null, "{\"action\":\"get\"}"); if (!(now instanceof JSONObject) || !(body instanceof JSONObject)) throw new IOException("ARR none"); return clean(raw("POST", p, null, new JSONObject().put("action", "set").put("sets", merge((JSONObject) now, (JSONObject) body)).toString()), false); }
        if (!may(kind, patch ? "PUT" : test ? "POST" : m, p) || patch && !may(kind, "GET", p)) throw new IOException("ARR path");
        if (torr() && p.equals("torrents")) return raw(m, p, q, body == null ? null : body.toString()); // nothing secret there, and what is cut out of a note would be written back cut
        if (!patch && !test) return clean(raw(m, p, q, body == null ? m.equals("POST") && seerr() ? "{}" : null : body.toString()), m.equals("GET") && LISTS.contains(p));
        JSONObject ch = body instanceof JSONObject ? (JSONObject) body : new JSONObject(), now = p.equals(one) ? null : (JSONObject) raw("GET", p, null, null); JSONObject x = now == null ? ch : merge(now, ch);
        return clean(patch ? raw("PUT", p, q, x.toString()) : raw("POST", one + "/test", new JSONObject().put("forceTest", true), x.toString()), false);
    }
    /** fields: settings of an indexer and the like, by name; a value that was hidden from the page stays as it was. */
    static JSONObject merge(JSONObject now, JSONObject ch) throws JSONException {
        for (Iterator<String> i = ch.keys(); i.hasNext(); ) { String k = i.next(); Object v = ch.get(k);
            if (k.equals("fields") && v instanceof JSONArray && now.optJSONArray("fields") != null) { JSONArray a = now.getJSONArray("fields"), b = (JSONArray) v; for (int j = 0; j < b.length(); j++) { JSONObject f = b.getJSONObject(j); if (HID.equals(f.opt("value"))) continue; for (int z = 0; z < a.length(); z++) if (a.getJSONObject(z).optString("name").equals(f.optString("name"))) a.getJSONObject(z).put("value", f.opt("value")); } }
            else if (!HID.equals(v) && !k.equals("id")) now.put(k, v); }
        return now;
    }

    /* ---- what the page gets ---- */
    static final String HID = "********";
    private static final Set<String> LISTS = new HashSet<String>(Arrays.asList("series", "movie", "artist", "album"));
    /** In a library of thousands these make most of the answer, and no list shows them. */
    private static final Set<String> FAT = new HashSet<String>(Arrays.asList("alternateTitles", "links", "overview", "members", "releases", "keywords", "translations", "mediaInfo", "originalLanguage", "cleanTitle", "cleanName", "website"));
    private static final Pattern SEC = Pattern.compile("(?i)key|sslkey|.*(api_?key|pass(word|key|wd)|secret|token|cookie|authkey|rsskey|webhookurl|webhook_url).*"), LINK = Pattern.compile("(?i)(downloadUrl|magnetUrl|commentUrl|nzbInfoUrl)");
    static Object clean(Object o, boolean list) throws JSONException {
        if (o instanceof JSONArray) { JSONArray a = (JSONArray) o; for (int i = 0; i < a.length(); i++) { Object x = a.get(i); if (x instanceof JSONObject || x instanceof JSONArray) clean(x, list); } return o; }
        if (!(o instanceof JSONObject)) return o; JSONObject j = (JSONObject) o; List<String> ks = new ArrayList<String>(); for (Iterator<String> i = j.keys(); i.hasNext(); ) ks.add(i.next());
        boolean field = j.has("name") && j.has("value") && (j.has("privacy") || j.has("type") || j.has("label")); if (field) { String pv = j.optString("privacy"), n = j.optString("name"); Object v = j.opt("value"); if ((pv.equalsIgnoreCase("apiKey") || pv.equalsIgnoreCase("password") || "password".equals(j.optString("type")) || SEC.matcher(n).matches()) && v instanceof String && ((String) v).length() > 0) { j.put("value", HID); j.put("hid", true); } }
        for (String k : ks) { if (list && FAT.contains(k) || LINK.matcher(k).matches()) { j.remove(k); continue; } Object v = j.get(k);
            if (v instanceof String) { String s = (String) v; if (SEC.matcher(k).matches()) j.put(k, s.length() > 0 ? HID : ""); else if (!field && !k.equals("guid") && s.contains("://") && s.indexOf('?') > 0) j.put(k, URLS.matcher(s).replaceAll("$1")); } else if (v instanceof JSONObject || v instanceof JSONArray) clean(v, list); }
        return o;
    }

    /* ---- the first meeting ---- */
    /** What answers there: {app, version}. Another program than the chosen one is refused. */
    JSONObject who() throws IOException, JSONException {
        if (torr()) { Object v = raw("GET", "echo", null, null), t = raw("POST", "settings", null, "{\"action\":\"get\"}"); if (!(v instanceof String) || ((String) v).length() > 60 || !(t instanceof JSONObject) || !((JSONObject) t).has("CacheSize")) throw new IOException("ARR none"); return new JSONObject().put("app", "TorrServer").put("version", v); }
        if (seerr()) { Object me = raw("GET", "auth/me", null, null); if (!(me instanceof JSONObject) || !((JSONObject) me).has("id")) throw new IOException("ARR none"); Object s = raw("GET", "status", null, null); JSONObject j = (JSONObject) me; return new JSONObject().put("app", "Seerr").put("version", s instanceof JSONObject ? ((JSONObject) s).optString("version") : "").put("me", j.optInt("id")).put("may", j.optLong("permissions")); }
        Object o = raw("GET", "system/status", null, null); String app = o instanceof JSONObject ? ((JSONObject) o).optString("appName") : ""; if (app.length() == 0) throw new IOException("ARR none");
        if (!app.equalsIgnoreCase(kind)) throw new IOException("ARR other " + app.replaceAll("[^A-Za-z0-9 ]", "")); return new JSONObject().put("app", app).put("version", ((JSONObject) o).optString("version"));
    }
    /** Is there something at the usual port? Nothing secret is said. */
    static boolean rings(String kind, String host, int port) {
        if (!host.matches("[A-Za-z0-9.-]{1,200}") || port < 1 || port > 65535) return false; HttpURLConnection c = null;
        try { c = (HttpURLConnection) new URL("http://" + host + ":" + port + (kind.equals("torr") ? "/echo" : kind.equals("seerr") ? "/api/v1/status" : "/ping")).openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(1800); c.setReadTimeout(3000); if (c.getResponseCode() != 200) return false; String t = new String(all(c, 65536), "UTF-8"); return kind.equals("torr") ? t.length() < 60 && t.matches("(?s)\\s*(MatriX|Matrix|[0-9]+\\.)[\\w. +-]*\\s*") : kind.equals("seerr") ? t.contains("\"commitTag\"") || t.contains("\"version\"") : t.contains("\"OK\""); }
        catch (Exception e) { return false; } finally { if (c != null) c.disconnect(); }
    }
    /** The key out of the settings file of the service, for those who let Polka read it: { key, base of the address }. */
    static String[] keyOf(String kind, String t) throws IOException {
        if (kind.equals("seerr")) { try { JSONObject m = new JSONObject(t).optJSONObject("main"); String k = m == null ? "" : m.optString("apiKey"); if (k.length() > 7) return new String[] { k, "" }; } catch (JSONException e) { } throw new IOException("ARR nokey"); }
        Matcher k = Pattern.compile("<ApiKey>\\s*([0-9A-Za-z]{16,64})\\s*</ApiKey>").matcher(t), b = Pattern.compile("<UrlBase>\\s*/?([A-Za-z0-9/_.-]*)\\s*</UrlBase>").matcher(t); if (!k.find()) throw new IOException("ARR nokey"); String u = b.find() ? b.group(1).replaceAll("/+$", "") : ""; return new String[] { k.group(1), u.length() > 0 ? "/" + u : "" };
    }

    /** A torrent file for TorrServer. */
    Object upload(String name, byte[] file) throws IOException, JSONException {
        if (!torr()) throw new IOException("ARR path"); near.check(nas, base, "ARR"); String b = "polka" + UUID.randomUUID().toString().replace("-", ""); ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"save\"\r\n\r\ntrue\r\n--" + b + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name.replaceAll("[\\p{Cntrl}\"\\\\/]", "_") + "\"\r\nContent-Type: application/x-bittorrent\r\n\r\n").getBytes("UTF-8")); o.write(file); o.write(("\r\n--" + b + "--\r\n").getBytes("UTF-8")); byte[] z = o.toByteArray(); HttpURLConnection c = open("POST", "/torrent/upload", 60000);
        try { c.setDoOutput(true); c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + b); c.setFixedLengthStreamingMode(z.length); OutputStream w = c.getOutputStream(); try { w.write(z); } finally { w.close(); } int r = c.getResponseCode(); if (r == 401) throw new IOException("ARR auth"); byte[] a = all(c, 4 << 20); if (r / 100 != 2) throw new IOException("ARR say " + word(a, r)); String t = new String(a, "UTF-8").trim(); if (!t.startsWith("{")) throw new IOException("ARR bad"); return clean(new JSONObject(t), false); }
        catch (IOException e) { throw net.map(e); } finally { c.disconnect(); }
    }
    /** Where a player finds a file of a torrent. TorrServer lets this address in without a login once the torrent is there, so the player is told no password. */
    String film(String hash, int index) throws IOException { if (!torr() || !hash.matches("[0-9a-fA-F]{40}") || index < 0) throw new IOException("ARR path"); return base + (index == 0 ? "/playlist/polka.m3u?hash=" + hash : "/play/" + hash + "/" + index); }

    /* ---- pictures ---- */
    private static final Set<String> HOSTS = new HashSet<String>(Arrays.asList("image.tmdb.org", "imagetmdb.com", "artworks.thetvdb.com", "assets.fanart.tv", "imagecache.lidarr.audio", "images.lidarr.audio"));
    static String local(String kind, String p) { // MediaCover/12/poster.jpg as the page of the service has it, to the place that takes the key
        Matcher m = Pattern.compile("(?:^|/)MediaCover/(Albums/)?(\\d+)/([A-Za-z0-9_-]+\\.(?:jpg|jpeg|png|gif))(?:\\?.*)?$").matcher(p); if (!m.find()) return null;
        return "mediacover/" + (kind.equals("lidarr") ? m.group(1) != null ? "album/" : "artist/" : "") + m.group(2) + "/" + m.group(3);
    }
    static boolean outside(String u) { try { URL x = new URL(u); return x.getProtocol().equals("https") && x.getPort() == -1 && x.getUserInfo() == null && HOSTS.contains(x.getHost().toLowerCase(Locale.ROOT)); } catch (MalformedURLException e) { return false; } }
    /** p: the address of the picture inside the service, far: its first home in the net, for what the service does not keep. Only from the few places these programs use, and without the key. */
    byte[] picture(String p, String far, boolean big) throws IOException {
        if (seerr()) { if (!p.matches("/[A-Za-z0-9_-]+\\.(jpg|png|svg)")) throw new IOException("ARR path"); String t = "t/p/" + (big ? "w780" : "w300_and_h450_face") + p; if (!direct) { near.check(nas, base, "ARR"); byte[] b = shot("/imageproxy/tmdb/" + t); if (b != null) return b; direct = true; } return away("https://image.tmdb.org/" + t); }
        String l = local(kind, p);
        if (l != null) { near.check(nas, base, "ARR"); byte[] b = big ? null : shot(root() + l.replaceFirst("(?=\\.[a-z]+$)", "-250")); if (b == null) b = shot(root() + l); if (b != null) return b; }
        if (far != null && far.length() > 0) return away(far.replaceFirst("^http://", "https://").replaceFirst("(image\\.tmdb\\.org/t/p/)original", big ? "$1w780" : "$1w342")); throw new IOException("ARR none");
    }
    private byte[] shot(String path) throws IOException { HttpURLConnection c = open("GET", path, 25000); c.setRequestProperty("Accept", "image/*"); try { if (c.getResponseCode() != 200) return null; byte[] b = all(c, 12 << 20); return image(b) == null ? null : b; } catch (IOException e) { throw net.map(e); } finally { c.disconnect(); } }
    private static byte[] away(String u) throws IOException {
        if (!outside(u)) throw new IOException("ARR path"); HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(8000); c.setReadTimeout(20000);
        try { if (c.getResponseCode() != 200) throw new IOException("ARR none"); byte[] b = all(c, 12 << 20); if (image(b) == null) throw new IOException("ARR none"); return b; } finally { c.disconnect(); }
    }
    /** By its first bytes: a page with an error is not a picture. */
    static String image(byte[] b) { if (b.length < 12) return null; int a = b[0] & 255, d = b[1] & 255; return a == 0xFF && d == 0xD8 ? "image/jpeg" : a == 0x89 && d == 'P' ? "image/png" : a == 'G' && d == 'I' ? "image/gif" : a == 'R' && d == 'I' && b[8] == 'W' ? "image/webp" : null; }
    static String mark(String... s) { try { byte[] d = MessageDigest.getInstance("SHA-256").digest(new JSONArray(Arrays.asList(s)).toString().getBytes("UTF-8")); StringBuilder o = new StringBuilder(); for (int i = 0; i < 16; i++) o.append(String.format("%02x", d[i])); return o.toString(); } catch (Exception e) { throw new IllegalStateException(e); } }
}
