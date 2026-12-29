// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Immich, version 2 and later, by its published API and with an API key. For the rest of Polka it is one more space of photos: Syno hands over whatever is asked of the space IMMICH.
 *  No Android classes here, so it is tested on a plain JVM. */
final class Immich {
    static final String SPACE = "IMMICH"; static final int OLDEST = 2;
    /** What the key has to allow. Nothing about other accounts, keys, shared links or the settings of the server. */
    static final String[] NEED = "user.read asset.read asset.view asset.download asset.upload asset.update asset.delete asset.statistics timeline.read album.read album.create album.update albumAsset.create albumAsset.delete person.read person.update person.merge person.statistics memory.read map.read".split(" ");
    /** One file that the server does not take. The rest may go on. */
    static final class Bad extends IOException { final String why; Bad(String why) { super("IM bad " + why); this.why = why; } }
    private static final class Way { final String at; final Syno net; final Near near = new Near(); Way(String at, String pin) throws IOException { this.at = at; net = new Syno(at, "", "", null, pin); } }

    final String base, home; private final String key; private final Way far, close; private volatile Way now; private volatile long nowAt; private volatile int nowNets; volatile int major;
    /** Whose Immich this is: over http the key goes only where that NAS answers. */
    volatile Syno nas;
    /** home: another address of the same server for the home network, or null. */
    Immich(String base, String home, String key, String pin, String homePin) throws IOException {
        this.base = clean(base); this.home = home == null || home.length() == 0 ? null : clean(home); if (!key.matches("[\\x21-\\x7e]{16,200}")) throw new IOException("IM key"); this.key = key; far = new Way(this.base, pin); close = this.home == null ? null : new Way(this.home, homePin);
    }
    static String clean(String u) throws IOException { u = u.trim().replaceAll("/+$", "").replaceAll("(?i)/api$", ""); if (!u.matches("(?i)https?://[^\\s/?#@\\\\]+(/[^\\s?#\\\\]*)?")) throw new IOException("IM none"); return u; }

