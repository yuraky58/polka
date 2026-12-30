// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

/** Lets a video player read a NAS file piece by piece: a loopback-only HTTP relay with unguessable addresses. */
final class Stream {
    static final class Entry { Syno api; String name, method = "download"; int ver; Map<String, String> params; String mime; File file; volatile long at; /** It is for a player of another app. */ boolean away; /** How often it was asked for. */ volatile int asked; /** Of the file, when the list has told it. */ long size; }
    static int MOST = 64; // of the addresses given out; those not used for the longest time go first
    private static final ExecutorService crew = new ThreadPoolExecutor(0, 48, 20, TimeUnit.SECONDS, new SynchronousQueue<Runnable>(), new ThreadFactory() { public Thread newThread(Runnable r) { Thread t = new Thread(r, "stream"); t.setDaemon(true); return t; } });
    private static void hand(final Socket k, final Map<String, Entry> m) { try { crew.execute(new Runnable() { public void run() { serve(k, m); } }); } catch (RejectedExecutionException e) { try { k.close(); } catch (IOException x) { } } }
    private static final Map<String, Entry> entries = new ConcurrentHashMap<String, Entry>();
    private static ServerSocket server;

    /** Photos may answer with the whole file whatever part of it is asked for. Then what comes before the part is read and thrown away. */
    static void skip(InputStream in, long n) throws IOException { byte[] b = new byte[65536]; while (n > 0) { int k = in.read(b, 0, (int) Math.min(b.length, n)); if (k < 0) throw new EOFException(); n -= k; } }
    /** How long the file is: 0 if nobody knows. */
    static long all(HttpURLConnection c, boolean part, Entry e) { String r = c.getHeaderField("Content-Range"), l = c.getHeaderField("Content-Length"); if (part) return r != null && r.matches(".*/\\d+") ? Long.parseLong(r.substring(r.lastIndexOf('/') + 1)) : 0; return l != null && l.trim().matches("\\d+") ? Long.parseLong(l.trim()) : e.size; }

    /** A film in another player lives only as long as this process does. */
    static volatile long seen; private static final java.util.concurrent.atomic.AtomicInteger guests = new java.util.concurrent.atomic.AtomicInteger(); static long PAUSED = 1800000L, GONE = 180000L;
    /** A player that is only paused keeps its line open; one that has been closed drops it, and then a few minutes are enough. */
    static boolean watched() { return seen > 0 && System.currentTimeMillis() - seen < (guests.get() > 0 ? PAUSED : GONE); }
    /** The person is back in Polka: if nobody holds a line, the film is over. */
    static void back() { if (guests.get() == 0 && System.currentTimeMillis() - seen > 3000) seen = 0; }
    /** The film goes on in a player of another app: it is served for as long as one looks. */
    static synchronized boolean lend(String url) { if (!ours(url)) return false; String[] p = url.split("/"); Entry e = p.length > 3 ? entries.get(p[3]) : null; if (e == null) return false; e.away = true; seen = System.currentTimeMillis(); return true; }
    static synchronized String add(Entry e, String file) throws IOException {
        if (server == null || server.isClosed()) {
            server = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
            final ServerSocket s = server;
            Thread t = new Thread() { public void run() {
                try { for (;;) { hand(s.accept(), entries); } } catch (IOException x) { }
            } };
            t.setDaemon(true); t.start();
        }
        byte[] b = new byte[16]; new SecureRandom().nextBytes(b);
        StringBuilder id = new StringBuilder(); for (byte x : b) id.append(String.format(Locale.ROOT, "%02x", x & 255));
        e.at = System.currentTimeMillis(); while (entries.size() >= MOST) { String old = null; for (Map.Entry<String, Entry> x : entries.entrySet()) if (!x.getKey().equals(peek) && (old == null || x.getValue().at < entries.get(old).at)) old = x.getKey(); if (old == null) break; entries.remove(old); }
        entries.put(id.toString(), e);
        return "http://127.0.0.1:" + server.getLocalPort() + "/" + id + "/" + Syno.enc(file).replace("+", "%20");
    }
    /** The one file that is being previewed; the one before it is no longer served. */
    private static String peek;
    static synchronized String peek(Entry e, String file) throws IOException { unpeek(); String u = add(e, file); peek = u.split("/")[3]; return u; }
    static synchronized void unpeek() { if (peek != null) entries.remove(peek); peek = null; }
    /** The person has left this NAS: nothing of it is served any more, neither here nor to a TV. */
    static synchronized void drop(Syno api) {
        for (Iterator<Map.Entry<String, Entry>> i = entries.entrySet().iterator(); i.hasNext(); ) { Map.Entry<String, Entry> x = i.next(); if (x.getValue().api == api) { if (x.getKey().equals(peek)) peek = null; i.remove(); } } if (entries.isEmpty()) seen = 0;
        boolean any = false; for (Iterator<Map.Entry<String, Entry>> i = open.entrySet().iterator(); i.hasNext(); ) { Map.Entry<String, Entry> x = i.next(); if (x.getValue().api == api) { order.remove(x.getKey()); i.remove(); any = true; } } if (any && open.isEmpty()) unshare();
    }
    /** Whether the page asks for something that this relay serves. */
    static synchronized boolean ours(String url) { return server != null && url.startsWith("http://127.0.0.1:" + server.getLocalPort() + "/"); }
    // ---- for a TV: a second door on the home network, opened only while something is shown and only to that TV

