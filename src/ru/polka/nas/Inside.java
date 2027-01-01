// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import org.json.*;

/** A console inside a container the way the Terminal of Container Manager opens it: through WebSockets on the port of DSM, with the session of DSM. SSH is not needed, and with https all of it is encrypted.
 *  One socket ("monitor") makes a session and lists them, another ("terminal") carries its text. Messages are JSON arrays: a name, then the values; Synology does not describe them, they were learnt from the notes of the synodock project (github.com/ryantenney/synodock, MIT), the code is our own. No Android classes here. */
final class Inside implements Tty {
    static int PATIENCE = 15000, BEAT = 15000, HUSH = 50000; private static final int BIG = 4 << 20;
    /** bash where there is one, sh otherwise. DSM cuts a command at the first "=" outside of quotes, so there is none. */
    static final String SHELL = "sh -c 'command -v bash >/dev/null 2>&1 && exec bash || exec sh'";
    /** Sessions that a broken connection left behind, by container: they are closed when it is opened again. */
    private static final Map<String, String> LEFT = Collections.synchronizedMap(new HashMap<String, String>());

    private Talk watch, term; private String id; private final String key; private volatile boolean closing, over, cut; private final Timer beat = new Timer("inside", true);

    Inside(Syno s, String name, int cols, int rows, final Ssh.Out out) throws IOException {
        if (!name.matches("[A-Za-z0-9][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name"); key = System.identityHashCode(s) + " " + name; boolean ok = false;
        try {
            watch = door(s); watch.enter(name, "monitor"); Set<String> had = ids(watch.await("list")); String old = LEFT.remove(key); if (old != null && had.contains(old)) watch.say("delete", old);
            watch.say("create", SHELL); if (!yes(watch.await("create"), 1)) throw new IOException("INSIDE create");
            long end = System.currentTimeMillis() + PATIENCE; while (id == null) { Set<String> now = ids(watch.await("list")); now.removeAll(had); for (Iterator<String> i = now.iterator(); i.hasNext();) if (!i.next().matches("[0-9a-f]{64}")) i.remove(); if (now.size() > 1) throw new IOException("INSIDE many"); if (now.size() == 1) id = now.iterator().next(); else if (System.currentTimeMillis() > end) throw new IOException("INSIDE create"); }
            LEFT.put(key, id); term = door(s); term.enter(name, "terminal"); term.say("attach", id, false); if (term.await("attach").optInt(1) != 1503) throw new IOException("INSIDE attach"); term.say("resize", rows, cols); watch.calm(); term.calm(); ok = true;
        } finally { if (!ok) close(); }
        beat.schedule(new TimerTask() { public void run() { try { watch.send(9, new byte[0]); term.send(9, new byte[0]); if (term.dead()) term.close(); } catch (Throwable e) { term.close(); } } }, BEAT, BEAT);
        new Thread("inside list") { public void run() { try { for (;;) watch.next(); } catch (Exception e) { } } }.start(); // nobody waits for it, but it has to be read
        new Thread("inside") { public void run() { String why = "net";
            try { for (;;) { JSONArray m = term.next(); String n = m.optString(0); if (n.equals("data")) { String t = m.optString(1); if (t.length() > 0) out.text(t); } else if (n.equals("close")) { over = m.optInt(1) == 1501; why = over ? "" : m.optInt(1) == 1500 ? "taken" : "net"; break; } } }
            catch (IOException e) { } catch (InterruptedException e) { why = ""; }
            if (closing) why = ""; else cut = why.equals("net"); if (over) LEFT.remove(key); close(); out.closed(why);
        } }.start();
    }
    /** What DSM takes for its own address behind a router that hides the outer name from it, by that name. "" is the outer name itself. */
    private static final Map<String, String> AS = Collections.synchronizedMap(new HashMap<String, String>());
    /** DSM lets a console in only when the address of the page is the one it is asked by. A proxy in a router (KeenDNS, for one) may ask it by the inner address, so after a refusal that one is named too. It is the same NAS over the same checked connection. */
    private static Talk door(Syno s) throws IOException {
        Syno.Line l = s.line(false); String host = l.host, had = AS.get(host); IOException first; try { return new Talk(l, had == null ? "" : had); } catch (IOException e) { if (!String.valueOf(e.getMessage()).startsWith("INSIDE ws400")) throw e; first = e; }
        Set<String> all = new LinkedHashSet<String>(); if (had != null) all.add(""); for (String h : inner(s)) { all.add("http://" + h + ":5000"); all.add("http://" + h); all.add("https://" + h + ":5001"); } int n = 0;
        for (String o : all) { if (o.equals(had) || ++n > 7) continue; try { Talk t = new Talk(s.line(false), o); AS.put(host, o); return t; } catch (IOException e) { if (!String.valueOf(e.getMessage()).startsWith("INSIDE ws400")) throw e; } } throw first;
    }
    /** Addresses of the NAS at home: the one that is set in Polka and those that DSM tells. */
    private static Set<String> inner(Syno s) {
        Set<String> r = new LinkedHashSet<String>(); try { if (s.homeAt() != null) r.add(new URL(s.homeAt()).getHost()); } catch (MalformedURLException e) { }
        try { JSONArray l = s.call("SYNO.DSM.Network", 1, "list", new HashMap<String, String>()).optJSONArray("interfaces"); for (int i = 0; l != null && i < l.length(); i++) { JSONArray a = l.getJSONObject(i).optJSONArray("ip"); for (int k = 0; a != null && k < a.length(); k++) { Object x = a.get(k); String ip = x instanceof JSONObject ? ((JSONObject) x).optString("address") : String.valueOf(x); if (ip.matches("(192\\.168|10\\.\\d{1,3}|172\\.(1[6-9]|2\\d|3[01]))(\\.\\d{1,3}){2}")) r.add(ip); } } } catch (Exception e) { /* not told */ }
        return r;
    }
    /** For the report: does DSM open its door for consoles at all. Nothing is started. */
    static String probe(Syno s) {
        try { door(s).close(); return ""; } catch (Exception e) { String m = String.valueOf(e.getMessage()); return m.startsWith("OTHERCERT ") ? "cert " + m.split(" ")[2] : m.startsWith("INSIDE ") ? m.substring(7) : e.getClass().getSimpleName() + ": " + clean(m); }
    }
    private static String clean(String m) { m = m.replaceAll("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:\\d+)?|[0-9a-fA-F:]{8,}", "*").replaceAll("[\\p{Cntrl}\\s]+", " ").trim(); return m.length() > 90 ? m.substring(0, 90) : m; }
    @Override public void write(String s) throws IOException { term.say("data", s); }
    @Override public void size(int cols, int rows) throws IOException { term.say("resize", rows, cols); }
    /** A session that has not ended is ended, or its shell would go on in the container. */
    @Override public void close() { if (closing) return; closing = true; beat.cancel(); if (term != null) term.close(); if (watch != null) { if (id != null && !over) try { watch.say("delete", id); if (!cut) LEFT.remove(key); /* over a broken line nobody has heard it */ } catch (IOException e) { /* the next time */ } watch.close(); } }

    private static boolean yes(JSONArray m, int i) { Object v = m.opt(i); return v != null && v != JSONObject.NULL && !Boolean.FALSE.equals(v) && !(v instanceof Number && ((Number) v).intValue() == 0) && !"".equals(v); }
    /** ["list", [id, title, id, title, ...]] */
    private static Set<String> ids(JSONArray m) { Set<String> r = new LinkedHashSet<String>(); JSONArray l = m.optJSONArray(1); if (l != null) for (int i = 0; i < l.length(); i += 2) r.add(l.optString(i)); return r; }

    /** One WebSocket with messages of text. */
    static final class Talk implements Closeable {
        private final Socket s; private final InputStream in; private final OutputStream out; private final SecureRandom dice = new SecureRandom(); private volatile long heard = System.currentTimeMillis(); private volatile boolean echo;
        /** origin: the address of the page as DSM should see it, "" for the one that is in use. */
        Talk(Syno.Line l, String origin) throws IOException { this(l, origin, "/docker/ws"); }
        Talk(Syno.Line l, String origin, String path) throws IOException {
            s = l.s; in = new BufferedInputStream(s.getInputStream(), 65536); out = s.getOutputStream(); boolean ok = false;
            try { s.setSoTimeout(PATIENCE); byte[] k = new byte[16]; dice.nextBytes(k); String key = Wire.b64(k);
                String at = l.host.replaceFirst(l.tls ? ":443$" : ":80$", ""); // as a browser writes it: DSM compares the two
                put(("GET " + path + " HTTP/1.1\r\nHost: " + at + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nOrigin: " + (origin.length() > 0 ? origin : (l.tls ? "https://" : "http://") + at) + "\r\nSec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n" + l.secrets + "\r\n").getBytes("US-ASCII"));
                String first = line(), a = null, x; for (int i = 0; (x = line()).length() > 0; i++) { if (i > 100) throw new IOException("INSIDE ws0"); if (x.toLowerCase(Locale.ROOT).startsWith("sec-websocket-accept:")) a = x.substring(21).trim(); }
                String[] p = first.split(" "); if (p.length < 2 || !p[0].startsWith("HTTP/1.") || !p[1].matches("\\d{3}")) throw new IOException("INSIDE ws0"); if (!p[1].equals("101")) throw new IOException(("INSIDE ws" + p[1] + " " + words()).trim());
                if (!Wire.b64(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes("US-ASCII"))).equals(a)) throw new IOException("INSIDE ws0"); ok = true;
            } catch (NoSuchAlgorithmException e) { throw new IOException(e); } finally { if (!ok) close(); }
        }
        /** What the refusal says of itself, without names and numbers of the network. */
        private String words() { byte[] b = new byte[600]; int n = 0; try { s.setSoTimeout(1500); for (int r; n < b.length && (r = in.read(b, n, b.length - n)) > 0; n += r) if (new String(b, 0, n, "ISO-8859-1").contains("</html>")) break; } catch (IOException e) { } try { return clean(new String(b, 0, n, "UTF-8").replaceAll("(?s)<(style|script|title).*?</\\1>|<[^>]*>", " ")); } catch (UnsupportedEncodingException e) { return ""; } }
        void enter(String name, String as) throws IOException { say("enter", name, as); if (!yes(await("enter"), 1)) throw new IOException("INSIDE enter"); }
        /** The next message with this name; others are passed over. */
        JSONArray await(String name) throws IOException { long end = System.currentTimeMillis() + PATIENCE; while (System.currentTimeMillis() < end) { JSONArray m = next(); if (m.optString(0).equals(name)) return m; } throw new SocketTimeoutException(); }
        /** From now on silence is not a fault: nobody types. */
        void calm() throws IOException { s.setSoTimeout(0); }
        /** Silence is only a sign where our calls are answered at all. */
        boolean dead() { return echo && System.currentTimeMillis() - heard > HUSH; }
        void say(Object... v) throws IOException { JSONArray m = new JSONArray(); for (Object x : v) m.put(x); send(1, m.toString().getBytes("UTF-8")); }
        void send(int code, byte[] d) throws IOException {
            ByteArrayOutputStream b = new ByteArrayOutputStream(d.length + 14); b.write(0x80 | code); if (d.length < 126) b.write(0x80 | d.length); else if (d.length < 65536) { b.write(0x80 | 126); b.write(d.length >> 8); b.write(d.length); } else { b.write(0x80 | 127); for (int i = 56; i >= 0; i -= 8) b.write((int) ((long) d.length >> i)); }
            byte[] m = new byte[4]; dice.nextBytes(m); b.write(m); for (int i = 0; i < d.length; i++) b.write(d[i] ^ m[i & 3]); put(b.toByteArray());
        }
        private synchronized void put(byte[] b) throws IOException { out.write(b); out.flush(); }
        private String line() throws IOException { StringBuilder b = new StringBuilder(); int c; while ((c = in.read()) != '\n') { if (c < 0 || b.length() > 8000) throw new IOException("INSIDE ws0"); if (c != '\r') b.append((char) c); } return b.toString(); }
        private byte[] take(int n) throws IOException { byte[] b = new byte[n]; for (int at = 0, r; at < n; at += r) if ((r = in.read(b, at, n - at)) < 0) throw new EOFException(); return b; }
        /** The next whole message; what is not an array is passed over. */
        JSONArray next() throws IOException { for (;;) try { return new JSONArray(new String(raw(), "UTF-8")); } catch (JSONException e) { /* the next one */ } }
        byte[] raw() throws IOException {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            for (;;) { byte[] h = take(2); heard = System.currentTimeMillis(); int code = h[0] & 15; long n = h[1] & 127; if ((h[1] & 0x80) != 0) throw new IOException("INSIDE ws0"); if (n >= 126) { byte[] l = take(n == 126 ? 2 : 8); n = 0; for (byte x : l) n = n << 8 | x & 255; } if (n < 0 || n > BIG || all.size() + n > BIG || code > 7 && n > 125) throw new IOException("BIG");
                byte[] d = take((int) n); if (code == 8) throw new EOFException(); if (code == 9) { send(10, d); continue; } if (code == 10) { echo = true; continue; } if (code > 7) continue;
                all.write(d); if ((h[0] & 0x80) == 0) continue; return all.toByteArray(); }
        }
        @Override public void close() { try { s.close(); } catch (IOException e) { } }
    }
}
