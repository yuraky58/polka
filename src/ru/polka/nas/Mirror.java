// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import org.json.*;

/** One-way copy of a NAS folder to the phone. Only what changed is fetched; what is gone on the NAS goes here too, but only after its folder was read without errors. */
final class Mirror {
    static final class Item { String name; boolean dir; long size, mtime; }
    interface Remote { List<Item> list(String path) throws IOException; void get(String path, File to) throws IOException; }
    interface Watch { void at(Report r, String name) throws IOException; }
    static final class Report { int files, got, gone, failed; long bytes, fetched; }

    private final Remote remote; private final File root, index; private final Watch watch; private final Report r = new Report(); private JSONObject seen;
    private Mirror(Remote remote, File root, Watch watch) { this.remote = remote; this.root = root; this.watch = watch; index = new File(root.getPath() + ".json"); }

    static Report run(Remote remote, String path, File root, Watch w) throws IOException {
        Mirror m = new Mirror(remote, root, w); m.load(); root.mkdirs();
        try { m.folder(path, root, ""); } finally { m.save(); }
        return m.r;
    }
    private void folder(String path, File dir, String rel) throws IOException {
        List<Item> l;
        try { l = remote.list(path); } catch (Syno.ApiError e) { if (rel.length() == 0 || e.code < 400 && e.code != 105) throw e; r.failed++; return; } // a closed folder must not stop the rest; what was copied from it before stays
        Set<String> keep = new HashSet<String>();
        if (!dir.isDirectory()) { dir.delete(); if (!dir.mkdirs()) { if (rel.length() == 0) throw new IOException("STORAGE"); r.failed++; return; } }
        for (Item i : l) {
            if (i.name.length() == 0 || i.name.equals(".") || i.name.equals("..") || i.name.indexOf('/') >= 0 || i.name.indexOf('\0') >= 0 || i.name.startsWith("@eaDir") || i.name.equals("#recycle")) continue;
            File f = new File(dir, i.name); String key = rel + "/" + i.name; keep.add(i.name);
            if (i.dir) { folder(path + "/" + i.name, f, key); continue; }
            r.files++; r.bytes += i.size; String mark = i.size + ":" + i.mtime;
            if (f.isFile() && f.length() == i.size && mark.equals(seen.optString(key))) continue;
            watch.at(r, i.name);
            if (root.getUsableSpace() < i.size + 300000000L) throw new IOException("STORAGE");
            File t = new File(root.getPath() + ".part");
            try {
                remote.get(path + "/" + i.name, t);
                if (f.isDirectory()) wipe(f); else f.delete();
                if (!t.renameTo(f)) { r.failed++; continue; } // a name this phone cannot store
                f.setLastModified(i.mtime * 1000); seen.put(key, mark); r.got++; r.fetched += i.size;
                if (r.got % 20 == 0) save();
            } catch (Syno.ApiError e) { if (e.code < 400 && e.code != 105) throw e; r.failed++; } // one unreadable file must not stop the rest
            catch (JSONException e) { throw new IOException(e); }
            finally { t.delete(); }
        }
        File[] have = dir.listFiles();
        if (have != null) for (File f : have) if (!keep.contains(f.getName())) { r.gone++; wipe(f); forget(rel + "/" + f.getName()); }
    }
    private void forget(String key) { List<String> d = new ArrayList<String>(); for (Iterator<String> i = seen.keys(); i.hasNext(); ) { String k = i.next(); if (k.equals(key) || k.startsWith(key + "/")) d.add(k); } for (String k : d) seen.remove(k); }
    interface Stop { boolean now(); }
    /** Moves a copy with its index to another disk or folder: first all of it is written beside the new place, then it takes the name, then the old one goes. Returns whether it has moved. */
    static boolean shift(File from, File to, Stop stop) throws IOException {
        File t = new File(to.getPath() + ".mig"), i = new File(from.getPath() + ".json"), j = new File(to.getPath() + ".json"); wipe(t); if (to.exists()) return false;
        if (to.getParentFile().getUsableSpace() < weigh(from) + 300000000L) return false;
        try { clone(from, t, stop); if (i.isFile()) clone(i, j, stop); if (!t.renameTo(to)) throw new IOException("STORAGE"); } catch (IOException e) { wipe(t); j.delete(); if (e instanceof Syno.Halt) throw e; return false; }
        wipe(from); i.delete(); return true;
    }
    private static long weigh(File f) { File[] l = f.listFiles(); if (l == null) return f.length(); long n = 0; for (File x : l) n += weigh(x); return n; }
    private static void clone(File a, File b, Stop stop) throws IOException {
        if (stop.now()) throw new Syno.Halt();
        if (a.isDirectory()) { File[] l = a.listFiles(); if (l == null || !b.mkdirs()) throw new IOException("STORAGE"); for (File x : l) clone(x, new File(b, x.getName()), stop); return; }
        InputStream in = new FileInputStream(a); try { OutputStream o = new FileOutputStream(b); try { byte[] x = new byte[262144]; int n; while ((n = in.read(x)) > 0) { if (stop.now()) throw new Syno.Halt(); o.write(x, 0, n); } } finally { o.close(); } } finally { in.close(); }
        if (b.length() != a.length()) throw new IOException("STORAGE"); b.setLastModified(a.lastModified());
    }
    static void wipe(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) wipe(x); f.delete(); }
    private void load() {
        seen = new JSONObject(); if (!index.isFile()) return;
        try { InputStream i = new FileInputStream(index); try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); seen = new JSONObject(new String(o.toByteArray(), "UTF-8")); } finally { i.close(); } }
        catch (Exception e) { seen = new JSONObject(); } // a damaged index only means that files are fetched again
    }
    private void save() throws IOException {
        File t = new File(index.getPath() + ".new"); OutputStream o = new FileOutputStream(t); try { o.write(seen.toString().getBytes("UTF-8")); } finally { o.close(); } index.delete(); t.renameTo(index);
    }
}
