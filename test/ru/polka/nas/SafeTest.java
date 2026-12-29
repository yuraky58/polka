// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;

/** What a signed-out NAS leaves behind, a password that must not go to a stranger, and the move of offline folders. */
public class SafeTest {
    static void ck(boolean b, String m) { System.out.println((b ? "PASS " : "FAIL ") + m); }
    static int code(String u) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setConnectTimeout(3000); c.setReadTimeout(3000); try { return c.getResponseCode(); } finally { c.disconnect(); } }
    static Stream.Entry entry(Syno s, File f) { Stream.Entry e = new Stream.Entry(); e.api = s; e.file = f; e.mime = "text/plain"; return e; }
    static void write(File f, String s) throws IOException { f.getParentFile().mkdirs(); FileOutputStream o = new FileOutputStream(f); try { o.write(s.getBytes("UTF-8")); } finally { o.close(); } }
    static String read(File f) throws IOException { InputStream i = new FileInputStream(f); try { byte[] b = new byte[4096]; int n = i.read(b); return n < 0 ? "" : new String(b, 0, n, "UTF-8"); } finally { i.close(); } }
    static String err(Qbit q) { try { q.version(); return "ok"; } catch (Exception e) { return Errors.of(e); } }

    public static void main(String[] a) throws Exception {
        final File tmp = new File("/tmp/safet"); Mirror.wipe(tmp); File f = new File(tmp, "a.txt"); write(f, "0123456789");
        Syno one = new Syno("https://127.0.0.1:1", "u", "p", null, null), two = new Syno("https://127.0.0.1:2", "u", "p", null, null); InetAddress me = InetAddress.getByName("127.0.0.1");
        String film = Stream.add(entry(one, f), "film"), other = Stream.add(entry(two, f), "other"), pk = Stream.peek(entry(one, f), "peek"), tv1 = Stream.share(entry(one, f), "tv", me, me), tv2 = Stream.share(entry(two, f), "tv", me, me);
        ck(code(film) == 200 && code(pk) == 200 && code(tv1) == 200, "streams are served"); Stream.drop(one);
        ck(code(film) == 404 && code(pk) == 404 && code(tv1) == 404, "after signing out nothing of that NAS is served"); ck(code(other) == 200 && code(tv2) == 200, "the other NAS goes on"); Stream.drop(two); ck(!Stream.shared(), "the door for the TV is closed with the last film");
        film = Stream.add(entry(one, f), "film"); Thread.sleep(5); List<String> songs = new ArrayList<String>(); for (int i = 0; i < 3 * Stream.MOST; i++) { songs.add(Stream.add(entry(one, f), "s" + i)); if (i % 20 == 0) { Thread.sleep(3); code(film); } }
        ck(code(film) == 200 && code(songs.get(0)) == 404 && code(songs.get(songs.size() - 1)) == 200, "old addresses go, the one in use stays"); Stream.drop(one);

        // a[0] a qBittorrent over http, a[1] a DSM at the same host
        Syno nas = new Syno("https://nas.example:5001", "u", "p", null, null); nas.home("http://127.0.0.1:1", null); Qbit q = new Qbit(a[0], "admin", "adminadmin", null); q.nas = nas;
        String s = err(q); ck(s.equals("qb:away"), "no NAS at the home address: the password is not sent: " + s);
        nas = new Syno("https://127.0.0.1:1", "u", "p", null, null); q = new Qbit(a[0], "admin", "adminadmin", null); q.nas = nas; s = err(q); ck(s.equals("qb:away"), "the only address is https and does not answer: " + s);
        nas = new Syno(a[1], "u", "p", null, null); nas.home(a[1], null); q = new Qbit(a[0], "admin", "adminadmin", null); q.nas = nas; s = err(q); ck(!s.equals("qb:away"), "the NAS is there: goes on: " + s);
        nas.home("http://127.0.0.1:1", null); nas.fresh(); s = err(q); ck(s.equals("qb:away"), "another network within half a minute: asked anew, the password is not sent: " + s);
        nas = new Syno("https://10.255.255.1:5001", "u", "p", null, null); q = new Qbit(a[0], "admin", "adminadmin", null); q.nas = nas; s = err(q); ck(s.equals("qb:away"), "another machine of the network, and the NAS there is silent: " + s); nas = new Syno("https://nas.example.org:5001", "u", "p", null, null); q = new Qbit(a[0], "admin", "adminadmin", null); q.nas = nas; s = err(q); ck(!s.equals("qb:away"), "no home address known: nothing to compare with: " + s);

        final File ext = new File(tmp, "ext/id"), in = new File(tmp, "int/id"); write(new File(ext, "x/y.txt"), "one"); write(new File(ext, "z.txt"), "two"); write(new File(tmp, "ext/id.json"), "{\"a\":1}"); new File(ext, "z.txt").setLastModified(1600000000000L); new File(tmp, "int").mkdirs();
        Mirror.Stop no = new Mirror.Stop() { public boolean now() { return false; } }; final int[] n = { 0 }; boolean halt = false;
        try { Mirror.shift(ext, in, new Mirror.Stop() { public boolean now() { return ++n[0] > 3; } }); } catch (Syno.Halt e) { halt = true; }
        ck(halt && !in.exists() && !new File(tmp, "int/id.mig").exists() && !new File(tmp, "int/id.json").exists() && read(new File(ext, "x/y.txt")).equals("one"), "a move that was stopped changes nothing");
        ck(Mirror.shift(ext, in, no) && !ext.exists() && !new File(tmp, "ext/id.json").exists() && read(new File(in, "x/y.txt")).equals("one") && new File(in, "z.txt").lastModified() == 1600000000000L && read(new File(tmp, "int/id.json")).equals("{\"a\":1}"), "moved whole, with times and index");
        write(new File(ext, "z.txt"), "old"); ck(!Mirror.shift(ext, in, no) && read(new File(in, "z.txt")).equals("two"), "what is at the new place is never overwritten"); Mirror.wipe(tmp); System.exit(0);
    }
}
