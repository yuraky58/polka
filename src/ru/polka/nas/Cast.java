// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import org.json.*;

/** Shows a file on a TV with Google Cast, the way galleries do, without the services of Google: a message is a length and a small protobuf over TLS. Pure Java. */
final class Cast {
    static int PORT = 8009; private static final String APP = "CC1AD845", NS = "urn:x-cast:com.google.cast.", LINK = NS + "tp.connection", BEAT = NS + "tp.heartbeat", HOME = NS + "receiver", MEDIA = NS + "media", ME = "sender-0", HUB = "receiver-0"; // the plain player that every such TV has
    private static Cast now; private static final Set<String> not = Collections.synchronizedSet(new HashSet<String>());

    private final String host; private final SSLSocket k; private final OutputStream out; private final BlockingQueue<JSONObject> in = new LinkedBlockingQueue<JSONObject>(); private volatile boolean dead; private int asked; private volatile String app, session; private volatile long used = System.currentTimeMillis();

    /** False when the TV has no Cast at all, then DLNA is left. Throws when it has one, but did not show. */
    static synchronized boolean show(String host, String url, String title, String mime) throws IOException {
        if (not.contains(host)) return false;
        for (int i = 0; ; i++) {
            if (now != null && (now.dead || !now.host.equals(host))) { now.shut(); now = null; }
            boolean old = now != null; if (!old) try { now = new Cast(host); } catch (ConnectException e) { not.add(host); return false; } catch (SocketTimeoutException e) { not.add(host); return false; } catch (SSLException e) { not.add(host); return false; }
            try { now.play(url, title, mime); return true; } catch (IOException e) { boolean gone = now.dead; now.shut(); now = null; if (old && i == 0 && (gone || "CAST".equals(e.getMessage()))) continue; throw e; } // the line had been dropped meanwhile
        }
    }
    static synchronized boolean stop() { if (now == null) return false; try { if (now.session != null) now.say(HUB, HOME, new JSONObject().put("type", "STOP").put("sessionId", now.session).put("requestId", ++now.asked)); } catch (Exception e) { } now.shut(); now = null; return true; }
    /** Forget which hosts had no Cast: another search, another network. */
    static void anew() { not.clear(); }

