// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import org.json.*;

/** The NAS end of a pair of folders. Pure Java. */
final class NasSide implements Pair.Side {
    static final String SAFE = ".polka-trash";
    private final Syno s; private final String root, day; private final Syno.Progress pr; private final Set<String> made = new HashSet<String>();
    NasSide(Syno s, String root, String day, Syno.Progress pr) { this.s = s; this.root = root; this.day = day; this.pr = pr; }
    static String q(String p) { return JSONObject.quote(p).replace("\\/", "/"); }
    public Map<String, Pair.Meta> list() throws IOException { Map<String, Pair.Meta> m = new HashMap<String, Pair.Meta>(); walk("", m); return m; }
    private void walk(String rel, Map<String, Pair.Meta> m) throws IOException { pr.at(0); for (Mirror.Item i : listing(s, root + (rel.length() > 0 ? "/" + rel : ""))) { String k = rel.length() > 0 ? rel + "/" + i.name : i.name; if (Pair.skip(k)) continue; if (i.dir) walk(k, m); else m.put(k, new Pair.Meta(i.size, i.mtime * 1000)); } }
    public Pair.Meta stat(String k) throws IOException { JSONObject f = info(root + "/" + k); if (f == null || f.optBoolean("isdir")) return null; Mirror.Item i = item(f); return new Pair.Meta(i.size, i.mtime * 1000); }
    private JSONObject info(String path) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("path", "[" + q(path) + "]"); p.put("additional", "[\"size\",\"time\"]"); JSONArray a;
        try { a = s.call("SYNO.FileStation.List", 2, "getinfo", p).optJSONArray("files"); } catch (Syno.ApiError e) { if (e.code == 408) return null; throw e; }
        if (a == null) throw new IOException("NOT_DSM"); JSONObject o = a.optJSONObject(0); return o == null || !o.has("isdir") || o.has("code") && o.optInt("code") != 0 ? null : o; // a missing file comes back as a bare name with a code
    }
    public void get(String k, File to) throws IOException { OutputStream o = new FileOutputStream(to); try { s.download(root + "/" + k, o, pr); } finally { o.close(); } }
    public String md5(String k, File tmp) throws IOException { return s.md5(root + "/" + k); }
    public Pair.Meta put(String k, final File from, long mtime, boolean over) throws IOException { String p = root + "/" + k; int c = p.lastIndexOf('/'); Syno.Source src = new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(from); } }; if (!s.upload(p.substring(0, c), p.substring(c + 1), from.length(), mtime, over, src, pr)) return null; return stat(k); }
    public void aside(String k) throws IOException {
        int c = k.lastIndexOf('/'); String dir = c < 0 ? "" : "/" + k.substring(0, c), name = k.substring(c + 1), box = root + "/" + SAFE + "/" + day + dir; if (made.add(box)) mkdir(s, box);
        if (info(box + "/" + name) != null) { int n = 1; while (info(box + "/" + n) != null) n++; box = box + "/" + n; mkdir(s, box); }
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("path", "[" + q(root + "/" + k) + "]"); p.put("dest_folder_path", q(box)); p.put("overwrite", "false"); p.put("remove_src", "true"); job("SYNO.FileStation.CopyMove", 3, p);
        if (info(box + "/" + name) == null) throw new IOException("STORAGE"); // nothing goes on until the old version is really safe
    }
    static void mkdir(Syno s, String path) throws IOException { int c = path.lastIndexOf('/'); Map<String, String> p = new LinkedHashMap<String, String>(); p.put("folder_path", "[" + q(path.substring(0, c)) + "]"); p.put("name", "[" + q(path.substring(c + 1)) + "]"); p.put("force_parent", "true"); s.call("SYNO.FileStation.CreateFolder", 2, "create", p); }
    void job(String api, int ver, Map<String, String> p) throws IOException {
        String id = s.call(api, ver, "start", p).optString("taskid"); Map<String, String> q = new LinkedHashMap<String, String>(); q.put("taskid", q(id));
        for (int i = 0; ; i++) { pr.at(0); try { Thread.sleep(Math.min(1500, 60 + i * 60)); } catch (InterruptedException e) { throw new Syno.Halt(); } JSONObject r = s.call(api, ver, "status", q); JSONObject e = r.optJSONObject("error"); if (e != null) throw new Syno.ApiError(e.optInt("code", 100), api); if (r.optBoolean("finished")) return; if (i > 1200) throw new IOException("STORAGE"); }
    }
    /** What was put aside more than a month ago goes. */
    void tidy(String before) { try { for (Mirror.Item i : listing(s, root + "/" + SAFE)) if (i.dir && i.name.matches("\\d{4}-\\d\\d-\\d\\d") && i.name.compareTo(before) < 0) { Map<String, String> p = new LinkedHashMap<String, String>(); p.put("path", "[" + q(root + "/" + SAFE + "/" + i.name) + "]"); p.put("recursive", "true"); job("SYNO.FileStation.Delete", 2, p); } } catch (IOException e) { /* no such folder yet, or next time */ } }

    static List<Mirror.Item> listing(Syno s, String path) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); boolean top = path.length() == 0; p.put("additional", "[\"size\",\"time\"]"); if (!top) { p.put("folder_path", JSONObject.quote(path).replace("\\/", "/")); p.put("limit", "0"); }
        JSONArray a = s.call("SYNO.FileStation.List", 2, top ? "list_share" : "list", p).optJSONArray(top ? "shares" : "files"); List<Mirror.Item> l = new ArrayList<Mirror.Item>();
        if (a == null) throw new IOException("NOT_DSM"); // an odd answer must not look like an empty folder
        for (int i = 0; i < a.length(); i++) l.add(item(a.optJSONObject(i))); return l;
    }
    static Mirror.Item item(JSONObject o) { JSONObject z = o.optJSONObject("additional"), t = z == null ? null : z.optJSONObject("time"); Mirror.Item x = new Mirror.Item(); x.name = o.optString("name"); x.dir = o.optBoolean("isdir"); x.size = z == null ? 0 : z.optLong("size"); x.mtime = t == null ? 0 : t.optLong("mtime"); return x; }
}
