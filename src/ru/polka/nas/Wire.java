// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;

/** The sound of a camera the way the web page of Surveillance Station takes it: through a WebSocket on the port of DSM, so with https it is encrypted and works from outside as well. The messages are as in the player that Synology gives as a sample: four bytes that say where the data begins, a heading as key=value&..., then the data. No Android classes here. */
final class Wire implements Closeable {
    /** A living camera is never silent for so long. */
    static int HUSH = 6000; private static final int BIG = 8 << 20; private static final long BEAT = 10000;
    private final Socket s; private final InputStream in; private final OutputStream out; private volatile long beat = System.currentTimeMillis(); private final SecureRandom dice = new SecureRandom(); private String film = "", shape = ""; Rtsp.Kind kind;

    /** profile: 0 the best picture, 1 middle, 2 small. The picture comes along in any case. */
    Wire(Syno.Line l, int cam, int profile) throws IOException {
        s = l.s; in = new BufferedInputStream(s.getInputStream(), 65536); out = s.getOutputStream(); boolean ok = false;
        try { s.setSoTimeout(HUSH); byte[] k = new byte[16]; dice.nextBytes(k); String key = b64(k);
            say(("GET /ss_webstream_task/?method=MixStream&stmSrc=0&blAudio=true&dsId=0&id=" + cam + "&devType=1&profile=" + profile + l.query + " HTTP/1.1\r\nHost: " + l.host + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n" + l.secrets + "\r\n").getBytes("US-ASCII"));
            String first = line(), a = null, x; for (int i = 0; (x = line()).length() > 0; i++) { if (i > 100) throw new IOException("CAM ws0"); if (x.toLowerCase(Locale.ROOT).startsWith("sec-websocket-accept:")) a = x.substring(21).trim(); }
            String[] p = first.split(" "); if (p.length < 2 || !p[0].startsWith("HTTP/1.") || !p[1].matches("\\d{3}")) throw new IOException("CAM ws0"); if (!p[1].equals("101")) throw new IOException("CAM ws" + p[1]);
            if (!b64(sha(key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11")).equals(a)) throw new IOException("CAM ws0"); ok = true;
        } finally { if (!ok) close(); }
    }
    private static byte[] sha(String t) throws IOException { try { return MessageDigest.getInstance("SHA-1").digest(t.getBytes("US-ASCII")); } catch (NoSuchAlgorithmException e) { throw new IOException(e); } }
    static String b64(byte[] b) { String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder o = new StringBuilder(); for (int i = 0; i < b.length; i += 3) { int n = (b[i] & 255) << 16 | (i + 1 < b.length ? (b[i + 1] & 255) << 8 : 0) | (i + 2 < b.length ? b[i + 2] & 255 : 0); o.append(a.charAt(n >> 18)).append(a.charAt(n >> 12 & 63)).append(i + 1 < b.length ? a.charAt(n >> 6 & 63) : '=').append(i + 2 < b.length ? a.charAt(n & 63) : '='); } return o.toString(); }
    private String line() throws IOException { StringBuilder b = new StringBuilder(); int c; while ((c = in.read()) != '\n') { if (c < 0) throw new IOException("CAM drop"); if (b.length() > 8000) throw new IOException("CAM ws0"); if (c != '\r') b.append((char) c); } return b.toString(); }
    private synchronized void say(byte[] b) throws IOException { out.write(b); out.flush(); }
    /** One message of ours; the rules want every one of them masked. */
    private void send(int code, byte[] d) throws IOException { if (d.length > 125) return; byte[] m = new byte[4], b = new byte[6 + d.length]; dice.nextBytes(m); b[0] = (byte) (0x80 | code); b[1] = (byte) (0x80 | d.length); System.arraycopy(m, 0, b, 2, 4); for (int i = 0; i < d.length; i++) b[6 + i] = (byte) (d[i] ^ m[i & 3]); say(b); }
    private byte[] take(int n) throws IOException { byte[] b = new byte[n]; for (int at = 0, r; at < n; at += r) if ((r = in.read(b, at, n - at)) < 0) { last = "eof"; throw new IOException("CAM drop"); } return b; }
    /** How the NAS ended it, for the report. */
    String last = "";
    private void closed(Map<String, String> h) { StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : h.entrySet()) b.append(word(e.getKey())).append('=').append(word(e.getValue())).append(' '); last = b.toString().replaceAll("\\d+\\.\\d+\\.\\d+\\.\\d+|[A-Za-z0-9.-]{20,}", "*").trim(); if (last.length() > 80) last = last.substring(0, 80); }

    /** The next whole message; the parts of a long one are put together. */
    private byte[] next() throws IOException {
        ByteArrayOutputStream all = null;
        for (;;) { if (System.currentTimeMillis() - beat > BEAT) { beat = System.currentTimeMillis(); send(1, "keepAlive".getBytes("US-ASCII")); } // a silent client is hung up on after a minute and a half
            byte[] h = take(2); int code = h[0] & 15; long n = h[1] & 127; if ((h[1] & 0x80) != 0) throw new IOException("CAM ws0"); if (n >= 126) { byte[] l = take(n == 126 ? 2 : 8); n = 0; for (byte x : l) n = n << 8 | x & 255; } if (n < 0 || n > BIG || code > 7 && n > 125) throw new IOException("BIG"); byte[] d = take((int) n);
            if (code == 8) { last = "code" + (d.length > 1 ? (d[0] & 255) << 8 | d[1] & 255 : 0); throw new IOException("CAM drop"); } if (code == 9) { send(10, d); continue; } if (code > 7) continue;
            if ((h[0] & 0x80) != 0 && all == null) return d; if (all == null) all = new ByteArrayOutputStream(); if (all.size() + d.length > BIG) throw new IOException("BIG"); all.write(d); if ((h[0] & 0x80) != 0) return all.toByteArray(); }
    }
    interface Film { /** ms: the clock of the camera, -1 if unknown. */ boolean frame(String codec, byte[] b, long ms) throws IOException; }
    /** Takes the sound that comes along with the picture; null: nobody listens. */
    volatile Rtsp.Sink ear; volatile String deaf = "";
    /** What is in a piece of video: 0 nothing to show, only settings for what follows, 1 an ordinary frame, 2 one that needs no other to be decoded. */
    static int what(String codec, byte[] b) {
        boolean new_ = codec.equals("H265") || codec.equals("HEVC"); int r = 0; for (int i = 0; i + 3 < b.length; i++) { if (b[i] != 0 || b[i + 1] != 0 || b[i + 2] != 1) continue; int t = new_ ? b[i + 3] >> 1 & 63 : b[i + 3] & 31; if (new_ ? t >= 16 && t <= 21 : t == 5) return 2; if (new_ ? t < 16 : t >= 1 && t < 5) return 1; } return r;
    }
    /** Settings that come by themselves are put in front of the next frame, and nothing is given out before the first frame that stands by itself. */
    static final class Gate { private byte[] wait; private boolean on; byte[] pass(String codec, byte[] b) { if (wait != null) { byte[] x = Arrays.copyOf(wait, wait.length + b.length); System.arraycopy(b, 0, x, wait.length, b.length); b = x; wait = null; } int w = what(codec, b); if (w == 0) { if (b.length < 65536) wait = b; return null; } if (w == 2) on = true; return on ? b : null; } }
    /** Hands the picture over. */
    void watch(Film to) throws IOException {
        Gate g = new Gate(); for (;;) { byte[] m = next(); if (m.length < 4) continue; long z = (m[0] & 255L) << 24 | (m[1] & 255) << 16 | (m[2] & 255) << 8 | m[3] & 255; if (z < 4 || z > m.length || z > 65536) continue; int at = (int) z;
            Map<String, String> h = fields(new String(m, 4, at - 4, "ISO-8859-1")); if (h.containsKey("close")) { closed(h); throw new IOException("CAM drop"); } if (h.containsKey("vdoCodec")) { film = word(h.get("vdoCodec")).toUpperCase(Locale.ROOT); g = new Gate(); try { kind = kind(h, m, at); deaf = ""; } catch (IOException e) { kind = null; deaf = String.valueOf(e.getMessage()); } continue; }
            Rtsp.Sink e = ear; if ("2".equals(h.get("mediaType")) && e != null && kind != null && at < m.length) bit(m, at, e);
            if (!"1".equals(h.get("mediaType")) || film.length() == 0 || m.length - at < 4) { if (!to.frame(film, null, -1)) return; continue; }
            boolean mark = m[at] == 0 && m[at + 1] == 0 && (m[at + 2] == 1 || m[at + 2] == 0 && m[at + 3] == 1); int p = mark ? 0 : 4; byte[] b = new byte[p + m.length - at]; if (p > 0) b[3] = 1; System.arraycopy(m, at, b, p, m.length - at); String t = h.get("msec"); if (!to.frame(film, g.pass(film, b), t != null && t.matches("\\d{1,15}") ? Long.parseLong(t) : -1)) return; }
    }
    /** One piece of sound. */
    private boolean bit(byte[] m, int at, Rtsp.Sink to) throws IOException {
        byte[] d = Arrays.copyOfRange(m, at, m.length); if (kind.name.equals("aac")) { d = whole(d); if (d == null) return true; int ch = channels(d); if (ch > 0 && ch != kind.ch) { Rtsp.Kind k = new Rtsp.Kind(); k.name = "aac"; k.rate = kind.rate; k.ch = ch; k.setup = setup(k.rate, ch); kind = k; } } return to.sound(kind, d, 0, d.length);
    }
    /** Hands the sound over until the stream ends or the sink has had enough. */
    void play(Rtsp.Sink to) throws IOException {
        long since = System.currentTimeMillis(); boolean any = false;
        for (;;) { byte[] m = next(); if (!any && System.currentTimeMillis() - since > 15000) throw new IOException("CAM silent"); if (m.length < 4) continue; long z = (m[0] & 255L) << 24 | (m[1] & 255) << 16 | (m[2] & 255) << 8 | m[3] & 255; if (z < 4 || z > m.length || z > 65536) continue; int at = (int) z;
            Map<String, String> h = fields(new String(m, 4, at - 4, "ISO-8859-1")); if (h.containsKey("close")) { closed(h); throw new IOException("CAM drop"); }
            if (h.containsKey("vdoCodec") || h.containsKey("adoCodec")) { film = word(h.get("vdoCodec")); kind = kind(h, m, at); continue; }
            if (!"2".equals(h.get("mediaType")) || kind == null || at >= m.length) continue;
            any = true; if (!bit(m, at, to)) return; }
    }
    private static String word(String s) { return s == null ? "" : s.replaceAll("[^A-Za-z0-9.-]", ""); }
    static Map<String, String> fields(String h) { Map<String, String> r = new HashMap<String, String>(); for (String p : h.split("&")) { int i = p.indexOf('='); if (i > 0) r.put(p.substring(0, i), p.substring(i + 1)); } return r; }
    private static final int[] RATES = { 96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350 };
    /** The first message names the formats. The last adoExtra bytes of its data are "channels|rate|" and, for AAC, the setup. */
    private static Rtsp.Kind kind(Map<String, String> h, byte[] m, int at) throws IOException {
        String n = word(h.get("adoCodec")).toLowerCase(Locale.ROOT); if (n.length() == 0 || n.equals("none") || n.equals("null")) throw new IOException("CAM silent"); Rtsp.Kind k = new Rtsp.Kind(); k.name = n.startsWith("mpeg4-generic") || n.startsWith("aac") ? "aac" : n; boolean aac = k.name.equals("aac"), told = false;
        if (!k.name.matches("pcmu|pcma|aac")) throw new IOException("CAM codec " + n);
        String x = h.get("adoExtra"); int z = x != null && x.matches("\\d{1,4}") ? Integer.parseInt(x) : 0; if (z > 0 && z <= m.length - at) { String[] p = new String(m, m.length - z, z, "ISO-8859-1").split("\\|", 3); if (p.length > 1 && p[0].matches("[12]") && p[1].matches("\\d{4,6}")) { k.ch = Integer.parseInt(p[0]); k.rate = Integer.parseInt(p[1]); told = true; } }
        if (aac && (!told || index(k.rate) < 0)) throw new IOException("CAM codec aac-" + (told ? k.rate : 0)); if (k.rate < 4000 || k.rate > 96000) throw new IOException("CAM codec " + n + "-" + k.rate); if (aac) k.setup = setup(k.rate, k.ch); return k;
    }
    private static int index(int rate) { for (int i = 0; i < RATES.length; i++) if (RATES[i] == rate) return i; return -1; }
    static byte[] setup(int rate, int ch) { int v = 2 << 11 | index(rate) << 7 | ch << 3; return new byte[] { (byte) (v >> 8), (byte) v }; }
    /** The first element of a frame names its channels; the heading may be wrong about them. */
    static int channels(byte[] d) { int e = (d[0] & 255) >> 5; return e == 0 ? 1 : e == 1 ? 2 : 0; }
    /** The bare AAC frame: some cameras send it as it is, others with a wrapping of their own. */
    byte[] whole(byte[] d) {
        if (d.length < 4) return null; int a = d[0] & 255, b = d[1] & 255; if (a == 0xFF && (b & 0xF6) == 0xF0 && d.length > 9) { shape = "adts"; return Arrays.copyOfRange(d, (b & 1) == 1 ? 7 : 9, d.length); }
        if (a == 0 && b == 16 && ((d[2] & 255) << 8 | d[3] & 255) >> 3 == d.length - 4) { shape = "au"; return Arrays.copyOfRange(d, 4, d.length); } shape = "raw"; return d;
    }
    /** For the report. */
    String about() { return "wss " + film + (kind == null ? "" : " " + kind.name + " " + kind.rate) + (shape.length() > 0 ? "/" + shape : ""); }
    @Override public void close() { try { s.close(); } catch (IOException e) { } }
}
