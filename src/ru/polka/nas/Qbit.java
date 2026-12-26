package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/** qBittorrent on the NAS, through its Web API v2: 4.1 to 5.x. Its address, login and password are its own, not those of DSM. */
final class Qbit {
    final String base; private final String user; private final char[] pass; private final Syno net; private volatile Syno owner; private volatile String cookie, api; private volatile boolean wiped;
    Qbit(String base, String user, String pass, String pin) throws IOException { this.base = base; this.user = user; this.pass = pass == null ? null : pass.toCharArray(); net = new Syno(base, "", "", null, pin); }
    void bind(Syno nas) { owner = nas; }
    synchronized void wipe() { wiped = true; if (pass != null) Arrays.fill(pass, '\0'); cookie = null; }
    /** Plain http on the NAS's own host must not send credentials in a foreign network where the NAS is not proved to be there. */
    static void checkSafe(String qbUrl, Syno nas) throws IOException {
        if (nas == null || qbUrl == null || !qbUrl.regionMatches(true, 0, "http://", 0, 7)) return;
        String qh; try { qh = new URL(qbUrl).getHost(); } catch (MalformedURLException e) { return; }
        String h = nas.homeUrl();
        if (h != null) {
            try {
                if (qh.equalsIgnoreCase(new URL(h).getHost())) {
                    if (!nas.atHome()) try { nas.checkHome(); } catch (IOException e) { }
                    if (!nas.atHome() || (h.startsWith("http:") && nas.base.startsWith("https:") && !nas.proved())) throw new IOException("QB away");
                }
            } catch (MalformedURLException e) { }
            return;
        }
        if (nas.base.startsWith("https:")) try {
            if (qh.equalsIgnoreCase(new URL(nas.base).getHost())) {
                try { nas.hello(); } catch (IOException e) { throw new IOException("QB away"); }
            }
        } catch (MalformedURLException e) { }
    }

