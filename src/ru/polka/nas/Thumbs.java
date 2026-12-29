// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.HttpURLConnection;
import java.security.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.json.*;

/** Previews from the NAS with a disk cache. No Android classes here, so it is tested on a plain JVM. */
final class Thumbs {
    private static final Semaphore gate = new Semaphore(10);

    /** space is null for File Station, otherwise SYNO.Foto or SYNO.FotoTeam; id is a path, a photo unit id or, with size "face", a person. */
    static File get(Syno nas, File dir, String space, String size, String key, String id) throws IOException {
        File f = file(nas, dir, space, size, key, id);
        if (f.length() > 0) return f;
        dir.mkdirs();
        // The size asked for may be missing on the NAS: a smaller one is better than nothing.
        String[] sizes = size.equals("face") ? new String[] { "face" } : size.equals("xl") ? new String[] { "xl", "m", "sm" } : size.equals("large") ? new String[] { "large", "medium" } : size.equals("medium") ? new String[] { "medium", "large", "small" } : size.equals("m") ? new String[] { "m", "sm" } : space != null ? new String[] { "sm", "m" } : new String[] { "small", "medium" };
        IOException last = null;
        gate.acquireUninterruptibly();
        try {
            for (String s : sizes) for (int quoted = 1; quoted >= 0; quoted--) try { fetch(nas, f, space, s, key, id, quoted == 1); return f; }
                catch (Syno.ApiError e) { if (e.code == 102 || e.code == 105 || e.api.equals("SYNO.API.Auth")) throw e; last = e; }
                catch (FileNotFoundException e) { last = e; }
                catch (IOException e) { if (!String.valueOf(e.getMessage()).matches("HTTP .*|NOT_DSM|EMPTY")) throw e; last = e; }
        } finally { gate.release(); }
        throw last;
    }
    static File file(Syno nas, File dir, String space, String size, String key, String id) throws IOException { return new File(dir, hash(nas.base + "|" + space + "|" + size + "|" + key + "|" + id)); }
    /** A name for a file of the cache; nothing depends on its secrecy. */
    static String hash(String s) throws IOException {
        try {
            byte[] h = MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8"));
            StringBuilder n = new StringBuilder(); for (byte b : h) n.append(String.format(Locale.ROOT, "%02x", b & 255));
            return n.toString();
        } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }
    private static void fetch(Syno nas, File f, String space, String size, String key, String id, boolean quoted) throws IOException {
        Map<String, String> q = new LinkedHashMap<String, String>();
        if (space != null) { q.put("id", id); q.put("cache_key", str(key, quoted)); boolean face = size.equals("face"); /* of a person, asked by its number; there is one size only */ q.put("type", str(face ? "person" : "unit", quoted)); if (!face) q.put("size", str(size, quoted)); }
        else { q.put("path", str(id, quoted)); q.put("size", str(size, quoted)); }
        HttpURLConnection c = space != null ? nas.open(space + ".Thumbnail", size.equals("face") ? 2 : 1, "get", q) : nas.open("SYNO.FileStation.Thumb", 2, "get", q);
        nas.track(c); try { write(f, c.getInputStream()); } finally { nas.done(c); c.disconnect(); }
    }
    // DSM releases differ in whether text parameters come as JSON strings or bare.
    private static String str(String s, boolean quoted) { return quoted ? JSONObject.quote(s).replace("\\/", "/") : s; }

    static void write(File f, InputStream in) throws IOException {
        File t = File.createTempFile("thumb", null, f.getParentFile());
        try {
            OutputStream o = new FileOutputStream(t);
            try { byte[] b = new byte[16384]; int k; while ((k = in.read(b)) > 0) o.write(b, 0, k); } finally { o.close(); in.close(); }
            if (t.length() == 0) throw new IOException("EMPTY");
            if (!t.renameTo(f)) throw new IOException("STORAGE");
        } finally { t.delete(); }
    }
}