    /* ---- the wire ---- */
    /** With two addresses the one that fits the network is asked first, without the key. */
    private Way way() throws IOException {
        if (close == null) return far; Syno s = nas; int nets = s == null ? 0 : s.nets; Way w = now; if (w != null && nowNets == nets && System.currentTimeMillis() - nowAt < 60000) return w;
        synchronized (this) { w = now; if (w != null && nowNets == nets && System.currentTimeMillis() - nowAt < 60000) return w; boolean in = s == null || s.atHome() || s.homeAt() == null; Way a = in ? close : far, b = in ? far : close; w = pong(a) || !pong(b) ? a : b; now = w; nowNets = nets; nowAt = System.currentTimeMillis(); return w; }
    }
    private static boolean pong(Way w) { HttpURLConnection c = null; try { c = w.net.conn(w.at, "/api/server/ping", false); c.setConnectTimeout(2500); c.setReadTimeout(4000); return c.getResponseCode() == 200 && new String(all(c, 4096), "UTF-8").contains("pong"); } catch (IOException e) { return false; } finally { if (c != null) c.disconnect(); } }
    private HttpURLConnection conn(Way w, String m, String path, int wait) throws IOException {
        w.near.check(nas, w.at, "IM"); HttpURLConnection c = w.net.conn(w.at, "/api/" + path, false); c.setConnectTimeout(8000); c.setReadTimeout(wait); method(c, m); c.setRequestProperty("Accept", "application/json"); c.setRequestProperty("x-api-key", key); return c;
    }
    /** Java on a computer does not know PATCH, Android does. */
    private static void method(HttpURLConnection c, String m) throws IOException { try { c.setRequestMethod(m); } catch (ProtocolException e) { try { java.lang.reflect.Field f = HttpURLConnection.class.getDeclaredField("method"); f.setAccessible(true); f.set(c, m); } catch (Exception x) { throw e; } } }
    private static byte[] all(HttpURLConnection c, int most) throws IOException {
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream(); if (in == null) return new byte[0]; ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[32768]; int n;
        try { while ((n = in.read(b)) > 0) { if (o.size() + n > most) throw new IOException("IM big"); o.write(b, 0, n); } } finally { in.close(); } return o.toByteArray();
    }
    private static void send(HttpURLConnection c, byte[] b) throws IOException { c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.length); OutputStream o = c.getOutputStream(); try { o.write(b); } finally { o.close(); } }
    /** A server that is away must not look like a NAS that is away. */
    private IOException why(Way w, IOException e) { String m = String.valueOf(e.getMessage()); if (e instanceof Syno.Halt || e instanceof Syno.SizeError || e instanceof FileNotFoundException || e instanceof Bad || m.startsWith("IM ")) return e; IOException x = w.net.map(e); if (x instanceof Syno.CertError) return new IOException("IM cert"); now = null; return new IOException("IM off", e); }
    private static String word(byte[] b) { String t = ""; try { JSONObject x = new JSONObject(new String(b, "UTF-8")); Object m = x.opt("message"); if (m instanceof JSONArray) { StringBuilder s = new StringBuilder(); for (int i = 0; i < ((JSONArray) m).length() && i < 3; i++) s.append(i > 0 ? "; " : "").append(((JSONArray) m).opt(i)); t = s.toString(); } else if (m != null) t = String.valueOf(m); JSONArray er = x.optJSONArray("errors"); if (er != null && er.length() > 0 && t.length() < 40) t += ": " + er.opt(0); } catch (Exception e) { } t = t.replaceAll("[\\p{Cntrl}]+", " ").trim(); return t.length() > 240 ? t.substring(0, 240) : t; }
    private static IOException refusal(int r, byte[] b) {
        String t = word(b); if (r / 100 == 3) return new IOException("IM moved"); if (r == 401) return new IOException("IM auth"); if (r == 403) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("([a-zA-Z]+\\.[a-zA-Z]+)\\s*$").matcher(t); return new IOException("IM deny" + (m.find() ? " " + m.group(1) : "")); }
        if (r == 502 || r == 503 || r == 504) return new IOException("IM off"); return t.length() == 0 ? new IOException(r == 404 ? "IM none" : "IM say HTTP " + r) : new IOException("IM say " + t);
    }

    /* ---- what the page may ask ---- */
    private static final String ID = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";
    static boolean id(String s) { return s != null && s.matches(ID); }
    /** Nothing here reaches other accounts, keys, shared links or settings. EDIT: a change of something that is there. */
    static boolean may(String m, String p) {
        if (m.equals("GET")) return p.matches("server/(version|features)|users/me|timeline/buckets?|assets/(statistics|" + ID + ")|people(/" + ID + "(/statistics)?)?|albums(/" + ID + ")?|memories|map/markers|search/cities");
        if (m.equals("POST")) return p.matches("search/(smart|metadata)|albums|people/" + ID + "/merge|trash/restore/assets"); if (m.equals("PUT")) return p.matches("people|albums/" + ID + "/assets");
        if (m.equals("EDIT")) return p.matches("assets|(assets|people|albums)/" + ID); return m.equals("DELETE") && p.matches("assets|albums/" + ID + "/assets");
    }
    private int major() throws IOException, JSONException { int v = major; if (v == 0) { Object o = raw("GET", "server/version", null, null); if (!(o instanceof JSONObject) || !((JSONObject) o).has("major")) throw new IOException("IM none"); major = v = ((JSONObject) o).optInt("major"); } return v; }
    Object call(String m, String p, JSONObject q, Object body) throws IOException, JSONException {
        if (!may(m, p)) throw new IOException("IM path"); String b = body == null ? null : body.toString(); if (!m.equals("EDIT")) return raw(m, p, q, b);
        /* Changes went by PUT until version 3 and go by PATCH since version 4; of albums always by PATCH. */
        if (p.startsWith("albums")) return raw("PATCH", p, q, b); boolean patch = major() >= 4; try { return raw(patch ? "PATCH" : "PUT", p, q, b); } catch (IOException e) { if (!String.valueOf(e.getMessage()).matches("IM (none|say Cannot .*)")) throw e; major = 0; if (major() >= 4 == patch) throw e; return raw(patch ? "PUT" : "PATCH", p, q, b); } // the server has been updated meanwhile
    }
    private Object raw(String m, String p, JSONObject q, String body) throws IOException, JSONException {
        StringBuilder u = new StringBuilder(p); char sep = '?'; if (q != null) for (Iterator<String> i = q.keys(); i.hasNext(); ) { String k = i.next(); if (q.isNull(k)) continue; u.append(sep).append(Syno.enc(k)).append('=').append(Syno.enc(String.valueOf(q.get(k)))); sep = '&'; }
        Way w = way(); HttpURLConnection c = null; try { c = conn(w, m, u.toString(), 60000); if (body != null) send(c, body.getBytes("UTF-8")); int r = c.getResponseCode(); byte[] b = all(c, 48 << 20); if (r / 100 != 2) throw refusal(r, b);
            String t = new String(b, "UTF-8").trim(); if (t.length() == 0) return JSONObject.NULL; char f = t.charAt(0); if (f == '<') throw new IOException("IM none"); return f == '{' ? new JSONObject(t) : f == '[' ? new JSONArray(t) : (Object) t;
        } catch (JSONException e) { throw new IOException("IM none"); } catch (OutOfMemoryError e) { throw new IOException("IM big"); } catch (IOException e) { throw why(w, e); } finally { if (c != null) c.disconnect(); }
    }

    /* ---- the first meeting ---- */
    /** What answers there and for whom: { version, id, name, lacks: what the key does not allow }. */
    JSONObject who() throws IOException, JSONException {
        major = 0; int v = major(); JSONObject n = (JSONObject) raw("GET", "server/version", null, null); String ver = v + "." + n.optInt("minor") + "." + n.optInt("patch"); if (v < OLDEST) throw new IOException("IM old " + ver);
        Object k = raw("GET", "api-keys/me", null, null); Set<String> has = new HashSet<String>(); JSONArray l = k instanceof JSONObject ? ((JSONObject) k).optJSONArray("permissions") : null; for (int i = 0; l != null && i < l.length(); i++) has.add(l.optString(i)); JSONArray no = new JSONArray(); if (l != null && !has.contains("all")) for (String s : NEED) if (!has.contains(s) && !(v < 3 && s.equals("map.read"))) no.put(s);
        Object me = raw("GET", "users/me", null, null); if (!(me instanceof JSONObject) || !id(((JSONObject) me).optString("id"))) throw new IOException("IM none"); return new JSONObject().put("version", ver).put("id", ((JSONObject) me).getString("id")).put("name", ((JSONObject) me).optString("name")).put("lacks", no);
    }
    /** Some releases of version 2 know no right to the map and refuse a key that asks for it. */
    private static List<String> need(boolean map) { List<String> l = new ArrayList<String>(Arrays.asList(NEED)); if (!map) l.remove("map.read"); return l; }
    /** Signs in once, makes a key that may only what Polka needs and signs out. Neither the login nor the password is kept. */
    static String keyFor(String at, String pin, Syno nas, String mail, String pass) throws IOException, JSONException {
        Way w = new Way(clean(at), pin); w.near.check(nas, w.at, "IM"); String token = null; Immich t = new Immich(at, null, "0123456789abcdef", pin, null);
        try { int v = ((JSONObject) plain(w, "GET", "server/version", null, null)).optInt("major"); if (v == 0) throw new IOException("IM none"); if (v < OLDEST) throw new IOException("IM old " + v);
            token = ((JSONObject) plain(w, "POST", "auth/login", new JSONObject().put("email", mail).put("password", pass), null)).optString("accessToken"); if (token.length() == 0) throw new IOException("IM none");
            JSONObject made; try { made = (JSONObject) plain(w, "POST", "api-keys", new JSONObject().put("name", "Polka").put("permissions", new JSONArray(need(true))), token); } catch (IOException e) { if (v > 2 || !String.valueOf(e.getMessage()).startsWith("IM say ")) throw e; made = (JSONObject) plain(w, "POST", "api-keys", new JSONObject().put("name", "Polka").put("permissions", new JSONArray(need(false))), token); } String s = made.optString("secret"); if (s.length() == 0) throw new IOException("IM none"); return s;
        } catch (ClassCastException e) { throw new IOException("IM none"); } catch (IOException e) { if (e instanceof Syno.CertError) throw e; throw t.why(w, e); } finally { if (token != null) try { plain(w, "POST", "auth/logout", new JSONObject(), token); } catch (Exception e) { } }
    }
    private static Object plain(Way w, String m, String p, JSONObject body, String token) throws IOException {
        HttpURLConnection c = w.net.conn(w.at, "/api/" + p, false); try { c.setConnectTimeout(8000); c.setReadTimeout(30000); c.setRequestMethod(m); c.setRequestProperty("Accept", "application/json"); if (token != null) c.setRequestProperty("Authorization", "Bearer " + token); if (body != null) send(c, body.toString().getBytes("UTF-8")); int r = c.getResponseCode(); byte[] b = all(c, 1 << 20); if (r == 401 && p.equals("auth/login")) { String t = word(b); throw new IOException(t.toLowerCase(Locale.ROOT).contains("disabled") ? "IM nopass" : "IM login"); } if (r / 100 != 2) throw refusal(r, b); String t = new String(b, "UTF-8").trim(); return t.length() == 0 || t.charAt(0) == '<' ? JSONObject.NULL : new JSONObject(t); }
        catch (JSONException e) { throw new IOException("IM none"); } catch (IOException e) { throw w.net.map(e); } finally { c.disconnect(); }
    }
    /** Tells a certificate that has to be confirmed by the person. */
    static void greet(String at, String pin) throws IOException { Way w = new Way(clean(at), pin); HttpURLConnection c = w.net.conn(w.at, "/api/server/ping", false); try { c.setConnectTimeout(8000); c.setReadTimeout(15000); int r = c.getResponseCode(); if (r / 100 == 3) throw new IOException("IM moved"); if (r != 200 || !new String(all(c, 4096), "UTF-8").contains("pong")) throw new IOException("IM none"); } catch (IOException e) { IOException x = w.net.map(e); if (x instanceof Syno.CertError || String.valueOf(x.getMessage()).startsWith("IM ")) throw x; throw new IOException("IM off", x); } finally { c.disconnect(); } }

    /* ---- files, asked for in the words of Photos ---- */
    /** api: IMMICH.Thumbnail, IMMICH.Download (the original), IMMICH.Shown (the same with what was edited in Immich) or IMMICH.Play (the film as the server gives it to browsers). */
    HttpURLConnection open(String api, Map<String, String> p, String range) throws IOException {
        String id = p.get("id"), size = String.valueOf(p.get("size")).replace("\"", ""), what = api.substring(api.indexOf('.') + 1); if (!id(id)) throw new IOException("IM path"); String now_ = ""; try { if (major() >= 3) now_ = "edited=true"; } catch (JSONException e) { throw new IOException("IM none"); }
        String u = what.equals("Thumbnail") ? String.valueOf(p.get("type")).contains("person") ? "people/" + id + "/thumbnail" : "assets/" + id + "/thumbnail?size=" + (size.equals("sm") ? "thumbnail" : "preview") + (now_.isEmpty() ? "" : "&" + now_) : what.equals("Play") ? "assets/" + id + "/video/playback" : "assets/" + id + "/original" + (now_.isEmpty() || !what.equals("Shown") ? "" : "?" + now_);
        Way w = way(); HttpURLConnection c = null; boolean ok = false;
        try { c = conn(w, "GET", u, 60000); c.setRequestProperty("Accept", "*/*"); if (range != null) { c.setRequestProperty("Range", range); c.setRequestProperty("Accept-Encoding", "identity"); } int r = c.getResponseCode(); if (r == 416) throw new IOException("HTTP 416"); if (r == 404) throw new FileNotFoundException(); if (r != 200 && r != 206) throw refusal(r, all(c, 1 << 16)); ok = true; return c; }
        catch (IOException e) { if ("HTTP 416".equals(e.getMessage())) throw e; throw why(w, e); } finally { if (!ok && c != null) c.disconnect(); }
    }

    /* ---- sending ---- */
    static String sha1(Syno.Source src, long size, Syno.Progress pr) throws IOException {
        MessageDigest m; try { m = MessageDigest.getInstance("SHA-1"); } catch (NoSuchAlgorithmException e) { throw new IOException(e); } InputStream in = src.open(); long d = 0; try { byte[] b = new byte[131072]; int n; while ((n = in.read(b)) > 0) { m.update(b, 0, n); d += n; pr.at(0); } } finally { in.close(); }
        if (d != size) throw new Syno.SizeError(); StringBuilder s = new StringBuilder(); for (byte x : m.digest()) s.append(String.format("%02x", x & 255)); return s.toString();
    }
    /** What the server knows of these files: by the checksum of each { assetId, isTrashed }. */
    private Map<String, JSONObject> known(Collection<String> sums) throws IOException {
        Map<String, JSONObject> r = new HashMap<String, JSONObject>(); List<String> l = new ArrayList<String>(sums);
        try { for (int i = 0; i < l.size(); i += 500) { JSONArray a = new JSONArray(); for (String s : l.subList(i, Math.min(l.size(), i + 500))) a.put(new JSONObject().put("id", s).put("checksum", s)); Object o = raw("POST", "assets/bulk-upload-check", null, new JSONObject().put("assets", a).toString()); JSONArray g = o instanceof JSONObject ? ((JSONObject) o).optJSONArray("results") : null; if (g == null) throw new IOException("IM none");
            for (int k = 0; k < g.length(); k++) { JSONObject x = g.getJSONObject(k); if ("reject".equals(x.optString("action"))) r.put(x.optString("id"), x); } } return r; } catch (JSONException e) { throw new IOException("IM none"); }
    }
    /** Those of the files that Immich says it has and not in its bin, each with its id there. */
    Map<String, String> safe(Collection<String> sums) throws IOException { Map<String, String> r = new HashMap<String, String>(); for (Map.Entry<String, JSONObject> e : known(sums).entrySet()) if ("duplicate".equals(e.getValue().optString("reason")) && id(e.getValue().optString("assetId")) && e.getValue().has("isTrashed") && !e.getValue().optBoolean("isTrashed")) r.put(e.getKey(), e.getValue().optString("assetId")); return r; }
    /** Immich answers from its memory of the upload, and a disk may have failed since. So before anything leaves the phone the server has to give the original itself, of the right length. id: its length. An answer that does not come is an error, not a "no". */
    Set<String> whole(final Map<String, Long> want) throws IOException {
        final Set<String> r = Collections.synchronizedSet(new HashSet<String>()); final Iterator<Map.Entry<String, Long>> i = want.entrySet().iterator(); final IOException[] bad = { null }; Thread[] t = new Thread[Math.min(6, want.size())];
        for (int k = 0; k < t.length; k++) { t[k] = new Thread() { public void run() { for (;;) { Map.Entry<String, Long> e; synchronized (i) { if (bad[0] != null || !i.hasNext()) return; e = i.next(); } try { if (length(e.getKey()) == e.getValue()) r.add(e.getKey()); } catch (FileNotFoundException x) { } catch (IOException x) { if (!String.valueOf(x.getMessage()).startsWith("IM say ")) synchronized (i) { bad[0] = x; } /* version 2 calls a file that is gone from its disk an error of its own: that one stays on the phone */ } catch (RuntimeException x) { synchronized (i) { bad[0] = new IOException("IM none"); } } } } }; t[k].start(); }
        try { for (Thread x : t) x.join(); } catch (InterruptedException e) { throw new Syno.Halt(); } if (bad[0] != null) throw bad[0]; return r;
    }
    private long length(String id) throws IOException { Map<String, String> p = new HashMap<String, String>(); p.put("id", id); HttpURLConnection c = open("IMMICH.Download", p, "bytes=0-0"); try { String l = c.getResponseCode() == 206 ? String.valueOf(c.getHeaderField("Content-Range")).replaceAll(".*/", "") : String.valueOf(c.getHeaderField("Content-Length")); if (c.getResponseCode() == 206 && c.getInputStream().read() < 0) return -1; return l.matches("\\d{1,18}") ? Long.parseLong(l) : -1; } finally { c.disconnect(); } }
    private static String iso(long t) { SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT); f.setTimeZone(TimeZone.getTimeZone("UTC")); return f.format(new Date(t > 0 ? t : System.currentTimeMillis())); }
    /** Whether the last file of this thread lies in the bin of Immich: it is there, but not for long. */
    static final ThreadLocal<Boolean> binned = new ThreadLocal<Boolean>();
    /** False when the server had the file already. What has been sent is asked for again: only the same checksum there counts as done. */
    boolean upload(String name, long size, long mtime, Syno.Source src, Syno.Progress pr) throws IOException {
        binned.set(false); String sum = sha1(src, size, pr); JSONObject x = known(Collections.singleton(sum)).get(sum); if (x != null) { if ("duplicate".equals(x.optString("reason"))) { binned.set(x.optBoolean("isTrashed")); return false; } throw new Bad("type"); }
        String bd = "----Polka" + UUID.randomUUID().toString().replace("-", ""), safe = name.replaceAll("[\\p{Cntrl}\\\\/]", "_"); StringBuilder h = new StringBuilder();
        for (String[] f : new String[][] { { "deviceAssetId", sum }, { "deviceId", "Polka" }, { "fileCreatedAt", iso(mtime) }, { "fileModifiedAt", iso(mtime) }, { "filename", safe } }) h.append("--").append(bd).append("\r\nContent-Disposition: form-data; name=\"").append(f[0]).append("\"\r\n\r\n").append(f[1]).append("\r\n");
        h.append("--").append(bd).append("\r\nContent-Disposition: form-data; name=\"assetData\"; filename=\"").append(safe.replace("\"", "%22")).append("\"\r\nContent-Type: application/octet-stream\r\n\r\n"); byte[] head = h.toString().getBytes("UTF-8"), tail = ("\r\n--" + bd + "--\r\n").getBytes("UTF-8");
        Way w = way(); HttpURLConnection c = null; InputStream in = null; JSONObject got;
        try { in = src.open(); c = conn(w, "POST", "assets", 300000); c.setDoOutput(true); c.setRequestProperty("x-immich-checksum", sum); c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + bd); c.setFixedLengthStreamingMode(head.length + size + tail.length); int r;
            try { OutputStream o = c.getOutputStream(); o.write(head); byte[] b = new byte[65536]; int n; long d = 0; while ((n = in.read(b)) > 0) { d += n; if (d > size) throw new Syno.SizeError(); o.write(b, 0, n); pr.at(d); } if (d != size) throw new Syno.SizeError(); o.write(tail); o.close(); r = c.getResponseCode(); }
            catch (Syno.SizeError e) { throw e; } catch (Syno.Halt e) { throw e; } catch (IOException e) { int k = 0; try { k = c.getResponseCode(); } catch (IOException | RuntimeException z) { } if (k < 400) throw e; r = k; } // a proxy may refuse a large file before it has come whole
            if (r == 413) throw new Bad("big"); byte[] b = all(c, 1 << 20); String t = word(b); if (r == 400 && t.toLowerCase(Locale.ROOT).contains("quota")) throw new IOException("IM quota"); if (r == 400 && t.toLowerCase(Locale.ROOT).contains("unsupported")) throw new Bad("type"); if (r == 400 || r == 415 || r == 422 || r == 500) throw new Bad(t.length() > 0 ? t : "HTTP " + r); if (r / 100 != 2) throw refusal(r, b);
            got = new JSONObject(new String(b, "UTF-8"));
        } catch (JSONException e) { throw new IOException("IM none"); } catch (IOException e) { throw why(w, e); } finally { if (in != null) in.close(); if (c != null) c.disconnect(); }
        JSONObject y = known(Collections.singleton(sum)).get(sum); if (y == null || !y.optString("assetId").equals(got.optString("id"))) throw new Bad("differs"); return !"duplicate".equals(got.optString("status"));
    }
}
