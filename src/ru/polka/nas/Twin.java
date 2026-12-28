// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.security.*;
import java.util.*;
import org.json.*;

/** Finds the copy of a phone file on the NAS and makes sure it is the same to the last byte. */
final class Twin {
    private final Syno nas; private final Map<Long, List<String>> bySize = new HashMap<Long, List<String>>(); int files; private final Map<String, String> marks = new HashMap<String, String>();
    /** Size and time of a file on the NAS as they were when the list was made. */
    String mark(String path) { return marks.get(path); }
    private static String mark(JSONObject f) { Mirror.Item i = NasSide.item(f); return i.size + ":" + i.mtime; }
    /** Which of these files are on the NAS right now and have not changed since. */
    static Set<String> still(Syno nas, Map<String, String> want) throws IOException {
        Set<String> r = new HashSet<String>(); List<String> l = new ArrayList<String>(want.keySet());
        for (int i = 0; i < l.size(); i += 50) {
            List<String> part = l.subList(i, Math.min(l.size(), i + 50)); Map<String, String> p = new HashMap<String, String>(); p.put("path", new JSONArray(part).toString().replace("\\/", "/")); p.put("additional", "[\"size\",\"time\"]"); JSONArray a;
            try { a = nas.call("SYNO.FileStation.List", 2, "getinfo", p).optJSONArray("files"); } catch (Syno.ApiError e) { if (e.code == 408) { if (part.size() == 1) continue; for (String k : part) r.addAll(still(nas, Collections.singletonMap(k, want.get(k)))); continue; } throw e; }
            for (int k = 0; a != null && k < a.length(); k++) { JSONObject f = a.optJSONObject(k); if (f != null && f.has("isdir") && f.optInt("code") == 0 && mark(f).equals(want.get(f.optString("path")))) r.add(f.optString("path")); }
        }
        return r;
    }
    Twin(Syno nas) { this.nas = nas; }

    /** Remembers every file below a folder by its size. */
    void index(String root, Syno.Progress pr) throws IOException {
        Deque<String> q = new ArrayDeque<String>(); q.add(root);
        while (!q.isEmpty()) {
            Map<String, String> p = new HashMap<String, String>(); p.put("folder_path", JSONObject.quote(q.remove())); p.put("limit", "0"); p.put("additional", "[\"size\",\"time\"]");
            JSONArray l = nas.call("SYNO.FileStation.List", 2, "list", p).optJSONArray("files"); if (l == null) continue;
            for (int i = 0; i < l.length(); i++) {
                JSONObject f = l.optJSONObject(i); String n = f.optString("name"), path = f.optString("path");
                if (f.optBoolean("isdir")) { if (!n.startsWith("@") && !n.startsWith("#")) q.add(path); continue; }
                JSONObject a = f.optJSONObject("additional"); long z = a == null ? -1 : a.optLong("size", -1); if (z <= 0) continue;
                List<String> s = bySize.get(z); if (s == null) bySize.put(z, s = new ArrayList<String>()); s.add(path); marks.put(path, mark(f)); files++;
            }
            pr.at(files);
        }
    }
    /** Path of an identical file, or null. Only files of the same size are compared, the same name first. */
    String find(String name, long size, Syno.Source src, Syno.Progress pr) throws IOException {
        List<String> l = bySize.get(size); if (l == null) return null;
        final String stem = stem(name); l = new ArrayList<String>(l);
        Collections.sort(l, new Comparator<String>() { public int compare(String a, String b) { return rank(b) - rank(a); } int rank(String p) { return stem(p.substring(p.lastIndexOf('/') + 1)).startsWith(stem) ? 1 : 0; } });
        String mine = null;
        for (int i = 0; i < l.size() && i < 5; i++) { if (mine == null) mine = md5(src, size, pr); if (mine == null) return null; pr.at(0); if (mine.equals(nas.md5(l.get(i)))) return l.get(i); }
        return null;
    }
    private static String stem(String n) { int d = n.lastIndexOf('.'); return (d > 0 ? n.substring(0, d) : n).toLowerCase(Locale.ROOT); }
    static String md5(Syno.Source src, long size, Syno.Progress pr) throws IOException {
        MessageDigest m; try { m = MessageDigest.getInstance("MD5"); } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
        InputStream in = src.open(); long d = 0;
        try { byte[] b = new byte[131072]; int n; while ((n = in.read(b)) > 0) { m.update(b, 0, n); d += n; pr.at(d); } } finally { in.close(); }
        if (d != size) return null;
        StringBuilder s = new StringBuilder(); for (byte x : m.digest()) s.append(String.format("%02x", x)); return s.toString();
    }
}