    private static final Map<String, Entry> open = new ConcurrentHashMap<String, Entry>(); private static final Deque<String> order = new ArrayDeque<String>(); private static ServerSocket lan; private static InetAddress guest; private static volatile long used; private static final java.util.concurrent.atomic.AtomicInteger lines = new java.util.concurrent.atomic.AtomicInteger();
    static synchronized String share(Entry e, String file, InetAddress me, InetAddress tv) throws IOException {
        if (lan == null || lan.isClosed() || !lan.getInetAddress().equals(me)) { unshare(); lan = new ServerSocket(0, 16, me); final ServerSocket s = lan;
            Thread t = new Thread() { public void run() { try { for (;;) { final Socket k = s.accept(); if (!k.getInetAddress().equals(guest)) { k.close(); continue; } hand(k, open); } } catch (IOException x) { } } }; t.setDaemon(true); t.start(); }
        guest = tv; used = System.currentTimeMillis(); byte[] b = new byte[16]; new SecureRandom().nextBytes(b); StringBuilder id = new StringBuilder(); for (byte x : b) id.append(String.format(Locale.ROOT, "%02x", x & 255)); open.put(id.toString(), e); order.add(id.toString()); while (order.size() > 4) open.remove(order.remove());
        return "http://" + me.getHostAddress() + ":" + lan.getLocalPort() + "/" + id + "/" + Syno.enc(file).replace("+", "%20");
    }
    static synchronized void unshare() { open.clear(); order.clear(); if (lan != null) try { lan.close(); } catch (IOException e) { } lan = null; }
    static long PICTURE = 120000L;
    /** The door closes by itself: a picture is taken at once and then needs no door, a film may stand still for a while. The next picture opens it again. */
    static synchronized boolean shared() { if (lan != null && lines.get() == 0) { boolean film = false; for (Entry e : open.values()) film |= e.file == null; if (System.currentTimeMillis() - used > (film ? PAUSED : PICTURE)) unshare(); } return lan != null; }
    /** What a TV wants to be told about a file, both in its description and with the file itself. */
    static String dlna(String mime) { return mime.startsWith("image") ? "DLNA.ORG_PN=JPEG_LRG;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=00f00000000000000000000000000000" : "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"; }