    private Cast(String host) throws IOException {
        this.host = host; Socket raw = new Socket(); raw.connect(new InetSocketAddress(host, PORT), 2500);
        try { // The certificate of a TV is made by itself, there is nobody to vouch for it. Nothing secret goes over this line: only the address of one file, open to this very TV alone.
            SSLContext c = SSLContext.getInstance("TLS"); c.init(null, new TrustManager[] { new X509TrustManager() { public void checkClientTrusted(X509Certificate[] a, String b) { } public void checkServerTrusted(X509Certificate[] a, String b) { } public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; } } }, null);
            raw.setSoTimeout(5000); k = (SSLSocket) c.getSocketFactory().createSocket(raw, host, PORT, true); k.startHandshake(); k.setSoTimeout(0); out = k.getOutputStream();
        } catch (java.security.GeneralSecurityException e) { raw.close(); throw new IOException(e); } catch (IOException e) { raw.close(); throw e; }
        Thread r = new Thread("cast") { public void run() { read(); } }; r.setDaemon(true); r.start();
        Thread b = new Thread("cast beat") { public void run() { try { while (!dead && System.currentTimeMillis() - used < 1800000L) { Thread.sleep(5000); say(HUB, BEAT, new JSONObject().put("type", "PING")); } } catch (Exception e) { } shut(); } }; b.setDaemon(true); b.start();
    }
    private void shut() { dead = true; try { k.close(); } catch (IOException e) { } in.offer(new JSONObject()); }
    private void play(String url, String title, String mime) throws IOException {
        try {
            used = System.currentTimeMillis();
            if (app == null) {
                say(HUB, LINK, new JSONObject().put("type", "CONNECT")); in.clear(); say(HUB, HOME, new JSONObject().put("type", "LAUNCH").put("appId", APP).put("requestId", ++asked)); long end = System.currentTimeMillis() + 15000;
                while (app == null) { JSONObject m = next(end); if (m.optString("type").equals("LAUNCH_ERROR")) throw new IOException("CAST"); JSONObject s = m.optJSONObject("status"); JSONArray l = s == null ? null : s.optJSONArray("applications"); for (int i = 0; l != null && i < l.length(); i++) { JSONObject a = l.optJSONObject(i); if (a != null && a.optString("appId").equals(APP) && a.optString("transportId").length() > 0) { app = a.optString("transportId"); session = a.optString("sessionId"); } } }
                say(app, LINK, new JSONObject().put("type", "CONNECT"));
            }
            boolean film = mime.startsWith("video"); in.clear(); int id = ++asked;
            say(app, MEDIA, new JSONObject().put("type", "LOAD").put("requestId", id).put("sessionId", session).put("autoplay", true).put("currentTime", 0).put("media", new JSONObject().put("contentId", url).put("contentType", mime).put("streamType", film ? "BUFFERED" : "NONE").put("metadata", new JSONObject().put("metadataType", film ? 0 : 4).put("title", title))));
            for (long end = System.currentTimeMillis() + 15000; ; ) {
                JSONObject m = next(end); String t = m.optString("type"); if (m.optInt("requestId") == id && (t.equals("LOAD_FAILED") || t.equals("LOAD_CANCELLED") || t.equals("INVALID_REQUEST") || t.equals("INVALID_PLAYER_STATE"))) throw new IOException("CASTFILE");
                if (t.equals("CLOSE")) { app = null; throw new IOException("CAST"); }
                JSONArray l = t.equals("MEDIA_STATUS") ? m.optJSONArray("status") : null; JSONObject s = l == null ? null : l.optJSONObject(0); if (s == null) continue; if (s.optString("idleReason").equals("ERROR")) throw new IOException("CASTFILE"); if (m.optInt("requestId") == id) return;
            }
        } catch (JSONException e) { throw new IOException(e); }
    }
    private JSONObject next(long end) throws IOException { try { JSONObject m = in.poll(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS); if (m == null || dead && m.length() == 0) throw new IOException("CAST"); return m; } catch (InterruptedException e) { throw new InterruptedIOException(); } }

    // ---- the wire
    static byte[] pack(String from, String to, String ns, String text) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); b.write(8); b.write(0); field(b, 2, from); field(b, 3, to); field(b, 4, ns); b.write(40); b.write(0); field(b, 6, text); byte[] m = b.toByteArray();
        ByteArrayOutputStream o = new ByteArrayOutputStream(); new DataOutputStream(o).writeInt(m.length); o.write(m); return o.toByteArray();
    }
    private static void field(ByteArrayOutputStream b, int n, String s) throws IOException { byte[] x = s.getBytes("UTF-8"); b.write(n << 3 | 2); int l = x.length; while (l > 127) { b.write(l & 127 | 128); l >>>= 7; } b.write(l); b.write(x); }
    /** From, to, namespace and text; the rest of a message is passed over. */
    static String[] open(byte[] m) throws IOException {
        String[] r = new String[7]; int[] at = { 0 };
        while (at[0] < m.length) { long tag = num(m, at); int kind = (int) (tag & 7), n = (int) (tag >>> 3); if (kind == 0) num(m, at); else if (kind == 2) { long l = num(m, at); if (l < 0 || l > m.length - at[0]) throw new IOException("cast"); if (n < 7) r[n] = new String(m, at[0], (int) l, "UTF-8"); at[0] += (int) l; } else throw new IOException("cast"); }
        return r;
    }
    private static long num(byte[] m, int[] at) throws IOException { long v = 0; for (int s = 0; s < 64; s += 7) { if (at[0] >= m.length) throw new IOException("cast"); int x = m[at[0]++]; v |= (long) (x & 127) << s; if (x >= 0) return v; } throw new IOException("cast"); }
    private void say(String to, String ns, JSONObject o) throws IOException { byte[] b = pack(ME, to, ns, o.toString()); synchronized (out) { out.write(b); out.flush(); } }
    private void read() {
        try { DataInputStream i = new DataInputStream(new BufferedInputStream(k.getInputStream()));
            for (;;) { int n = i.readInt(); if (n < 0 || n > 1 << 20) break; byte[] b = new byte[n]; i.readFully(b); String[] f = open(b); if (f[6] == null) continue; JSONObject o; try { o = new JSONObject(f[6]); } catch (JSONException e) { continue; }
                if (BEAT.equals(f[4])) { if (o.optString("type").equals("PING")) say(f[2] == null ? HUB : f[2], BEAT, new JSONObject("{\"type\":\"PONG\"}")); continue; }
                if (app != null && o.optString("type").equals("RECEIVER_STATUS")) { JSONObject s = o.optJSONObject("status"); JSONArray l = s == null ? null : s.optJSONArray("applications"); boolean here = false; for (int j = 0; l != null && j < l.length(); j++) here |= l.optJSONObject(j) != null && l.optJSONObject(j).optString("transportId").equals(app); if (!here) app = null; } // somebody else took the screen
                in.offer(o); }
        } catch (IOException e) { } catch (JSONException e) { } shut();
    }

    // ---- who is there: one question by mDNS, answered straight to us
    static List<String[]> find(int ms, SocketAddress to) throws IOException {
        Map<String, String> r = new LinkedHashMap<String, String>(); DatagramSocket s = new DatagramSocket();
        try { ByteArrayOutputStream q = new ByteArrayOutputStream(); q.write(new byte[] { 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0 }); for (String p : new String[] { "_googlecast", "_tcp", "local" }) { q.write(p.length()); q.write(p.getBytes("US-ASCII")); } q.write(new byte[] { 0, 0, 12, (byte) 128, 1 }); byte[] x = q.toByteArray(); if (to == null) to = new InetSocketAddress("224.0.0.251", 5353);
            long end = System.currentTimeMillis() + ms; int sent = 0; byte[] b = new byte[9000];
            while (System.currentTimeMillis() < end) { if (sent < 3) { s.send(new DatagramPacket(x, x.length, to)); sent++; } s.setSoTimeout(Math.max(1, Math.min(700, (int) (end - System.currentTimeMillis())))); DatagramPacket p = new DatagramPacket(b, b.length); try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
                String t = new String(b, 0, p.getLength(), "ISO-8859-1"); if (!t.contains("_googlecast")) continue; String name = ""; int i = t.indexOf("fn="); if (i > 0) { int l = t.charAt(i - 1); if (l > 3 && i + l <= t.length()) name = new String(t.substring(i + 3, i + l).getBytes("ISO-8859-1"), "UTF-8"); } String h = p.getAddress().getHostAddress(); if (!r.containsKey(h) || name.length() > 0) r.put(h, name.length() > 0 ? name : h); }
        } finally { s.close(); }
        List<String[]> l = new ArrayList<String[]>(); for (Map.Entry<String, String> e : r.entrySet()) l.add(new String[] { e.getKey(), e.getValue() }); return l;
    }
}
