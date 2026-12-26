package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

/** Lets a video player read a NAS file piece by piece: a loopback-only HTTP relay with unguessable addresses. */
final class Stream {
    static final class Entry { Syno api; String name, method = "download"; int ver; Map<String, String> params; String mime; File file; volatile long at; }
    static long TTL = 7200000L; static int MAX = 16;
    private static final Map<String, Entry> entries = new ConcurrentHashMap<String, Entry>();
    private static final Deque<String> ids = new ArrayDeque<String>();
    private static final ExecutorService pool = workers();
    private static ServerSocket server;

    private static ExecutorService workers() {
        ThreadPoolExecutor p = new ThreadPoolExecutor(24, 24, 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(32), new ThreadFactory() {
            public Thread newThread(Runnable r) { Thread t = new Thread(r, "stream"); t.setDaemon(true); return t; }
        });
        p.allowCoreThreadTimeOut(true); return p;
    }
    private static void submit(final Socket k, final Map<String, Entry> m) {
        try { pool.execute(new Runnable() { public void run() { serve(k, m); } }); }
        catch (RejectedExecutionException x) { try { k.close(); } catch (IOException e) { } }
    }

    /** A film in another player lives only as long as this process does. */
    static volatile long seen; static boolean watched() { return seen > 0 && System.currentTimeMillis() - seen < 1800000L; }
    static synchronized String add(Entry e, String file) throws IOException {
        if (server == null || server.isClosed()) {
            server = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
            final ServerSocket s = server;
            Thread t = new Thread() { public void run() {
                try { for (;;) { submit(s.accept(), entries); } } catch (IOException x) { }
            } };
            t.setDaemon(true); t.start();
        }
        long now = System.currentTimeMillis(); e.at = now;
        for (Iterator<String> i = ids.iterator(); i.hasNext(); ) {
            String k = i.next(); Entry x = entries.get(k);
            if (x == null || (!k.equals(peek) && now - x.at > TTL)) { entries.remove(k); i.remove(); }
        }
        while (ids.size() >= MAX) {
            String drop = null;
            for (Iterator<String> i = ids.iterator(); i.hasNext(); ) { String k = i.next(); if (!k.equals(peek)) { drop = k; i.remove(); break; } }
            if (drop == null) break;
            entries.remove(drop);
        }
        byte[] b = new byte[16]; new SecureRandom().nextBytes(b);
        StringBuilder id = new StringBuilder(); for (byte x : b) id.append(String.format(Locale.ROOT, "%02x", x & 255));
        String key = id.toString(); entries.put(key, e); ids.add(key);
        return "http://127.0.0.1:" + server.getLocalPort() + "/" + key + "/" + Syno.enc(file).replace("+", "%20");
    }
    /** The one file that is being previewed; the one before it is no longer served. */
    private static String peek;
    static synchronized String peek(Entry e, String file) throws IOException { unpeek(); String u = add(e, file); peek = u.split("/")[3]; return u; }
    static synchronized void unpeek() { if (peek != null) { entries.remove(peek); ids.remove(peek); } peek = null; }
    /** Drops every stream belonging to a NAS that the user has signed out from. */
    static synchronized void drop(Syno api) {
        if (api == null) return;
        for (Iterator<Map.Entry<String, Entry>> i = entries.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<String, Entry> x = i.next();
            if (x.getValue().api == api) { i.remove(); ids.remove(x.getKey()); if (x.getKey().equals(peek)) peek = null; }
        }
        if (entries.isEmpty()) seen = 0;
        boolean any = false;
        for (Iterator<Map.Entry<String, Entry>> i = open.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<String, Entry> x = i.next();
            if (x.getValue().api == api) { i.remove(); order.remove(x.getKey()); any = true; }
        }
        if (any && open.isEmpty()) unshare();
    }
    /** Whether the page asks for something that this relay serves. */
    static synchronized boolean ours(String url) { return server != null && url.startsWith("http://127.0.0.1:" + server.getLocalPort() + "/"); }
    // ---- for a TV: a second door on the home network, opened only while something is shown and only to that TV

    private static final Map<String, Entry> open = new ConcurrentHashMap<String, Entry>(); private static final Deque<String> order = new ArrayDeque<String>(); private static ServerSocket lan; private static InetAddress guest; private static volatile long used;
    static synchronized String share(Entry e, String file, InetAddress me, InetAddress tv) throws IOException {
        if (lan == null || lan.isClosed() || !lan.getInetAddress().equals(me)) { unshare(); lan = new ServerSocket(0, 16, me); final ServerSocket s = lan;
            Thread t = new Thread() { public void run() { try { for (;;) { final Socket k = s.accept(); if (!k.getInetAddress().equals(guest)) { k.close(); continue; } submit(k, open); } } catch (IOException x) { } } }; t.setDaemon(true); t.start(); }
        guest = tv; used = System.currentTimeMillis(); byte[] b = new byte[16]; new SecureRandom().nextBytes(b); StringBuilder id = new StringBuilder(); for (byte x : b) id.append(String.format(Locale.ROOT, "%02x", x & 255)); open.put(id.toString(), e); order.add(id.toString()); while (order.size() > 4) open.remove(order.remove());
        return "http://" + me.getHostAddress() + ":" + lan.getLocalPort() + "/" + id + "/" + Syno.enc(file).replace("+", "%20");
    }
    static synchronized void unshare() { open.clear(); order.clear(); if (lan != null) try { lan.close(); } catch (IOException e) { } lan = null; }
    /** Forgotten for two hours, the door closes by itself. */
    static synchronized boolean shared() { if (lan != null && System.currentTimeMillis() - used > 7200000L) unshare(); return lan != null; }