    private static void serve(Socket k, Map<String, Entry> entries) {
        HttpURLConnection c = null; boolean guest = false, tv = false;
        try {
            k.setSoTimeout(30000);
            BufferedReader in = new BufferedReader(new InputStreamReader(k.getInputStream(), "ISO-8859-1"));
            String first = in.readLine(), range = null, l;
            while ((l = in.readLine()) != null && l.length() > 0) if (l.toLowerCase(Locale.ROOT).startsWith("range:")) range = l.substring(6).trim();
            String[] q = first == null ? new String[0] : first.split(" ");
            OutputStream out = k.getOutputStream();
            String[] path = q.length > 1 ? q[1].split("/") : new String[0];
            Entry e = path.length > 1 ? entries.get(path[1]) : null;
            if (e == null || !(q[0].equals("GET") || q[0].equals("HEAD"))) { out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes()); return; }
            e.at = System.currentTimeMillis(); e.asked++; if (entries == open) { used = e.at; tv = true; lines.incrementAndGet(); } if (e.away) { guest = true; guests.incrementAndGet(); seen = e.at; }
            if (e.file != null) { long z = e.file.length(), from = 0, to = z - 1; boolean cut = false; java.util.regex.Matcher m = java.util.regex.Pattern.compile("bytes=(\\d+)-(\\d*)").matcher(range == null ? "" : range); if (m.matches() && Long.parseLong(m.group(1)) < z) { from = Long.parseLong(m.group(1)); if (m.group(2).length() > 0) to = Math.min(to, Long.parseLong(m.group(2))); cut = true; }
                out.write(((cut ? "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes " + from + "-" + to + "/" + z : "HTTP/1.1 200 OK") + "\r\nContent-Type: " + e.mime + "\r\nContent-Length: " + (to - from + 1) + "\r\nAccept-Ranges: bytes\r\ntransferMode.dlna.org: Interactive\r\n" + (tv ? "contentFeatures.dlna.org: " + dlna(e.mime) + "\r\n" : "") + "Connection: close\r\n\r\n").getBytes("ISO-8859-1")); if (q[0].equals("HEAD")) return;
                RandomAccessFile f = new RandomAccessFile(e.file, "r"); try { f.seek(from); byte[] b = new byte[65536]; long left = to - from + 1; int n; while (left > 0 && (n = f.read(b, 0, (int) Math.min(b.length, left))) > 0) { out.write(b, 0, n); left -= n; } } finally { f.close(); } out.flush(); return; }
            c = e.api.open(e.name, e.ver, e.method, e.params, range == null ? "bytes=0-" : range);
            boolean part = c.getResponseCode() == 206, own = false; long left = -1, at = 0, whole = part ? 0 : all(c, false, e);
            if (!part && whole > 0) { own = true; long to = whole - 1; java.util.regex.Matcher m = java.util.regex.Pattern.compile("bytes=(\\d+)-(\\d*)").matcher(range == null ? "" : range); boolean cut = m.matches() && Long.parseLong(m.group(1)) < whole; if (cut) { at = Long.parseLong(m.group(1)); if (m.group(2).length() > 0) to = Math.min(to, Long.parseLong(m.group(2))); } left = to - at + 1;
                out.write(((cut ? "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes " + at + "-" + to + "/" + whole : "HTTP/1.1 200 OK") + "\r\nContent-Type: " + e.mime + "\r\nContent-Length: " + left + "\r\nAccept-Ranges: bytes\r\n" + (entries == open ? "transferMode.dlna.org: Streaming\r\ncontentFeatures.dlna.org: " + dlna(e.mime) + "\r\n" : "") + "Connection: close\r\n\r\n").getBytes("ISO-8859-1")); if (q[0].equals("HEAD")) return; }
            String len = own ? String.valueOf(left) : c.getHeaderField("Content-Length"), cr = c.getHeaderField("Content-Range"); if (!own) {
            StringBuilder h = new StringBuilder(part && range != null ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            h.append("Content-Type: ").append(e.mime).append("\r\nConnection: close\r\n"); if (entries == open) h.append("transferMode.dlna.org: Streaming\r\ncontentFeatures.dlna.org: ").append(dlna(e.mime)).append("\r\n");
            if (part) h.append("Accept-Ranges: bytes\r\n");
            if (len != null) h.append("Content-Length: ").append(len).append("\r\n");
            if (part && range != null && cr != null) h.append("Content-Range: ").append(cr).append("\r\n");
            out.write(h.append("\r\n").toString().getBytes("ISO-8859-1"));
            if (q[0].equals("HEAD")) return;
            left = len == null ? -1 : Long.parseLong(len); } if (part && cr != null && cr.matches("bytes \\d+-.*")) at = Long.parseLong(cr.substring(6, cr.indexOf('-')));
            byte[] b = new byte[65536]; InputStream src = c.getInputStream(); if (own) skip(src, at);
            for (int tries = 0; ; ) { // when the phone changes networks, the film goes on from the same byte
                int n; try { n = left == 0 ? -1 : src.read(b, 0, left > 0 ? (int) Math.min(b.length, left) : b.length); } catch (IOException x) { n = -1; }
                if (n > 0) { out.write(b, 0, n); e.at = System.currentTimeMillis(); if (entries == open) used = System.currentTimeMillis(); else if (e.away) seen = System.currentTimeMillis(); at += n; left -= n; tries = 0; continue; }
                if (len == null || left <= 0) break;
                for (;;) { c.disconnect(); if (++tries > 6) return; try { Thread.sleep(tries * 700L); } catch (InterruptedException x) { return; }
                    try { c = e.api.open(e.name, e.ver, e.method, e.params, "bytes=" + at + "-" + (at + left - 1)); if (c.getResponseCode() != 206) { if (!own) return; src = c.getInputStream(); skip(src, at); break; } src = c.getInputStream(); break; } catch (Syno.ApiError x) { return; } catch (IOException x) { } }
            }
            out.flush();
        } catch (IOException e) { /* the player seeks by dropping the connection */ }
        finally { if (guest) guests.decrementAndGet(); if (tv) { used = System.currentTimeMillis(); lines.decrementAndGet(); } if (c != null) c.disconnect(); try { k.close(); } catch (IOException e) { } }
    }
}
