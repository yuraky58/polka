// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Cameras of Surveillance Station. No Android classes here, so it can be tested on a plain JVM. The keys that open a stream stay in this class: the page never sees them. */
final class Cams {
    static final String CAM = "SYNO.SurveillanceStation.Camera", PTZ = "SYNO.SurveillanceStation.PTZ", REC = "SYNO.SurveillanceStation.Recording";
    private static final int BIG = 8 << 20;

    // ---- the list

    static JSONArray list(Syno s) throws IOException, JSONException {
        if (!s.has(CAM)) throw new Syno.ApiError(102, CAM);
        JSONArray l = s.data(CAM, 9, "List", new JSONObject().put("offset", 0).put("limit", -1).put("basic", true).put("streamInfo", true).put("blPrivilege", true).put("privCamType", 1), false).optJSONArray("cameras"), out = new JSONArray();
        for (int i = 0; l != null && i < l.length(); i++) { JSONObject c = l.optJSONObject(i); if (c == null) continue; int id = c.optInt("id", c.optInt("cameraId", -1)); if (id < 0) continue;
            String n = c.optString("newName").trim(); if (n.length() == 0) n = c.optString("name").trim(); if (n.length() == 0) n = Say.t("Камера {0}", id);
            // Before version 9 of this API a camera is described by "enabled", since then by a status where 1 is "normal".
            int st = c.has("enabled") || c.has("camStatus") ? c.optBoolean("enabled", true) ? 1 : 7 : c.optInt("status", 1);
            out.put(new JSONObject().put("id", id).put("name", n).put("st", st).put("model", (c.optString("vendor") + " " + c.optString("model")).trim())); }
        return out;
    }
    /** What this camera can do. A camera that says nothing about it cannot. */
    static JSONObject can(Syno s, int cam) throws IOException, JSONException {
        JSONObject o = new JSONObject().put("move", false).put("zoom", false).put("spots", new JSONArray()), c;
        try { c = s.data(CAM, 9, "GetCapabilityByCamId", new JSONObject().put("cameraId", cam), false); } catch (Syno.ApiError e) { return o; }
        if (!s.has(PTZ)) return o; o.put("move", c.optInt("ptzPan") > 0 || c.optInt("ptzTilt") > 0).put("zoom", c.optInt("ptzZoom") > 0);
        if (c.optInt("ptzPresetNumber") > 0) try { JSONArray l = s.data(PTZ, 3, "ListPreset", new JSONObject().put("cameraId", cam).put("offset", 0).put("limit", 100), false).optJSONArray("presets"), r = new JSONArray(); for (int i = 0; l != null && i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x != null && x.optInt("id", -1) >= 0) r.put(new JSONObject().put("id", x.optInt("id")).put("name", x.optString("name"))); } o.put("spots", r); } catch (Syno.ApiError e) { }
        return o;
    }

    // ---- turning

    private static final Set<String> WAYS = new HashSet<String>(Arrays.asList("up", "down", "left", "right")); static long LONGEST = 10000, AGAIN = 1500; private static int turns;
    /** What still has to be stopped: camera and axis, and the number of the start. */
    private static final Map<String, Integer> turning = new HashMap<String, Integer>();
    /** on: starts to move or stops. The stop is also sent by itself after ten seconds, and one that did not get through is sent again: should the phone lose the network under a finger, the camera must not turn for ever. */
    static void move(final Syno s, final int cam, final String way, boolean on) throws IOException, JSONException {
        boolean zoom = way.equals("in") || way.equals("out"); if (!zoom && !WAYS.contains(way)) throw new IllegalArgumentException("way"); String k = System.identityHashCode(s) + ":" + cam + (zoom ? "z" : "m"); Integer my;
        if (on) { synchronized (turning) { my = ++turns; turning.put(k, my); } halt(s, cam, way, k, my, LONGEST); send(s, cam, way, true); return; } // also if the answer to the start is lost: it may have got through
        synchronized (turning) { my = turning.get(k); }
        try { send(s, cam, way, false); } catch (IOException e) { if (my != null) halt(s, cam, way, k, my, AGAIN); throw e; } done(k, my);
    }
    private static void done(String k, Integer my) { synchronized (turning) { if (my != null && my.equals(turning.get(k))) turning.remove(k); } }
    private static void halt(final Syno s, final int cam, final String way, final String k, final Integer my, final long after) {
        Thread t = new Thread("turn") { public void run() { long rest = after; for (int i = 0; i < 40; i++, rest = AGAIN) { try { Thread.sleep(rest); } catch (InterruptedException e) { return; } synchronized (turning) { if (!my.equals(turning.get(k))) return; } try { send(s, cam, way, false); done(k, my); return; } catch (Exception e) { /* once more */ } } } }; t.setDaemon(true); t.start();
    }
    private static void send(Syno s, int cam, String way, boolean on) throws IOException, JSONException {
        boolean zoom = way.equals("in") || way.equals("out"); JSONObject d = new JSONObject().put("cameraId", cam).put(zoom ? "control" : "direction", way).put("moveType", on ? "Start" : "Stop"); if (!zoom) d.put("speed", 3);
        s.data(PTZ, 3, zoom ? "Zoom" : "Move", d, false);
    }
    static void spot(Syno s, int cam, int id) throws IOException, JSONException { s.data(PTZ, 3, "GoPreset", new JSONObject().put("cameraId", cam).put("presetId", id), false); }

    // ---- recordings

    private static final Pattern STAMP = Pattern.compile("(?<!\\d)(20\\d{6})[-_ T]?(\\d{6})(?!\\d)"), EXACT = Pattern.compile("(?<!\\d)(1[4-9]\\d{8}|2\\d{9})(?!\\d)");
    private static long secs(long t) { return t > 10000000000L ? t / 1000 : t; }
    private static long stamp(JSONObject r, String... names) { for (String n : names) { long t = secs(r.optLong(n, 0)); if (t > 1000000000L) return t; } return 0; }
    /** When a recording began, in seconds. Surveillance Station 9.3 no longer says it, but its files carry the time of the NAS in their names, and often the exact moment too. 0: unknown. */
    static long began(JSONObject r, TimeZone z) {
        long t = stamp(r, "startTime", "start_time", "start", "beginTime"); if (t > 0) return t; String f = r.optString("filePath", r.optString("path")); f = f.substring(f.lastIndexOf('/') + 1);
        Matcher m = STAMP.matcher(f), x = EXACT.matcher(f); long at = 0; if (m.find()) try { SimpleDateFormat d = new SimpleDateFormat("yyyyMMddHHmmss", Locale.ROOT); d.setTimeZone(z); d.setLenient(false); at = d.parse(m.group(1) + m.group(2)).getTime() / 1000; } catch (java.text.ParseException e) { }
        while (x.find()) { long y = Long.parseLong(x.group(1)); if (at == 0 || Math.abs(y - at) < 93600) return y; } return at;
    }
    /** Some versions count in megabytes under the name of bytes. No recording is smaller than a hundred kilobytes. */
    static long size(JSONObject r) { long b = r.optLong("sizeByte", r.optLong("event_size_bytes", r.optLong("eventSize", 0))); return b > 0 && b < 100000 ? b << 20 : b; }
    /** What an entry looks like, for the report: names of the fields and the path with every letter and digit hidden. */
    static String shape(JSONObject r) { List<String> k = new ArrayList<String>(); for (Iterator<String> i = r.keys(); i.hasNext(); ) k.add(i.next()); Collections.sort(k); return Say.t("{0}, файл {1}", k.toString().replaceAll("[\\[\\],]", ""), r.optString("filePath").replaceAll("\\p{L}", "a").replaceAll("\\d", "9")); }
    /** Continuous or by hand is one thing, what a camera has noticed is another. */
    static final String NOTICED = "2,3,4,7";
    static JSONObject records(Syno s, int cam, long from, long to, TimeZone z) throws IOException, JSONException {
        JSONObject ask = new JSONObject().put("cameraIds", String.valueOf(cam)).put("fromTime", from).put("toTime", to).put("offset", 0).put("limit", 500), d = s.data(REC, 6, "List", ask, false); JSONArray l = d.optJSONArray("recordings"); if (l == null) l = d.optJSONArray("events"); String shape = "";
        List<JSONObject> r = new ArrayList<JSONObject>(); Map<Integer, JSONObject> more = null; for (int i = 0; l != null && i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x == null) continue; int id = x.optInt("id", x.optInt("eventId", -1)); if (id < 0) continue; long at = began(x, z), end = stamp(x, "stopTime", "stop_time", "endTime"); if (shape.length() == 0) shape = shape(x);
            if ((at == 0 || end == 0) && more == null) { more = new HashMap<Integer, JSONObject>(); try { JSONObject e = s.data(REC, 5, "List", ask, false); JSONArray q = e.optJSONArray("events"); if (q == null) q = e.optJSONArray("recordings"); for (int n = 0; q != null && n < q.length(); n++) { JSONObject y = q.optJSONObject(n); if (y != null) more.put(y.optInt("id", y.optInt("eventId", -1)), y); if (y != null && n == 0) shape += "; v5 " + shape(y); } } catch (Syno.ApiError e) { shape += "; v5 " + e.code; } } // the version before still told the time
            if (at > 0 && end == 0 && more.containsKey(id)) { long e = stamp(more.get(id), "stopTime", "stop_time", "endTime"); if (e > at && e - at < 14400) end = e; }
            if (at == 0 && more.containsKey(id)) { JSONObject y = more.get(id); at = began(y, z); end = stamp(y, "stopTime", "stop_time", "endTime"); if (y.has("reason") && !x.has("reason")) x.put("reason", y.get("reason")); }
            String f = x.optString("filePath"), why = x.has("reason") ? "," + NOTICED + "," : ""; int dot = f.lastIndexOf('.');
            r.add(new JSONObject().put("id", id).put("at", at).put("len", at > 0 && end > at ? end - at : 0).put("size", size(x)).put("mount", x.optInt("mountId", 0)).put("arch", x.optInt("archId", 0)).put("saw", why.contains("," + x.optString("reason") + ",")).put("old", dot > 0 && f.substring(dot).equalsIgnoreCase(".avi"))); }
        Collections.sort(r, new Comparator<JSONObject>() { public int compare(JSONObject a, JSONObject b) { long x = a.optLong("at"), y = b.optLong("at"); return x != y ? x < y ? 1 : -1 : b.optInt("id") - a.optInt("id"); } });
        return new JSONObject().put("list", new JSONArray(r)).put("total", Math.max(d.optInt("total", 0), r.size())).put("shape", shape);
    }
    private static final int KEEP = 60; private static final Map<String, byte[]> seen = new LinkedHashMap<String, byte[]>(80, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) { return size() > KEEP; } }; private static final java.util.concurrent.Semaphore few = new java.util.concurrent.Semaphore(3);
    /** A small picture of what a camera recorded at a moment. The request is not in the guide; it is the one other open clients use. Kept only in the memory of the app. */
    static byte[] past(Syno s, int cam, long at, int arch, int mount) throws IOException, JSONException {
        String k = System.identityHashCode(s) + ":" + cam + ":" + at + ":" + arch + ":" + mount; synchronized (seen) { byte[] b = seen.get(k); if (b != null) return b; }
        few.acquireUninterruptibly(); try { synchronized (seen) { byte[] b = seen.get(k); if (b != null) return b; }
            Map<String, String> p = new LinkedHashMap<String, String>(); p.put("dsId", "0"); p.put("blFallbackByLoadEvt", "true"); p.put("eventInfo", new JSONArray().put(new JSONObject().put("cameraId", cam).put("archId", arch).put("mountId", mount).put("rec_group", 0).put("targetTime", at)).toString());
            JSONObject d = s.call(REC, 5, "GetThumbnail", p); JSONArray l = d.optJSONArray("list"); JSONObject o = l == null ? d : l.optJSONObject(0); String t = o == null ? "" : o.optString("thumbnail"); byte[] b = unb64(t.substring(t.indexOf(',') + 1)); if (!jpeg(b) || b.length > 2 << 20) throw new IOException("CAM blind");
            synchronized (seen) { seen.put(k, b); } return b; } finally { few.release(); }
    }
    /** Signing out: nothing that a camera has seen stays in memory. */
    static void forget() { Live.end(); synchronized (seen) { seen.clear(); } }
    static byte[] unb64(String t) { ByteArrayOutputStream o = new ByteArrayOutputStream(t.length() * 3 / 4 + 3); int v = 0, n = 0; for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); int x = c >= 'A' && c <= 'Z' ? c - 'A' : c >= 'a' && c <= 'z' ? c - 'a' + 26 : c >= '0' && c <= '9' ? c - '0' + 52 : c == '+' || c == '-' ? 62 : c == '/' || c == '_' ? 63 : -1; if (x < 0) continue; v = v << 6 | x; n += 6; if (n >= 8) { n -= 8; o.write(v >> n); } } return o.toByteArray(); }
    static Map<String, String> play(JSONObject rec) throws JSONException { Map<String, String> p = new LinkedHashMap<String, String>(); p.put("recordingId", String.valueOf(rec.getInt("id"))); p.put("mountId", String.valueOf(rec.optInt("mount"))); return p; }
    /** A picture as it is now, or a recording whole. */
    static void save(Syno s, JSONObject what, OutputStream out, Syno.Progress pr) throws IOException {
        try { if (what.has("cam")) { byte[] b = shot(s, what.getInt("cam"), 0); pr.at(b.length); out.write(b); return; }
            Map<String, String> p = new LinkedHashMap<String, String>(); p.put("id", String.valueOf(what.getInt("id"))); p.put("mountId", String.valueOf(what.optInt("mount"))); s.save(REC, 6, "Download", p, out, pr);
        } catch (JSONException e) { throw new IOException(e); }
    }
    /** How many times a camera noticed something. Fails with an ApiError where the NAS cannot count like that. */
    static int noticed(Syno s, int cam, long from, long to) throws IOException, JSONException {
        return s.data(REC, 4, "CountByCategory", new JSONObject().put("cameraIds", String.valueOf(cam)).put("fromTime", from).put("toTime", to).put("reason", NOTICED).put("limit", 0).put("locked", 0).put("evtSrcType", 0).put("evtSrcId", -1).put("blIncludeSnapshot", false).put("includeAllCam", false).put("timezoneOffset", 0), false).getInt("total");
    }

    // ---- pictures

    /** size: 0 the best, 1 middle, 2 small. */
    static byte[] shot(Syno s, int cam, int size) throws IOException { return shot(s, cam, size, null); }
    /** times: how long the NAS took to make the picture and how long the picture was on its way. */
    private static byte[] shot(Syno s, int cam, int size, long[] times) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("id", String.valueOf(cam)); p.put("cameraId", String.valueOf(cam)); p.put("profileType", String.valueOf(size));
        long t = System.currentTimeMillis(); HttpURLConnection c = s.open(CAM, 9, "GetSnapshot", p); try { InputStream in = c.getInputStream(); long u = System.currentTimeMillis(); byte[] b = whole(in); long z = System.currentTimeMillis(); if (times != null) { times[0] = u - t; times[1] = z - u; } if (!jpeg(b)) throw new IOException("CAM blind"); return b; } finally { c.disconnect(); }
    }
    static boolean jpeg(byte[] b) { return b.length > 100 && (b[0] & 255) == 0xFF && (b[1] & 255) == 0xD8; }
    private static byte[] whole(InputStream in) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[32768]; int n; try { while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > BIG) throw new IOException("BIG"); } } finally { in.close(); } return o.toByteArray(); }

    private static JSONObject paths(Syno s, int cam) throws IOException, JSONException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("idList", String.valueOf(cam)); JSONArray l = s.list(CAM, 9, "GetLiveViewPath", p); for (int i = 0; i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (o != null && o.optInt("id") == cam) return o; } throw new IOException("CAM blind");
    }
    /** The NAS names its own address, often one that is of no use outside. Only the path is taken from it, so the key never goes anywhere but to the NAS we know. */
    static String only(String url) throws IOException {
        String f; try { f = new URL(url.replace("\"", "%22")).getFile(); } catch (MalformedURLException e) { throw new IOException("CAM blind"); }
        if (!url.matches("(?s)https?://.*") || !f.matches("/web(api|man)/[A-Za-z0-9_./]+\\?[A-Za-z0-9_.=&%,:-]+") || f.contains("..")) throw new IOException("CAM blind"); return f;
    }
    private static final Pattern RTSP = Pattern.compile("rtsp://(?:([^/@\\s]+)@)?[^/@\\s]+?(?::(\\d{1,5}))?(/[A-Za-z0-9_.=&?/%-]*)");
    /** The stream with sound. It is not encrypted, so it is given out only for a private address, that is at home or over a VPN. */
    static String loud(Syno s, int cam) throws IOException, JSONException {
        String u = paths(s, cam).optString("rtspPath"); if (!near(s)) throw new IOException("CAM away"); return rtsp(u, s.host());
    }
    /** Whether the way to the NAS stays at home or inside a VPN. s.host(): the address that has just answered with the right certificate. */
    static boolean near(Syno s) throws IOException { if (s.relayed()) return false; InetAddress at = InetAddress.getByName(s.host()); return at.isSiteLocalAddress() || shared(at) && tunnel(); }
    /** 100.64.0.0/10: Tailscale gives out such addresses, but so do mobile operators... */
    static boolean shared(InetAddress a) { byte[] b = a.getAddress(); return b.length == 4 && b[0] == 100 && (b[1] & 0xC0) == 64; }
    /** ...so the phone itself must have one inside a VPN, which encrypts everything. */
    private static boolean tunnel() { try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && n.getName().matches("(tun|wg|tailscale)\\d*")) for (InetAddress a : Collections.list(n.getInetAddresses())) if (shared(a)) return true; } catch (IOException e) { } catch (RuntimeException e) { } return false; }
    static String rtsp(String u, String host) throws IOException { Matcher m = RTSP.matcher(u); if (!m.matches() || m.group(1) != null && !m.group(1).matches("[A-Za-z0-9._~%-]+:[A-Za-z0-9._~%-]+")) throw new IOException("CAM mute"); return "rtsp://" + (m.group(1) == null ? "" : m.group(1) + "@") + host + ":" + (m.group(2) == null ? "554" : m.group(2)) + m.group(3); }

    /** What decodes video: the phone (Sight.java), or nothing. */
    interface Eye { void open(String codec) throws IOException; byte[] see(byte[] b, boolean want, long ms) throws IOException; int width(); int height(); /** Frames drawn on the screen, -1: it does not draw by itself. */ int drawn(); /** Frames that came too late to be shown in time. */ int late(); /** How long the frames have to wait so that the late ones are in time, ms. */ int lead(); String about(); void close(); }
    /** The net costs money: by itself the app does not take the heaviest stream there. */
    static volatile boolean thrift;
    /** When a frame is to be shown. The clock of the camera sets the rhythm; the frames wait a little so that a late one is still in time. The stock grows when the net shows that it is too small, and melts away slowly when it is too big. */
    static final class Pace {
        static final int LEAST = 200, MOST = 1500; private boolean on; private long shift, last, spare = Long.MAX_VALUE, since; private int lead = 250, late; private double step = 66;
        long due(long ms, long now) {
            long d = ms - last; if (ms < 0) { ms = last + Math.round(step); d = 0; } if (!on || d < 0 || d > 3000) { on = true; shift = now + lead - ms; spare = Long.MAX_VALUE; since = now; } last = ms; long due = ms + shift, left = due - now;
            if (left < 0) { late++; lead = (int) Math.min(MOST, Math.max(lead, LEAST) - left + 30); shift += Math.min(-left, MOST) + 30; if (-left > MOST) shift = now + lead - ms; spare = Long.MAX_VALUE; since = now; return now; }
            spare = Math.min(spare, left); if (now - since > 8000) { if (spare > LEAST + 80 && lead > LEAST) { int by = (int) Math.min(10, spare - LEAST); shift -= by; lead = Math.max(LEAST, lead - by); } spare = Long.MAX_VALUE; since = now - 7600; } return due; }
        int late() { return late; } int lead() { return lead; }
        String about() { return Say.t("запас {0} мс, опоздало {1}", lead, late); }
    }
    interface Eyes { Eye make(); } static volatile Eyes eyes;
    /** A frame of the decoder in the order JPEG wants, every step-th point of it. small: the video keeps clear of the ends of the scale, a picture does not. */
    static byte[] nv21(java.nio.ByteBuffer y, int yr, java.nio.ByteBuffer u, java.nio.ByteBuffer v, int cr, int cp, int left, int top, int w, int h, int step, boolean small) {
        byte[] o = new byte[w * h * 3 / 2], row = new byte[w * step], L = new byte[256], C = new byte[256]; for (int i = 0; i < 256; i++) { L[i] = (byte) (small ? Math.max(0, Math.min(255, ((i - 16) * 255 + 109) / 219)) : i); C[i] = (byte) (small ? Math.max(0, Math.min(255, 128 + Math.round((i - 128) * 255f / 224))) : i); } int k = 0;
        for (int r = 0; r < h; r++) { y.position((top + r * step) * yr + left); y.get(row, 0, (w - 1) * step + 1); for (int x = 0; x < w; x++) o[k++] = L[row[x * step] & 255]; }
        for (int r = 0; r < h / 2; r++) { int at = (top / 2 + r * step) * cr + left / 2 * cp; for (int x = 0; x < w / 2; x++, at += step * cp) { o[k++] = C[v.get(at) & 255]; o[k++] = C[u.get(at) & 255]; } } return o;
    }

    /** Cuts a stream of pictures (multipart/x-mixed-replace) into pictures. */
    static final class Cut {
        interface Sink { boolean frame(byte[] b) throws IOException; }
        /** Ends when the stream ends or the sink has had enough. */
        static void read(InputStream raw, Sink to) throws IOException {
            BufferedInputStream in = new BufferedInputStream(raw, 65536); byte[] f;
            for (;;) { int len = -1; String l; boolean head = false; while ((l = line(in)) != null) { if (l.length() == 0) { if (head) break; continue; } head = true; if (l.toLowerCase(Locale.ROOT).startsWith("content-length:")) try { len = Integer.parseInt(l.substring(15).trim()); } catch (NumberFormatException e) { len = -1; } }
                if (l == null) return; if (len > BIG) throw new IOException("BIG"); f = len > 0 ? exactly(in, len) : loose(in); if (f == null) return; if (jpeg(f) && !to.frame(f)) return; }
        }
        private static String line(InputStream in) throws IOException { StringBuilder b = new StringBuilder(); int c; while ((c = in.read()) >= 0) { if (c == '\n') { int n = b.length(); if (n > 0 && b.charAt(n - 1) == '\r') b.setLength(n - 1); return b.toString(); } if (b.length() < 1000) b.append((char) c); } return null; }
        private static byte[] exactly(InputStream in, int len) throws IOException { byte[] b = new byte[len]; int at = 0, n; while (at < len) { if ((n = in.read(b, at, len - at)) < 0) return null; at += n; } return b; }
        /** Without a length: from the mark of the beginning to the mark of the end. */
        private static byte[] loose(InputStream in) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); int p = -1, c; while ((c = in.read()) >= 0) { o.write(c); if (p == 0xFF && c == 0xD9) return o.toByteArray(); if (o.size() > BIG) throw new IOException("BIG"); p = c; } return null; }
    }

    /** One camera as it is now. Runs while the page keeps asking for pictures and ends by itself a few seconds after it has stopped: nothing has to be switched off, whatever happens to the page. */
    static final class Live {
        private static Live now; static long IDLE = 5000;
        final Syno s; final int cam; private volatile long asked = System.currentTimeMillis(); private byte[] frame; private volatile int q, pace; private volatile int turn; private boolean asks; private volatile boolean busy; private long tried; static long AGAIN_ = 60000; private long no, given, got, since = System.currentTimeMillis(); private String how = "wait", bad = ""; private boolean over; private volatile HttpURLConnection c;
        private Live(Syno s, int cam, int q) { this.s = s; this.cam = cam; this.q = q; Thread t = new Thread("live") { public void run() { try { go(); } catch (RuntimeException e) { fail(new IOException("CAM blind")); } finally { halt(); } } }; t.setDaemon(true); t.start(); }
        static byte[] next(Syno s, int cam) throws IOException { return next(s, cam, 0); }
        /** q, chosen by the user and changed while it runs: 0 by itself, 1 sparing, 2 middle, 3 the original of the camera. */
        static byte[] next(Syno s, int cam, int q) throws IOException { Live l; synchronized (Live.class) { if (now == null || now.s != s || now.cam != cam || now.done()) { if (now != null) now.halt(); now = new Live(s, cam, q); } l = now; } l.pick(q); return l.next(); }
        private void pick(int to) { synchronized (this) { if (q == to) return; q = to; if (to == 0) { settle(); patience = CALM; } } anew(); }
        private void anew() { synchronized (this) { turn++; begun = 0; stock = 0; changed = System.currentTimeMillis(); asks = busy = false; flowed = 0; pace = 0; why = film = trail = ""; wide = high = 0; ticks = ticksOut = 0; got = 0; outs = since = from = System.currentTimeMillis(); } final HttpURLConnection x = c; final Closeable y = w; if (x != null || y != null) new Thread() { public void run() { if (x != null) x.disconnect(); if (y != null) try { y.close(); } catch (IOException e) { } } }.start(); }
        /** The choice reaches the camera also while the phone draws by itself and nobody asks for pictures. */
        static void choose(int cam, int q) { Live l; synchronized (Live.class) { l = now; } if (l != null && l.cam == cam && !l.done()) l.pick(q); }
        static synchronized JSONObject state(int cam) throws JSONException { if (now != null && now.cam == cam && System.currentTimeMillis() - now.stage < 4000) now.asked = System.currentTimeMillis(); return now == null || now.cam != cam ? new JSONObject().put("how", "none") : now.say(); }
        static synchronized void end() { if (now != null) now.halt(); now = null; }
        private volatile Closeable w; private String codec = "", film = ""; private int wide, high; private long made, sent, came = System.currentTimeMillis(), gap, ticks; private double speed;
        private synchronized boolean done() { return over; } private boolean wanted() { return !done() && System.currentTimeMillis() - asked < IDLE; }
        private synchronized byte[] next() throws IOException {
            asked = System.currentTimeMillis(); long end = asked + 9000, left; while (no == given && !over && (left = end - System.currentTimeMillis()) > 0) { asked = System.currentTimeMillis(); try { wait(Math.min(left, 1000)); } catch (InterruptedException e) { throw new InterruptedIOException(); } }
            if (no == given) throw new SocketTimeoutException(); given = no; return frame;
        }
        private synchronized JSONObject say() throws JSONException { long t = Math.max(1000, System.currentTimeMillis() - since), r = got * 1000 / t; if (t > 6000) { since = System.currentTimeMillis() - 3000; got = r * 3; } long now_ = System.currentTimeMillis(); double f = ticks * 1000.0 / Math.max(1000, now_ - from); if (now_ - from > 6000) { from = now_ - 3000; ticks = Math.round(f * 3); } long g = gap; gap = 0; double o = ticksOut * 1000.0 / Math.max(1000, now_ - outs); if (now_ - outs > 6000) { outs = now_ - 3000; ticksOut = Math.round(o * 3); } return new JSONObject().put("grade", q == 0 ? grade : -1).put("fell", fell).put("thrift", thrift).put("tls", how.equals("video") ? lock : s.secure()).put("scene", now_ - stage < 3500).put("out", Math.round(o * 10) / 10.0).put("cuts", cuts).put("pace", pacing).put("fps", Math.round(f * 10) / 10.0).put("codec", how.equals("video") ? codec : "").put("w", wide).put("h", high).put("make", made).put("send", sent).put("speed", Math.round(speed)).put("age", now_ - came).put("gap", g).put("film", film).put("way", how.equals("video") ? way : "").put("trail", trail).put("how", how).put("rate", r).put("bad", bad).put("why", why).put("q", q); }
        private long from = System.currentTimeMillis(), outs = from;
        private void beat() { long t = System.currentTimeMillis(); gap = Math.max(gap, t - came); came = t; ticks++; }
        private void take(byte[] b, String by) { synchronized (this) { frame = b; no++; if (!by.equals("video")) { got += b.length; beat(); } how = by; bad = ""; notifyAll(); } }
        private void halt() { synchronized (this) { over = true; notifyAll(); } final HttpURLConnection x = c; final Closeable y = w; c = null; if (x != null || y != null) new Thread() { public void run() { if (x != null) x.disconnect(); if (y != null) try { y.close(); } catch (IOException e) { } } }.start(); }
        private void fail(IOException e) { synchronized (this) { bad = Errors.of(e); } }
        private void rest(long ms) { long end = System.currentTimeMillis() + ms; int my = turn; while (wanted() && my == turn && System.currentTimeMillis() < end) try { Thread.sleep(Math.min(100, ms)); } catch (InterruptedException e) { return; } }
        /** One picture after another at once, so that something is seen in a second. Beside it the stream is asked for, and as soon as it flows the pictures rest. Through a relay a stream would be too much. */
        private void go() {
            final String k = System.identityHashCode(s) + ":" + cam; int slow = 0, quick = 0; boolean near = false; try { near = near(s); } catch (IOException e) { } final boolean home = near;
            while (wanted()) { judge(); Long at = mute.get(k); final int my; boolean ask; synchronized (this) { my = turn; if (asks && !busy && !flows() && System.currentTimeMillis() - tried > AGAIN_) asks = false; ask = !asks; asks = true; if (ask) { busy = true; tried = System.currentTimeMillis(); } } final boolean jpegs = q == 0 && !s.relayed() && (at == null || System.currentTimeMillis() - at > MUTE);
                if (ask) { Thread t = new Thread("stream of a camera") { public void run() { try { video(my); if (jpegs && my == turn) flow(k, my); } finally { if (my == turn) busy = false; } } }; t.setDaemon(true); t.start(); }
                if (flows()) { rest(300); continue; }
                try { int size = q == 1 ? 2 : q == 2 ? 1 : q == 3 ? 0 : s.relayed() ? 2 : pace == 0 ? 1 : 2; long t = System.currentTimeMillis(); long[] m = new long[2]; byte[] b = shot(s, cam, size, m); synchronized (this) { made = m[0]; sent = m[1]; if (b.length > 20000) speed = b.length * 1000.0 / Math.max(5, m[1]); } boolean same = my == turn; if (same && !flows()) take(b, "shots"); long spent = System.currentTimeMillis() - t; if (!same) continue;
                    if (q == 0 && !s.relayed()) { if (spent > SLOW) { quick = 0; if (++slow > 1) pace = 1; } else if (spent < SLOW / 4) { slow = 0; if (++quick > 9) { pace = 0; quick = 0; } } } // two slow ones in a row: smaller pictures; ten quick ones: back again
                    rest(Math.max(q == 1 ? 1000 - spent : home ? 50 : 300, s.relayed() ? (q == 0 ? 2500 : q == 3 ? 700 : 1200) - spent : Math.min(700, spent + spent / 2) - spent)); }
                catch (IOException e) { if (!flows()) { fail(e); rest(2000); } } }
        }
        /** The video itself, as the web page of Surveillance Station takes it: in the size the user has chosen, and it needs no work from the NAS. Ends if nothing comes of it; the pictures go on meanwhile. */
        private void video(final int my) {
            int away = 0; // the way is known to be good, it is the net that is gone: wait for it here instead of trying worse ways
            boolean near = false; try { near = near(s); } catch (IOException x) { } final boolean home = near;
            Eyes e = eyes; if (e == null) { film = "none"; return; } final int[] seen = { 0 }; final String k = String.valueOf(System.identityHashCode(s)); List<String> ways = new ArrayList<String>(Arrays.asList("own", "dsm", "rtsp")); String was = good.get(k); if (was != null) { ways.remove(was); ways.add(0, was); } StringBuilder log = new StringBuilder(); String worst = "";
            for (final String by : ways) for (int none = 0; wanted() && my == turn && none < 1; none++) { final Eye eye = e.make(); final int had = seen[0]; final long t = System.currentTimeMillis(); final boolean[] open = { false }; final int[] done = { 0 }, past = { 0 }; String fault = ""; Wire x = null; Rtsp v = null;
                try { Wire.Film to = new Wire.Film() { public boolean frame(String kind, byte[] b, long ms) throws IOException {
                        if (!wanted() || my != turn) return false; if (b != null) { if (!open[0]) { eye.open(kind); open[0] = true; } boolean ask; synchronized (Live.this) { ask = no == given; got += b.length; }
                            byte[] j = eye.see(b, ask, ms); int z = eye.drawn(); if (z >= 0) { if (z > done[0]) { if (done[0] == 0) synchronized (Live.this) { ticksOut = 0; outs = begun = System.currentTimeMillis(); stock = 0; } ticksOut += z - done[0]; done[0] = z; stage = System.currentTimeMillis(); how = "video"; bad = ""; } pacing = eye.about(); int m = eye.late(); if (m > past[0]) { lates += m - past[0]; past[0] = m; } stock = eye.lead(); } if (eye.width() > 0) { flowed = System.currentTimeMillis(); if (seen[0]++ == had) synchronized (Live.this) { if (!by.equals("rtsp")) good.put(k, by); /* a plain stream is no way to stay on: its size cannot be chosen */ codec = kind; way = by; gap = 0; ticks = 0; from = came = System.currentTimeMillis(); } synchronized (Live.this) { wide = eye.width(); high = eye.height(); beat(); film = ""; } if (j != null) take(j, "video"); } }
                        if (seen[0] == had && System.currentTimeMillis() - t > SILENT) throw new IOException("CAM still"); return true; } };
                    if (by.equals("rtsp")) { lock = false; w = v = new Rtsp(loud(s, cam), false, true); if (wanted() && my == turn) v.watch(to); } else { Syno.Line ln = s.line(false, by.equals("own")); lock = ln.tls; w = x = new Wire(ln, cam, q == 1 ? 2 : q == 2 ? 1 : q == 3 ? 0 : best(home)); ears = x; x.ear = new Rtsp.Sink() { public boolean sound(Rtsp.Kind k, byte[] b, int off, int len) throws IOException { Rtsp.Sink e = ear; if (e != null && !e.sound(k, b, off, len)) ear = null; return true; } }; if (wanted() && my == turn) x.watch(to); } }
                catch (IOException z) { fault = Errors.of(z).replaceAll("(other)?cert:.*", "cert"); } catch (JSONException z) { fault = "cam:mute"; } catch (RuntimeException z) { fault = "cam:decoder"; } finally { ears = null; eye.close(); w = null; if (x != null) x.close(); if (v != null) v.close(); }
                if (!wanted() || my != turn) return; if (seen[0] > had) { good.put(k, by); none = -1; log.setLength(0); cuts++; } else { log.append(log.length() > 0 ? "; " : "").append(by).append(' ').append(fault).append(x != null && x.last.length() > 0 ? " " + x.last : ""); if (worst.length() == 0 || !fault.equals("cam:away") && !fault.equals("cam:side")) worst = fault; } synchronized (this) { film = seen[0] > had ? fault : worst; trail = log.toString(); } if (seen[0] == had) { if (by.equals(good.get(k)) && away < 40 && fault.matches("timeout|refused|net|host|busy|cam:drop|quick:.*")) { away += fault.equals("cam:drop") ? 8 : 1; none = -1; rest(700); } else rest(300); } else away = 0; }
            synchronized (this) { if (my == turn) { wide = high = 0; codec = way = ""; } }
        }
        /** The choice of quality by itself. grade: 0 the original, 1 middle, 2 light, -1 not chosen yet. It goes down at the first real trouble and comes back when the net has been calm for a while; each failure makes that while longer. */
        private static final Map<String, Integer> grades = new java.util.concurrent.ConcurrentHashMap<String, Integer>(); static long CALM = 8000, PAUSE = 60000; private volatile int grade = -1, lates; private long calm = System.currentTimeMillis(), patience = CALM, looked; private int late0, cuts0;
        private int best(boolean home) { if (s.relayed()) return grade = 2; if (grade < 0) { Integer g = grades.get(System.identityHashCode(s) + ":" + cam); grade = g != null ? g : home ? 0 : 1; } if (thrift && grade == 0) grade = 1; return grade; }
        private void judge() {
            if (q != 0 || grade < 0 || s.relayed()) return; long now_ = System.currentTimeMillis(); if (now_ - looked < 1000) return; looked = now_; String k = System.identityHashCode(s) + ":" + cam, why = "";
            // The beginning of a heavy stream is always uneven: frames that stand by themselves are big, and the stock has yet to find its size. That is no reason to give up.
            if (begun == 0 || now_ - begun < GRACE) { late0 = lates; cuts0 = cuts; calm = now_; if (begun > 0 || now_ - changed < 15000) return; why = "no"; }
            else { double in, out; long quiet; boolean known; synchronized (this) { quiet = now_ - came; double a = Math.max(1000, now_ - from), b = Math.max(1000, now_ - outs); in = ticks * 1000.0 / a; out = ticksOut * 1000.0 / b; known = a > 4000 && b > 4000 && now_ - stage < 3000; }
                why = quiet > 2500 ? "still" : cuts - cuts0 >= 2 ? "cut" : stock > 1100 ? "slow" : lates - late0 >= 6 ? "late" : known && in > 6 && out < in * .6 ? "phone" : ""; }
            if (why.length() > 0) { patience = Math.min(600000, Math.max(PAUSE, patience * 2)); fell = why; if (grade < 2) step(grade + 1, k); else settle(); }
            else if (thrift && grade == 0) step(1, k); else if (lates > late0 && now_ - calm > 20000) settle(); else if (grade > (thrift ? 1 : 0) && now_ - calm > patience) step(grade - 1, k);
        }
        static long GRACE = 6000; private volatile long begun, changed = System.currentTimeMillis(); private volatile int stock; private volatile String fell = "";
        /** Another network under the phone: what was learned about the old one is worth nothing, and the choice begins anew. */
        static void moved() { Live l; synchronized (Live.class) { l = now; } grades.clear(); if (l == null || l.done()) return; synchronized (l) { l.patience = CALM; l.fell = ""; l.settle(); if (l.q != 0) return; l.grade = -1; } l.anew(); }
        private void settle() { calm = System.currentTimeMillis(); late0 = lates; cuts0 = cuts; }
        private void step(int to, String k) { grade = to; grades.put(k, to); settle(); anew(); }
        /** The way that has worked with this NAS. own: a session of Surveillance Station, dsm: the ordinary one, both through the port of DSM; rtsp: the plain stream, only at home, in the size that Surveillance Station has chosen. */
        private static final Map<String, String> good = new java.util.concurrent.ConcurrentHashMap<String, String>(); private volatile boolean lock; private String way = "", trail = "", pacing = ""; private volatile long stage; private long ticksOut; private int cuts; private volatile Wire ears; private volatile Rtsp.Sink ear;
        /** The sound of the picture that is on the screen goes to this sink. False: there is no such sound now. Throws if the camera gives none at all. */
        static boolean listen(int cam, Rtsp.Sink to) throws IOException { Live l; synchronized (Live.class) { l = now; } if (l == null || l.cam != cam || l.done()) return false; Wire w = l.ears; if (w == null) return false; if (w.deaf.length() > 0) throw new IOException(w.deaf); if (w.kind == null) return false; if (l.ear != to) l.ear = to; return true; }
        static boolean shows(int cam) { Live l; synchronized (Live.class) { l = now; } if (l == null || l.cam != cam || l.done()) return false; if (l.ears != null) return true; if (eyes == null) return false; synchronized (l) { return (l.busy || System.currentTimeMillis() - l.changed < 3000) && !l.way.equals("rtsp"); } } // also while it changes over to another size or comes back after a break
        /** Cameras whose stream the NAS promises and never begins, a heavy one that it cannot turn into pictures in time, say. For a while they are not asked again. */
        private static final Map<String, Long> mute = new java.util.concurrent.ConcurrentHashMap<String, Long>(); static long MUTE = 600000; static int SILENT = 8000, SLOW = 2500; private volatile long flowed; private volatile String why = "";
        private boolean flows() { return System.currentTimeMillis() - flowed < 3000; }
        private void flow(String key, final int my) {
            int none = 0; final long[] seen = { 0 };
            while (wanted() && my == turn && none < 2) try { final long had = seen[0]; none++; HttpURLConnection k = s.path(only(paths(s, cam).optString("mjpegHttpPath")), SILENT); c = k; if (!wanted() || my != turn) return;
                    Cut.read(k.getInputStream(), new Cut.Sink() { public boolean frame(byte[] b) { if (my != turn) return false; seen[0]++; flowed = System.currentTimeMillis(); why = ""; take(b, "stream"); return wanted() && my == turn; } }); if (seen[0] > had) { none = 0; rest(500); } }
            catch (IOException e) { if (my != turn) return; why = Errors.of(e); boolean silent = why.equals("timeout"); if (seen[0] > 0) { seen[0] = 0; none = 0; } else if (silent) { mute.put(key, System.currentTimeMillis()); return; } drop(); rest(300); } catch (JSONException e) { return; } finally { drop(); }
        }
        private void drop() { HttpURLConnection x = c; c = null; if (x != null) x.disconnect(); }
    }
}