    private HttpURLConnection open(String path) throws IOException {
        HttpURLConnection c = net.conn(base, "/api/v2/" + path, false); c.setConnectTimeout(8000); c.setReadTimeout(25000);
        c.setRequestProperty("Referer", base + "/"); String k = cookie; if (k != null && k.length() > 0) c.setRequestProperty("Cookie", k); return c; // it answers only to requests that seem to come from its own page
    }
    private static String body(HttpURLConnection c) throws IOException {
        int r = c.getResponseCode(); if (r == 204) return ""; InputStream in = r >= 400 ? c.getErrorStream() : c.getInputStream(); if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; try { while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { in.close(); } return new String(o.toByteArray(), "UTF-8");
    }
    private static void send(HttpURLConnection c, String type, byte[] b) throws IOException { c.setDoOutput(true); c.setRequestProperty("Content-Type", type); c.setFixedLengthStreamingMode(b.length); OutputStream o = c.getOutputStream(); try { o.write(b); } finally { o.close(); } }
    /** 200 and "Ok." before 5.2, an empty 204 since then; the cookie has changed its name too, so any name is taken. */
    private synchronized void login(String stale) throws IOException {
        if (wiped || pass == null) throw new IOException("QB unset");
        checkSafe(base, owner);
        if (cookie != null && !cookie.equals(stale)) return; cookie = null; HttpURLConnection c = open("auth/login");
        try {
            send(c, "application/x-www-form-urlencoded", ("username=" + Syno.enc(user) + "&password=" + Syno.enc(new String(pass))).getBytes("UTF-8")); int r = c.getResponseCode();
            if (r / 100 == 3) throw new IOException("REDIRECT " + c.getHeaderField("Location")); if (r == 401) throw new IOException("QB auth"); if (r == 403) throw new IOException("QB ban"); if (r >= 500) throw new IOException("HTTP " + r); if (r / 100 != 2) throw new IOException("QB none");
            String t = body(c).trim(); if (t.equals("Fails.")) throw new IOException("QB auth"); if (t.length() > 0 && !t.equals("Ok.")) throw new IOException("QB none");
            StringBuilder k = new StringBuilder(); for (Map.Entry<String, List<String>> e : c.getHeaderFields().entrySet()) if ("set-cookie".equalsIgnoreCase(e.getKey())) for (String v : e.getValue()) { if (k.length() > 0) k.append("; "); k.append(v.split(";")[0].trim()); }
            cookie = k.toString();
        } catch (IOException e) { throw net.map(e); } finally { c.disconnect(); }
    }
    private String call(String path, String type, byte[] b) throws IOException {
        if (wiped) throw new IOException("QB unset");
        checkSafe(base, owner);
        for (int i = 0; ; i++) {
            if (cookie == null) login(null); String was = cookie; HttpURLConnection c = open(path);
            try {
                if (b != null) send(c, type, b); int r = c.getResponseCode(); if (r == 403 && i == 0) { login(was); continue; }
                if (r / 100 == 3) throw new IOException("REDIRECT " + c.getHeaderField("Location")); if (r == 401 || r == 403) throw new IOException("QB deny"); if (r == 415) throw new IOException("QB bad"); if (r == 409) throw new IOException("QB have"); if (r >= 500) throw new IOException("HTTP " + r); if (r / 100 != 2) throw new IOException("QB " + r);
                return body(c);
            } catch (IOException e) { throw net.map(e); } finally { c.disconnect(); }
        }
    }
    private String post(String path, String... kv) throws IOException { StringBuilder s = new StringBuilder(); for (int i = 0; i < kv.length; i += 2) s.append(i > 0 ? "&" : "").append(kv[i]).append('=').append(Syno.enc(kv[i + 1])); return call(path, "application/x-www-form-urlencoded", s.toString().getBytes("UTF-8")); }

    /** Signs in and makes sure that it is qBittorrent that answers. */
    String version() throws IOException { String v = api; if (v != null) return v; v = call("app/webapiVersion", null, null).trim(); if (!v.matches("\\d+(\\.\\d+)+")) throw new IOException("QB none"); return api = v; }
    /** Since 5.0 (Web API 2.11) pause and resume are called stop and start. */
    private boolean modern() throws IOException { String[] v = version().split("\\."); int a = Integer.parseInt(v[0]), b = Integer.parseInt(v[1]); return a > 2 || a == 2 && b >= 11; }
    JSONArray list() throws IOException, JSONException {
        version(); JSONArray a; try { a = new JSONArray(call("torrents/info?sort=added_on&reverse=true&limit=500", null, null)); } catch (JSONException e) { throw new IOException("QB none"); }
        JSONArray o = new JSONArray(); for (int i = 0; i < a.length(); i++) { JSONObject t = a.getJSONObject(i), x = new JSONObject(); for (String k : new String[] { "hash", "name", "size", "completed", "progress", "dlspeed", "upspeed", "eta", "state", "save_path", "ratio" }) if (t.has(k)) x.put(k, t.get(k)); o.put(x); } return o;
    }
    void act(String what, String hash, boolean files) throws IOException {
        if (!hash.matches("[0-9a-fA-F]{40,64}")) throw new IOException("QB hash");
        if (what.equals("delete")) post("torrents/delete", "hashes", hash, "deleteFiles", String.valueOf(files)); else { boolean m = modern(), go = what.equals("start"); post("torrents/" + (go ? m ? "start" : "resume" : m ? "stop" : "pause"), "hashes", hash); }
    }
    /** A link, or a torrent file when there is one. */
    void add(String link, String name, byte[] file, String dir) throws IOException {
        String b = "polka" + UUID.randomUUID().toString().replace("-", ""); ByteArrayOutputStream o = new ByteArrayOutputStream();
        if (link != null) part(o, b, "urls", null, link.getBytes("UTF-8")); if (dir != null && dir.length() > 0) { part(o, b, "savepath", null, dir.getBytes("UTF-8")); part(o, b, "autoTMM", null, "false".getBytes("UTF-8")); }
        if (file != null) part(o, b, "torrents", name.replaceAll("[\\r\\n\"\\\\]", "_"), file); o.write(("--" + b + "--\r\n").getBytes("UTF-8"));
        String r = call("torrents/add", "multipart/form-data; boundary=" + b, o.toByteArray()).trim(); if (r.equals("Fails.")) throw new IOException("QB have");
        if (r.startsWith("{")) try { JSONObject j = new JSONObject(r); if (j.optInt("failure_count") > 0 && j.optInt("success_count") + j.optInt("pending_count") == 0) throw new IOException("QB have"); } catch (JSONException e) { }
    }
    private static void part(ByteArrayOutputStream o, String b, String n, String file, byte[] v) throws IOException { o.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"" + n + "\"" + (file == null ? "" : "; filename=\"" + file + "\"\r\nContent-Type: application/x-bittorrent") + "\r\n\r\n").getBytes("UTF-8")); o.write(v); o.write("\r\n".getBytes("UTF-8")); }
}
