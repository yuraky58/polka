// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Finds a NAS by its QuickConnect ID. Synology does not document the exchange; the forms come from public descriptions of it. Pure Java. */
final class Quick {
    /** Asks an address whether it is this very NAS, over a connection whose certificate has been checked. */
    interface Probe { boolean is(String url, boolean relay, String ezid) throws IOException; }
    static final class Found { final String url; final boolean relay; Found(String u, boolean r) { url = u; relay = r; } }
    /** Tests put their own server here. %s in RELAY: the ID, the region, the ending. */
    static String CENTER = "https://global.quickconnect.", RELAY = "https://%s.%s.quickconnect.%s:443";

    /** An ID, ID.quickconnect.to or quickconnect.to/ID; null when it is something else. */
    static String id(String s) {
        String t = s.trim().replaceFirst("(?i)^https?://", "").replaceFirst("/+$", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)([a-z][a-z0-9-]{0,62})\\.quickconnect\\.(to|cn)").matcher(t);
        if (m.matches()) return m.group(1); m = java.util.regex.Pattern.compile("(?i)quickconnect\\.(to|cn)/([a-z][a-z0-9-]{0,62})").matcher(t);
        if (m.matches()) return m.group(2); return t.matches("(?i)[a-z][a-z0-9-]{0,62}") && !t.equalsIgnoreCase("localhost") ? t : null;
    }
    private final String id, tld; private String region = ""; private JSONObject server, service, dns;
    Quick(String id, String tld) { this.id = id; this.tld = tld; }

    Found find(final Probe probe, boolean pinned) throws IOException {
        String control = ask(CENTER + tld + "/Serv.php", "get_server_info");
        final String ez = md5(server.optString("serverID")); List<String> direct = direct(pinned);
        ExecutorService ex = Executors.newFixedThreadPool(Math.max(1, Math.min(8, direct.size())));
        try { // all at once, but the best of those that answer is taken: they stand in the order of preference
            List<Future<Boolean>> f = new ArrayList<Future<Boolean>>();
            for (final String u : direct) f.add(ex.submit(new Callable<Boolean>() { public Boolean call() { try { return probe.is(u, false, ez); } catch (IOException e) { return false; } } }));
            for (int i = 0; i < f.size(); i++) try { if (f.get(i).get()) return new Found(direct.get(i), false); } catch (ExecutionException e) { } catch (InterruptedException e) { throw new InterruptedIOException(); }
        } finally { ex.shutdownNow(); }
        String host = name(control) ? "https://" + control + "/Serv.php" : CENTER + tld + "/Serv.php";
        try { ask(host, "request_tunnel"); } catch (IOException e) { if (region.length() == 0) throw e; } // the relay may be up already
        if (!region.matches("[a-z0-9-]{2,12}")) throw new IOException("QUICK none");
        String relay = String.format(Locale.ROOT, RELAY, id, region, tld); IOException last = null;
        for (int i = 0; i < 3; i++) { // the tunnel takes a moment to come up
            try { if (probe.is(relay, true, ez)) return new Found(relay, true); } catch (IOException e) { last = e; }
            try { Thread.sleep(700); } catch (InterruptedException e) { throw new InterruptedIOException(); }
        }
        throw last instanceof Syno.CertError ? last : new IOException("QUICK none");
    }
    private static boolean name(String h) { return h.matches("(?i)[a-z0-9-]+\\.quickconnect\\.(to|cn)"); }

    /** Returns the regional server that looks after this NAS. */
    private String ask(String url, String cmd) throws IOException {
        for (int hop = 0; ; hop++) {
            JSONArray q = new JSONArray(), a; String site = null;
            try {
                for (String p : new String[] { "dsm_portal_https", "dsm_portal" }) q.put(new JSONObject().put("version", 1).put("command", cmd).put("stop_when_error", false).put("stop_when_success", false).put("id", p).put("serverID", id).put("is_gofile", false));
                a = new JSONArray(post(url, q.toString()));
                for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o == null) continue;
                    if (o.optInt("errno") != 0) { JSONArray s = o.optJSONArray("sites"); if (s != null && s.length() > 0 && name(s.optString(0))) site = s.optString(0); continue; }
                    JSONObject env = o.optJSONObject("env"); if (env != null) region = env.optString("relay_region", region);
                    if (o.optJSONObject("server") != null && o.optJSONObject("service") != null) { server = o.optJSONObject("server"); service = o.optJSONObject("service"); dns = o.optJSONObject("smartdns"); return env == null ? "" : env.optString("control_host"); } }
            } catch (JSONException e) { throw new IOException("QUICK odd"); }
            if (site == null || hop > 1) throw new IOException(cmd.equals("get_server_info") ? "QUICK noid" : "QUICK none"); url = "https://" + site + "/Serv.php"; // this NAS is kept in another region
        }
    }
    private static String post(String url, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setInstanceFollowRedirects(false); c.setConnectTimeout(6000); c.setReadTimeout(12000); c.setUseCaches(false); c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            OutputStream o = c.getOutputStream(); o.write(body.getBytes("UTF-8")); o.close(); if (c.getResponseCode() != 200) throw new IOException("QUICK odd");
            InputStream i = c.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] t = new byte[8192]; int n; while ((n = i.read(t)) > 0) { b.write(t, 0, n); if (b.size() > 262144) throw new IOException("QUICK odd"); } return b.toString("UTF-8");
        } finally { c.disconnect(); }
    }
    /** Addresses that need no relay, https only. Bare numbers can pass the certificate check only when the certificate is pinned. */
    private List<String> direct(boolean pinned) {
        int port = service.optInt("port", 5001), ext = service.optInt("ext_port", 0); if (ext <= 0) ext = port; Set<String> l = new LinkedHashSet<String>();
        if (dns != null) { JSONArray a = dns.optJSONArray("lan"); for (int i = 0; a != null && i < a.length(); i++) add(l, a.optString(i), a.optString(i).startsWith("syn4-") ? ext : port); add(l, dns.optString("external"), ext); add(l, dns.optString("host"), ext); }
        add(l, server.optString("ddns"), ext); add(l, server.optString("fqdn"), ext); JSONObject x = server.optJSONObject("external");
        if (pinned) { if (x != null) add(l, x.optString("ip"), ext); JSONArray a = server.optJSONArray("interface"); for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i) != null) add(l, a.optJSONObject(i).optString("ip"), port); }
        return new ArrayList<String>(l);
    }
    private static void add(Set<String> l, String h, int port) { if (l.size() < 16 && port > 0 && port < 65536 && h != null && !h.equalsIgnoreCase("NULL") && h.matches("[A-Za-z0-9.-]{3,253}")) l.add("https://" + h + ":" + port); }
    static String md5(String s) { try { StringBuilder b = new StringBuilder(); for (byte x : MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"))) b.append(String.format(Locale.ROOT, "%02x", x & 255)); return b.toString(); } catch (Exception e) { throw new RuntimeException(e); } }
}
