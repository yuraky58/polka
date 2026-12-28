// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;

/** Takes the sound, and nothing but the sound, from the stream of a camera. Everything goes through one TCP connection. No Android classes here. */
final class Rtsp implements Closeable {
    /** What the camera sends: pcmu, pcma, l16 or aac (with its setup); rate and channels. */
    static final class Kind { String name = ""; int type = -1, rate = 8000, ch = 1, size = 13, index = 3; byte[] setup; }
    interface Sink { boolean sound(Kind k, byte[] b, int off, int len) throws IOException; }
    private final Socket s = new Socket(); private final InputStream in; private final OutputStream out; private final String url, user, pass; private String realm, nonce, session; private boolean basic, qop; private int no; private String base, control, film; private final boolean both, only; final Reel reel = new Reel(); private Wire.Film show; private boolean param; private int hear = 0, limit = 60, last, src; private String server = "", end = ""; final Kind kind = new Kind();
    private Map<String, String> head = new HashMap<String, String>(); private String body = "";

    /** url: rtsp://user:key@host:port/path, as Cams.rtsp makes it. */
    Rtsp(String u) throws IOException { this(u, false); }
    /** both: takes the picture too and throws it away, for servers that do not give the sound alone. */
    Rtsp(String u, boolean both) throws IOException { this(u, both, false); }
    /** only: takes the picture alone. */
    Rtsp(String u, boolean both, boolean only) throws IOException { this.both = both; this.only = only;
        Matcher m = Pattern.compile("rtsp://(?:([^:@/]+):([^@/]+)@)?([^:/]+):(\\d+)(/.*)").matcher(u); if (!m.matches()) throw new IOException("CAM mute"); user = m.group(1); pass = m.group(2); url = "rtsp://" + m.group(3) + ":" + m.group(4) + m.group(5); boolean ok = false;
        try { try { s.connect(new InetSocketAddress(m.group(3), Integer.parseInt(m.group(4))), 5000); } catch (IOException e) { throw new IOException("CAM port"); }
            s.setSoTimeout(10000); s.setTcpNoDelay(true); in = new BufferedInputStream(s.getInputStream(), 32768); out = s.getOutputStream(); open(); ok = true; } finally { if (!ok) close(); }
    }
    private void open() throws IOException {
        int r = ask("OPTIONS", url, ""); param = String.valueOf(head.get("public")).toUpperCase(Locale.ROOT).contains("GET_PARAMETER"); if (head.containsKey("server")) server = head.get("server").replaceAll("[^A-Za-z0-9 ./_-]", ""); r = ask("DESCRIBE", url, "Accept: application/sdp\r\n"); if (r == 401) throw new IOException("CAM key"); if (r == 404) throw new IOException("CAM mute"); if (r != 200) throw new IOException("CAM rtsp" + r);
        base = head.containsKey("content-base") ? head.get("content-base") : url; read(body, kind); if (only) { if (film == null || !reel.read(body)) throw new IOException("CAM codec " + reel.name); r = setup(film, 0); if (r != 200) throw new IOException("CAM rtsp" + r); Matcher v = Pattern.compile("(?i).*interleaved=(\\d{1,3}).*").matcher(String.valueOf(head.get("transport"))); if (v.matches()) hear = Integer.parseInt(v.group(1)); r = ask("PLAY", base, "Range: npt=0.000-\r\n"); if (r != 200) throw new IOException("CAM rtsp" + r); return; }
        if (kind.type < 0) throw new IOException("CAM silent"); if (!kind.name.matches("pcmu|pcma|l16|aac")) throw new IOException("CAM codec " + kind.name.replaceAll("[^A-Za-z0-9.-]", ""));
        if (both && film != null) setup(film, 2); r = setup(control, 0); if (r != 200) throw new IOException("CAM rtsp" + r); Matcher t = Pattern.compile("(?i).*interleaved=(\\d{1,3}).*").matcher(String.valueOf(head.get("transport"))); if (t.matches()) hear = Integer.parseInt(t.group(1));
        r = ask("PLAY", base, "Range: npt=0.000-\r\n"); if (r != 200) throw new IOException("CAM rtsp" + r);
    }
    private int setup(String c, int no) throws IOException {
        String to = c.matches("(?i)rtsps?://.*") ? c : c.equals("*") || c.length() == 0 ? base : base + (base.endsWith("/") ? "" : "/") + c; int r = ask("SETUP", to, "Transport: RTP/AVP/TCP;unicast;interleaved=" + no + "-" + (no + 1) + "\r\n");
        if (r == 200 && head.containsKey("session")) { String[] p = head.get("session").split(";"); session = p[0].trim(); for (String x : p) if (x.trim().matches("(?i)timeout=\\d{1,5}")) limit = Integer.parseInt(x.trim().substring(8)); } return r;
    }
    /** For the report: what was heard and from what. */
    String about() { return (only ? reel.name : kind.name) + " " + kind.rate + ", " + server + ", " + limit + " \u0441" + (end.length() > 0 ? ", " + end : ""); }
    /** "I have received up to here": without it many servers hang up after a few seconds. */
    private void heard() throws IOException {
        byte[] b = new byte[4 + 32 + 16]; b[0] = '$'; b[1] = (byte) (hear + 1); b[3] = 48; b[4] = (byte) 0x81; b[5] = (byte) 201; b[7] = 7; put(b, 8, 0x506F6C6B); put(b, 12, src); put(b, 20, last); // a report about one source...
        b[36] = (byte) 0x81; b[37] = (byte) 202; b[39] = 3; put(b, 40, 0x506F6C6B); b[44] = 1; b[45] = 5; byte[] n = "polka".getBytes("US-ASCII"); System.arraycopy(n, 0, b, 46, 5); out.write(b); out.flush(); // ...and a name, as the rules want
    }
    private static void put(byte[] b, int i, int v) { b[i] = (byte) (v >> 24); b[i + 1] = (byte) (v >> 16); b[i + 2] = (byte) (v >> 8); b[i + 3] = (byte) v; }
    /** The part of the description that is about sound. */
    private void read(String sdp, Kind k) { control = parse(sdp, k); Matcher m = Pattern.compile("(?s)m=video.*?a=control:([^\\s]+)").matcher(sdp); film = m.find() ? m.group(1) : null; }
    static String parse(String sdp, Kind k) {
        String control = ""; boolean on = false; for (String l : sdp.split("\r?\n")) { l = l.trim(); if (l.startsWith("m=")) { if (on) break; on = l.startsWith("m=audio"); if (on) { String[] p = l.split("\\s+"); try { k.type = Integer.parseInt(p[3]); } catch (RuntimeException e) { k.type = -1; return ""; } k.name = k.type == 0 ? "pcmu" : k.type == 8 ? "pcma" : k.type == 14 ? "mp2" : ""; } continue; } if (!on) continue;
            if (l.startsWith("a=control:")) control = l.substring(10).trim();
            Matcher m = Pattern.compile("a=rtpmap:(\\d+)\\s+([^/\\s]+)/(\\d+)(?:/(\\d+))?.*").matcher(l); if (m.matches() && Integer.parseInt(m.group(1)) == k.type) { String n = m.group(2).toLowerCase(Locale.ROOT); k.name = n.equals("mpeg4-generic") ? "aac" : n; k.rate = Math.max(1000, Math.min(192000, Integer.parseInt(m.group(3)))); k.ch = m.group(4) == null ? 1 : Math.max(1, Math.min(2, Integer.parseInt(m.group(4)))); }
            if (l.startsWith("a=fmtp:")) for (String f : l.substring(l.indexOf(' ') + 1).split(";")) { String[] p = f.trim().split("=", 2); if (p.length < 2) continue; String n = p[0].trim().toLowerCase(Locale.ROOT), v = p[1].trim(); if (n.equals("config") && v.matches("([0-9A-Fa-f]{2}){2,32}")) { k.setup = new byte[v.length() / 2]; for (int i = 0; i < k.setup.length; i++) k.setup[i] = (byte) Integer.parseInt(v.substring(i * 2, i * 2 + 2), 16); } else if (n.equals("sizelength") && v.matches("\\d{1,2}")) k.size = Integer.parseInt(v); else if (n.equals("indexlength") && v.matches("\\d{1,2}")) k.index = Integer.parseInt(v); } }
        return control;
    }
    private int ask(String what, String to, String more) throws IOException { int r = once(what, to, more); if (r == 401 && user != null && learn(head.get("www-authenticate"))) r = once(what, to, more); return r; }
    private boolean learn(String a) { if (a == null) return false; basic = a.toLowerCase(Locale.ROOT).startsWith("basic"); realm = pick(a, "realm"); nonce = pick(a, "nonce"); qop = a.toLowerCase(Locale.ROOT).contains("qop="); return basic || realm != null && nonce != null; }
    private static String pick(String a, String k) { Matcher m = Pattern.compile("(?i)" + k + "=\"([^\"]*)\"").matcher(a); return m.find() ? m.group(1) : null; }
    static String md5(String t) throws IOException { try { StringBuilder b = new StringBuilder(); for (byte x : MessageDigest.getInstance("MD5").digest(t.getBytes("UTF-8"))) b.append(String.format(Locale.ROOT, "%02x", x & 255)); return b.toString(); } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); } }
    private String auth(String what, String to) throws IOException {
        if (basic) return "Authorization: Basic " + base64((user + ":" + pass).getBytes("UTF-8")) + "\r\n"; if (nonce == null) return "";
        String a = md5(user + ":" + realm + ":" + pass), b = md5(what + ":" + to), q = ""; if (qop) q = ", qop=auth, nc=00000001, cnonce=\"polka\"";
        return "Authorization: Digest username=\"" + user + "\", realm=\"" + realm + "\", nonce=\"" + nonce + "\", uri=\"" + to + "\", response=\"" + md5(a + ":" + nonce + ":" + (qop ? "00000001:polka:auth:" : "") + b) + "\"" + q + "\r\n";
    }
    static String base64(byte[] d) { String A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder o = new StringBuilder(); for (int i = 0; i < d.length; i += 3) { int v = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0); o.append(A.charAt(v >> 18)).append(A.charAt(v >> 12 & 63)).append(i + 1 < d.length ? A.charAt(v >> 6 & 63) : '=').append(i + 2 < d.length ? A.charAt(v & 63) : '='); } return o.toString(); }
    private void send(String what, String to, String more) throws IOException { if (to.matches("(?s).*[\\r\\n ].*")) throw new IOException("CAM mute"); out.write((what + " " + to + " RTSP/1.0\r\nCSeq: " + ++no + "\r\nUser-Agent: Polka\r\n" + (session == null ? "" : "Session: " + session + "\r\n") + auth(what, to) + more + "\r\n").getBytes("UTF-8")); out.flush(); }
    private int once(String what, String to, String more) throws IOException { send(what, to, more); for (;;) { int c = in.read(); if (c < 0) throw new IOException("CAM drop"); if (c == '$') { skip(); continue; } if (c == '\r' || c == '\n') continue; return answer(c); } }
    private void skip() throws IOException { in.read(); byte[] b = new byte[two()]; full(b); }
    private int two() throws IOException { int a = in.read(), b = in.read(); if (b < 0) throw new IOException("CAM drop"); return a << 8 | b; }
    private void full(byte[] b) throws IOException { int at = 0, n; while (at < b.length) { if ((n = in.read(b, at, b.length - at)) < 0) throw new IOException("CAM drop"); at += n; } }
    private String line() throws IOException { StringBuilder b = new StringBuilder(); int c; while ((c = in.read()) >= 0 && c != '\n') if (c != '\r') { if (b.length() > 4000) throw new IOException("CAM drop"); b.append((char) c); } if (c < 0) throw new IOException("CAM drop"); return b.toString(); }
    private int answer(int first) throws IOException {
        String l = (char) first + line(); int code = 0; Matcher m = Pattern.compile("RTSP/\\d\\.\\d (\\d{3}).*").matcher(l); if (m.matches()) code = Integer.parseInt(m.group(1)); head = new HashMap<String, String>(); body = "";
        for (int i = 0; (l = line()).length() > 0; i++) { if (i > 100) throw new IOException("CAM drop"); int k = l.indexOf(':'); if (k > 0) { String n = l.substring(0, k).trim().toLowerCase(Locale.ROOT); if (!n.equals("www-authenticate") || !head.containsKey(n) || l.toLowerCase(Locale.ROOT).contains("digest")) head.put(n, l.substring(k + 1).trim()); } }
        String z = head.get("content-length"); if (z != null && z.matches("\\d{1,6}") && !z.equals("0")) { byte[] b = new byte[Integer.parseInt(z)]; full(b); body = new String(b, "UTF-8"); } return code;
    }
    /** Puts frames of video together from the pieces they travel in (RFC 6184 for H.264, RFC 7798 for H.265). */
    static final class Reel {
        String name = ""; private int type = -1; private boolean hevc; private long time = -1; private ByteArrayOutputStream b = new ByteArrayOutputStream(); private byte[] first = new byte[0]; private final Wire.Gate gate = new Wire.Gate(); private int part; private static final byte[] MARK = { 0, 0, 0, 1 };
        boolean read(String sdp) { boolean on = false; for (String l : sdp.split("\r?\n")) { l = l.trim(); if (l.startsWith("m=")) { if (on) break; on = l.startsWith("m=video"); if (on) { String[] p = l.split("\\s+"); try { type = Integer.parseInt(p[3]); } catch (RuntimeException e) { return false; } } continue; } if (!on) continue;
                Matcher m = Pattern.compile("a=rtpmap:(\\d+)\\s+([^/\\s]+)/.*").matcher(l); if (m.matches() && Integer.parseInt(m.group(1)) == type) name = m.group(2).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9.-]", "");
                if (l.startsWith("a=fmtp:")) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (String f : l.substring(l.indexOf(' ') + 1).split(";")) { String[] p = f.trim().split("=", 2); if (p.length == 2 && p[0].matches("(?i)sprop-(parameter-sets|vps|sps|pps)")) for (String x : p[1].split(",")) { byte[] n = Cams.unb64(x); if (n.length > 3) { o.write(MARK, 0, 4); o.write(n, 0, n.length); } } } first = o.toByteArray(); } }
            hevc = name.equals("H265"); return hevc || name.equals("H264"); }
        private void nal(byte[] p, int at, int len) { if (len > 0 && b.size() < 8 << 20) { b.write(MARK, 0, 4); b.write(p, at, len); } }
        private boolean flush(Wire.Film to) throws IOException { if (b.size() == 0) return true; byte[] f = b.toByteArray(); b.reset(); if (first.length > 0) { byte[] x = Arrays.copyOf(first, first.length + f.length); System.arraycopy(f, 0, x, first.length, f.length); f = x; } f = gate.pass(name, f); if (f != null) first = new byte[0]; return to.frame(name, f, time / 90); }
        boolean add(byte[] p, Wire.Film to) throws IOException {
            if (p.length < 13 || (p[0] >> 6 & 3) != 2 || (p[1] & 127) != type) return true; int at = 12 + (p[0] & 15) * 4, end = p.length; if ((p[0] & 32) != 0) end -= p[end - 1] & 255; if ((p[0] & 16) != 0) { if (at + 4 > end) return true; at += 4 + ((p[at + 2] & 255) << 8 | p[at + 3] & 255) * 4; } if (at + 2 >= end) return true;
            long t = (p[4] & 255L) << 24 | (p[5] & 255) << 16 | (p[6] & 255) << 8 | p[7] & 255; if (t != time && !flush(to)) return false; time = t; int h = p[at] & 255, k = hevc ? h >> 1 & 63 : h & 31, z = hevc ? 2 : 1;
            if (k == (hevc ? 48 : 24)) { for (int i = at + z; i + 2 < end; ) { int n = (p[i] & 255) << 8 | p[i + 1] & 255; i += 2; if (n == 0 || i + n > end) break; nal(p, i, n); i += n; } }
            else if (k == (hevc ? 49 : 28)) { int f = p[at + z] & 255, i = at + z + 1; if (i > end) return true; if ((f & 128) != 0) { b.write(MARK, 0, 4); if (hevc) { b.write(h & 0x81 | (f & 63) << 1); b.write(p[at + 1]); } else b.write(h & 0xE0 | f & 31); part = 1; } if (part == 1 && b.size() < 8 << 20) b.write(p, i, end - i); if ((f & 64) != 0) part = 0; }
            else if (k < (hevc ? 48 : 24)) nal(p, at, end - at);
            return (p[1] & 128) == 0 || flush(to);
        }
    }
    void watch(Wire.Film to) throws IOException { show = to; play(null); }
    /** Runs until the sink has had enough or the stream ends. */
    void play(Sink to) throws IOException {
        long beat = System.currentTimeMillis(), said = 0; heard();
        for (;;) { int c; try { c = in.read(); } catch (SocketTimeoutException e) { end = "\u043c\u043e\u043b\u0447\u0438\u0442 10 \u0441"; throw new IOException("CAM drop"); } catch (SocketException e) { end = "\u0440\u0430\u0437\u043e\u0440\u0432\u0430\u043d\u043e"; throw new IOException("CAM drop"); } if (c < 0) { end = "\u0437\u0430\u043a\u0440\u044b\u043b NAS"; throw new IOException("CAM drop"); }
            if (c != '$') { if (c != '\r' && c != '\n') answer(c); continue; } int ch = in.read(); byte[] b = new byte[two()]; full(b); if (ch == hear && b.length >= 12) { int q = (b[2] & 255) << 8 | b[3] & 255; if (q < (last & 0xFFFF) && (last & 0xFFFF) - q > 30000) last += 0x10000; last = last & 0xFFFF0000 | q; src = (b[8] & 255) << 24 | (b[9] & 255) << 16 | (b[10] & 255) << 8 | b[11] & 255; } if (ch == hear && !(only ? reel.add(b, show) : rtp(kind, b, to))) return; long t = System.currentTimeMillis(); if (t - said > 2000) { said = t; heard(); }
            if (t - beat > Math.max(2000, Math.min(20000, limit * 1000L / 3))) { beat = t; send(param ? "GET_PARAMETER" : "OPTIONS", base, ""); } } // or the NAS would think that nobody listens any more
    }
    static boolean rtp(Kind k, byte[] b, Sink to) throws IOException {
        if (b.length < 12 || (b[0] >> 6 & 3) != 2 || (b[1] & 127) != k.type) return true; int at = 12 + (b[0] & 15) * 4, end = b.length; if ((b[0] & 32) != 0) end -= b[end - 1] & 255; if ((b[0] & 16) != 0) { if (at + 4 > end) return true; at += 4 + ((b[at + 2] & 255) << 8 | b[at + 3] & 255) * 4; } if (at >= end) return true;
        if (!k.name.equals("aac")) return to.sound(k, b, at, end - at); if (at + 2 > end) return true;
        int bits = (b[at] & 255) << 8 | b[at + 1] & 255, one = k.size + k.index, p = (at + 2) * 8, data = at + 2 + (bits + 7) / 8; if (one <= 0) return true;
        for (int n = bits / one; n > 0; n--, p += one) { int z = 0; for (int i = 0; i < k.size; i++) { int q = p + i; if (q / 8 >= end) return true; z = z << 1 | b[q / 8] >> 7 - q % 8 & 1; } if (z <= 0 || data + z > end) return true; if (!to.sound(k, b, data, z)) return false; data += z; }
        return true;
    }
    /** G.711 and L16 as 16-bit samples, the low byte first. */
    static byte[] pcm(String name, byte[] b, int off, int len) {
        if (name.equals("l16")) { byte[] o = new byte[len & ~1]; for (int i = 0; i + 1 < len; i += 2) { o[i] = b[off + i + 1]; o[i + 1] = b[off + i]; } return o; }
        byte[] o = new byte[len * 2]; for (int i = 0; i < len; i++) { int v; if (name.equals("pcmu")) { int u = ~b[off + i] & 255, t = ((u & 15) << 3) + 0x84 << (u >> 4 & 7); v = (u & 128) != 0 ? 0x84 - t : t - 0x84; } else { int a = (b[off + i] & 255) ^ 0x55, t = (a & 15) << 4, g = a >> 4 & 7; t = g == 0 ? t + 8 : t + 0x108 << g - 1; v = (a & 128) != 0 ? t : -t; } o[i * 2] = (byte) v; o[i * 2 + 1] = (byte) (v >> 8); } return o;
    }
    @Override public void close() { try { s.close(); } catch (IOException e) { } }
}