    private static void serve(Socket k, Map<String, Entry> entries) {
        HttpURLConnection c = null;
        try {
            k.setSoTimeout(30000);
            BufferedReader in = new BufferedReader(new InputStreamReader(k.getInputStream(), "ISO-8859-1"));
            String first = in.readLine(), range = null, l;
            while ((l = in.readLine()) != null && l.length() > 0) if (l.toLowerCase(Locale.ROOT).startsWith("range:")) range = l.substring(6).trim();
            String[] q = first == null ? new String[0] : first.split(" ");
            OutputStream out = k.getOutputStream();
            String[] path = q.length > 1 ? q[1].split("/") : new String[0];
            Entry e = path.length > 1 ? entries.get(path[1]) : null;
            if (e != null && entries == Stream.entries && !path[1].equals(peek) && System.currentTimeMillis() - e.at > TTL) { synchronized (Stream.class) { Stream.entries.remove(path[1]); ids.remove(path[1]); } e = null; }
            if (e == null || !(q[0].equals("GET") || q[0].equals("HEAD"))) { out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes()); return; }
            if (entries == open) used = System.currentTimeMillis(); else e.at = System.currentTimeMillis();
            if (e.file != null) { long z = e.file.length(), from = 0, to = z - 1; boolean cut = false; java.util.regex.Matcher m = java.util.regex.Pattern.compile("bytes=(\\d+)-(\\d*)").matcher(range == null ? "" : range); if (m.matches() && Long.parseLong(m.group(1)) < z) { from = Long.parseLong(m.group(1)); if (m.group(2).length() > 0) to = Math.min(to, Long.parseLong(m.group(2))); cut = true; }
                out.write(((cut ? "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes " + from + "-" + to + "/" + z : "HTTP/1.1 200 OK") + "\r\nContent-Type: " + e.mime + "\r\nContent-Length: " + (to - from + 1) + "\r\nAccept-Ranges: bytes\r\ntransferMode.dlna.org: Interactive\r\nConnection: close\r\n\r\n").getBytes("ISO-8859-1")); if (q[0].equals("HEAD")) return;
                RandomAccessFile f = new RandomAccessFile(e.file, "r"); try { f.seek(from); byte[] b = new byte[65536]; long left = to - from + 1; int n; while (left > 0 && (n = f.read(b, 0, (int) Math.min(b.length, left))) > 0) { out.write(b, 0, n); left -= n; } } finally { f.close(); } out.flush(); return; }
            c = e.api.open(e.name, e.ver, e.method, e.params, range == null ? "bytes=0-" : range);
            boolean part = c.getResponseCode() == 206;
            StringBuilder h = new StringBuilder(part && range != null ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            h.append("Content-Type: ").append(e.mime).append("\r\nConnection: close\r\n"); if (entries == open) h.append("transferMode.dlna.org: Streaming\r\n");
            if (part) h.append("Accept-Ranges: bytes\r\n");
            String len = c.getHeaderField("Content-Length"), cr = c.getHeaderField("Content-Range");
            if (len != null) h.append("Content-Length: ").append(len).append("\r\n");
            if (part && range != null && cr != null) h.append("Content-Range: ").append(cr).append("\r\n");
            out.write(h.append("\r\n").toString().getBytes("ISO-8859-1"));
            if (q[0].equals("HEAD")) return;
            long left = len == null ? -1 : Long.parseLong(len), at = 0; if (part && cr != null && cr.matches("bytes \\d+-.*")) at = Long.parseLong(cr.substring(6, cr.indexOf('-')));
            byte[] b = new byte[65536]; InputStream src = c.getInputStream();
            for (int tries = 0; ; ) { // when the phone changes networks, the film goes on from the same byte
                int n; try { n = src.read(b); } catch (IOException x) { n = -1; }
                if (n > 0) { out.write(b, 0, n); if (entries == open) used = System.currentTimeMillis(); else { e.at = System.currentTimeMillis(); if (seen > 0) seen = e.at; } at += n; left -= n; tries = 0; continue; }
                if (len == null || left <= 0) break;
                for (;;) { c.disconnect(); if (++tries > 6) return; try { Thread.sleep(tries * 700L); } catch (InterruptedException x) { return; }
                    try { c = e.api.open(e.name, e.ver, e.method, e.params, "bytes=" + at + "-" + (at + left - 1)); if (c.getResponseCode() != 206) return; src = c.getInputStream(); break; } catch (Syno.ApiError x) { return; } catch (IOException x) { } }
            }
            out.flush();
        } catch (IOException e) { /* the player seeks by dropping the connection */ }
        finally { if (c != null) c.disconnect(); try { k.close(); } catch (IOException e) { } }
    }
}
