package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Tests Stream lifecycle (TTL, max entries, logout drop, bounded pool) and Thumbs SHA-256 cache keys. */
public class StreamTest {
    static int fails;
    static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); if (!c) fails++; }
    static int code(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(3000); c.setReadTimeout(3000);
        try { return c.getResponseCode(); } finally { c.disconnect(); }
    }
    static byte[] get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(3000); c.setReadTimeout(3000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
            InputStream i = c.getInputStream(); while ((n = i.read(b)) > 0) o.write(b, 0, n);
            return o.toByteArray();
        } finally { c.disconnect(); }
    }
    static Stream.Entry fileEntry(Syno api, File f) {
        Stream.Entry e = new Stream.Entry(); e.api = api; e.file = f; e.mime = "application/octet-stream"; return e;
    }

    public static void main(String[] a) throws Exception {
        File f = File.createTempFile("streamtest", ".bin"); f.deleteOnExit();
        byte[] data = "0123456789abcdef".getBytes("UTF-8");
        FileOutputStream w = new FileOutputStream(f); try { w.write(data); } finally { w.close(); }

        Syno s1 = new Syno("https://127.0.0.1:5001", "u1", "p1", null, null);
        Syno s2 = new Syno("https://127.0.0.1:5002", "u2", "p2", null, null);

        // 1. Bounded size (MAX) evicts oldest regular entries while keeping active peek
        int origMax = Stream.MAX; long origTtl = Stream.TTL;
        Stream.MAX = 3; Stream.TTL = 60000L;
        String up = Stream.peek(fileEntry(s1, f), "peek.bin");
        String u1 = Stream.add(fileEntry(s1, f), "a.bin");
        String u2 = Stream.add(fileEntry(s1, f), "b.bin");
        String u3 = Stream.add(fileEntry(s1, f), "c.bin");
        ok(code(up) == 200 && code(u1) == 404 && code(u2) == 200 && code(u3) == 200,
            "Stream.MAX evicts oldest non-peek entry and preserves peek");
        Stream.unpeek();
        ok(code(up) == 404, "Stream.unpeek removes peek entry");

        // 2. TTL expiration
        Stream.TTL = 40L;
        String uExp = Stream.add(fileEntry(s1, f), "exp.bin");
        ok(code(uExp) == 200, "fresh stream entry is served before TTL");
        Thread.sleep(80);
        ok(code(uExp) == 404, "expired stream entry returns 404 after TTL");
        Stream.TTL = origTtl; Stream.MAX = origMax;

        // 3. Stream.drop(Syno) clears entries and DLNA shares of signed-out NAS only
        String d1 = Stream.add(fileEntry(s1, f), "s1.bin");
        String d2 = Stream.add(fileEntry(s2, f), "s2.bin");
        InetAddress lo = InetAddress.getByName("127.0.0.1");
        String tv1 = Stream.share(fileEntry(s1, f), "tv1.bin", lo, lo);
        String tv2 = Stream.share(fileEntry(s2, f), "tv2.bin", lo, lo);
        Stream.seen = System.currentTimeMillis();
        Stream.drop(s1);
        ok(code(d1) == 404 && code(d2) == 200, "Stream.drop removes only the target NAS loopback entries");
        ok(code(tv1) == 404 && code(tv2) == 200 && Stream.shared(), "Stream.drop keeps other NAS DLNA share open");
        Stream.drop(s2);
        ok(code(d2) == 404 && Stream.seen == 0 && !Stream.shared(), "Stream.drop resets seen and closes DLNA when empty");

        // 4. Concurrent requests served cleanly through bounded worker pool
        final String uc = Stream.add(fileEntry(s1, f), "conc.bin");
        ExecutorService ex = Executors.newFixedThreadPool(10);
        List<Future<Boolean>> fs = new ArrayList<Future<Boolean>>();
        for (int i = 0; i < 20; i++) {
            fs.add(ex.submit(new Callable<Boolean>() {
                public Boolean call() {
                    try { return Arrays.equals(get(uc), data); } catch (IOException e) { return false; }
                }
            }));
        }
        boolean allOk = true;
        for (Future<Boolean> fu : fs) if (!Boolean.TRUE.equals(fu.get())) allOk = false;
        ex.shutdownNow();
        Stream.drop(s1);
        ok(allOk, "20 concurrent stream requests succeed through worker pool");

        // 5. Thumbs.hash uses SHA-256 (64 lowercase hex chars) and avoids collisions
        String h1 = Thumbs.hash("nas1|note|a"), h2 = Thumbs.hash("nas1|note|b");
        File tf1 = Thumbs.file(s1, new File("/tmp"), null, "small", "k", "/a.jpg");
        File tf2 = Thumbs.file(s1, new File("/tmp"), null, "small", "k", "/b.jpg");
        ok(h1.matches("[0-9a-f]{64}") && !h1.equals(h2) && tf1.getName().length() == 64 && !tf1.equals(tf2),
            "Thumbs.hash and Thumbs.file produce 64-char SHA-256 cache keys");

        System.exit(fails == 0 ? 0 : 1);
    }
}
