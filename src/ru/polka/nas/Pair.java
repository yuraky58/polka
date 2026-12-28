// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import org.json.*;

/** Keeps a phone folder and a NAS folder alike. mode "up" only sends, "both" goes both ways. What is about to be lost is put aside first, and a suspicious number of removals stops everything. Pure Java. */
final class Pair {
    static final class Meta { final long size, mtime; Meta(long s, long m) { size = s; mtime = m; } boolean is(Meta o) { return o != null && size == o.size && mtime == o.mtime; } }
    interface Side {
        /** Every file below the root by its relative path. A folder that cannot be read must throw: a missing file would look like a removed one. */
        Map<String, Meta> list() throws IOException;
        Meta stat(String path) throws IOException;
        void get(String path, File to) throws IOException;
        Meta put(String path, File from, long mtime, boolean over) throws IOException;
        /** MD5 made on that side. */
        String md5(String path, File tmp) throws IOException;
        /** Puts the file into the safety folder of its side. */
        void aside(String path) throws IOException;
    }
    interface Watch { void at(Report r, String name) throws IOException; }
    static final class Report { int up, down, gonePhone, goneNas, clash, failed, same; String why = ""; }
    static final class Many extends IOException { final int n; Many(int n) { super("MANY " + n); this.n = n; } }

    private final Side phone, nas; private final File index, tmp; private final boolean both, sure; private final Watch w; private final String stamp; private JSONObject seen; private final Report r = new Report();
    private Pair(Side phone, Side nas, File index, boolean both, boolean sure, String stamp, Watch w) { this.phone = phone; this.nas = nas; this.index = index; this.both = both; this.sure = sure; this.stamp = stamp; this.w = w; tmp = new File(index.getPath() + ".part"); }
    static Report run(Side phone, Side nas, File index, boolean both, boolean sure, String stamp, Watch w) throws IOException { Pair p = new Pair(phone, nas, index, both, sure, stamp, w); p.load(); try { p.go(); } finally { p.save(); p.tmp.delete(); } return p.r; }

    static boolean skip(String path) { for (String s : path.split("/")) if (s.length() == 0 || s.startsWith(".") || s.startsWith("@") || s.equals("#recycle") || s.equals("#snapshot") || s.endsWith(".polka-part")) return true; return false; }
    private void go() throws IOException {
        Map<String, Meta> P = clean(phone.list()), N = clean(nas.list()); Set<String> all = new TreeSet<String>(P.keySet()); if (both) all.addAll(N.keySet()); for (Iterator<String> i = seen.keys(); i.hasNext(); ) all.add(i.next());
        List<String> offPhone = new ArrayList<String>(), offNas = new ArrayList<String>(); int known = seen.length();
        for (String k : all) { Meta p = P.get(k), n = N.get(k); if (p != null && n != null || !both) continue; Meta[] s = mark(k); if (s == null) continue; if (p != null && p.is(s[0])) offPhone.add(k); else if (n != null && n.is(s[1])) offNas.add(k); }
        int gone = offPhone.size() + offNas.size(); if (!sure && gone > 0 && (gone > 10 && gone * 10 > known * 3 || known > 3 && (P.isEmpty() || N.isEmpty()))) throw new Many(gone);
        Set<String> low = new HashSet<String>(); for (String k : N.keySet()) low.add(k.toLowerCase(Locale.ROOT)); for (String k : P.keySet()) low.add(k.toLowerCase(Locale.ROOT));
        Set<String> off = new HashSet<String>(offPhone); off.addAll(offNas); int saved = 0;
        for (String k : all) { if (off.contains(k)) continue; w.at(r, k); Meta p = P.get(k), n = N.get(k); Meta[] s = mark(k);
            try {
                if (p == null && n == null) { if (both) seen.remove(k); continue; }
                if (!both) { if (p == null) continue; // removed on the phone: the copy stays on the NAS
                    if (s != null && p.is(s[0])) continue; if (n == null) up(k, k, p, null, false); else if (s != null && n.is(s[1])) up(k, k, p, n, true); else if (same(k, p, n)) mark(k, p, n); else up(k, free(k, low), p, null, false); }
                else if (n == null) up(k, k, p, null, false);
                else if (p == null) down(k, k, n, null);
                else if (s == null) { if (same(k, p, n)) mark(k, p, n); else clash(k, p, n, low); }
                else { boolean pc = !p.is(s[0]), nc = !n.is(s[1]); if (!pc && !nc) { r.same++; continue; } if (pc && nc) { if (same(k, p, n)) mark(k, p, n); else clash(k, p, n, low); } else if (pc) { if (p.size == n.size && same(k, p, n)) mark(k, p, n); else up(k, k, p, n, true); } else { if (p.size == n.size && same(k, p, n)) mark(k, p, n); else down(k, k, n, p); } }
                if (++saved % 20 == 0) save();
            } catch (IOException e) { one(e, k); } }
        for (String k : offPhone) { w.at(r, k); try { if (!P.get(k).is(phone.stat(k)) || nas.stat(k) != null) continue; phone.aside(k); seen.remove(k); r.gonePhone++; } catch (IOException e) { one(e, k); } }
        for (String k : offNas) { w.at(r, k); try { if (!N.get(k).is(nas.stat(k)) || phone.stat(k) != null) continue; nas.aside(k); seen.remove(k); r.goneNas++; } catch (IOException e) { one(e, k); } }
    }
    /** One file must not stop the rest; the network, the account and a full disk must. */
    private void one(IOException e, String k) throws IOException { if (e instanceof Syno.Halt || e instanceof Syno.ApiError && (((Syno.ApiError) e).code < 400 && ((Syno.ApiError) e).code != 105 || ((Syno.ApiError) e).api.equals("SYNO.API.Auth") || ((Syno.ApiError) e).code == 415 || ((Syno.ApiError) e).code == 416)) throw e; if (!(e instanceof Syno.ApiError) && !(e instanceof FileNotFoundException) && !"NAME".equals(e.getMessage())) throw e; r.failed++; if (r.why.length() == 0) r.why = k; }
    private static Map<String, Meta> clean(Map<String, Meta> m) { for (Iterator<String> i = m.keySet().iterator(); i.hasNext(); ) if (skip(i.next())) i.remove(); return m; }
    /** was: what stood there when the folders were read; if it has changed since, the next run decides anew. */
    private void up(String from, String to, Meta p, Meta was, boolean over) throws IOException {
        phone.get(from, tmp); if (!p.is(phone.stat(from))) return; Meta now = nas.stat(to); if (over ? !was.is(now) : now != null) return;
        if (over && both) nas.aside(to); Meta n = nas.put(to, tmp, p.mtime, over); r.up++; if (n == null) throw new FileNotFoundException(); mark(from, p, n);
    }
    private void down(String from, String to, Meta n, Meta was) throws IOException {
        nas.get(from, tmp); if (!n.is(nas.stat(from))) return; Meta now = phone.stat(to); if (was != null ? !was.is(now) : now != null) return;
        if (was != null) phone.aside(to); Meta p = phone.put(to, tmp, n.mtime, false); r.down++; if (p == null) throw new FileNotFoundException(); mark(from, p, n);
    }
    /** Changed on both sides: the one of the NAS keeps the name, the one of the phone goes beside it, on both sides. */
    private void clash(String k, Meta p, Meta n, Set<String> low) throws IOException {
        String mine = free(other(k), low); phone.get(k, tmp); if (!p.is(phone.stat(k))) return; Meta a = nas.put(mine, tmp, p.mtime, false), b = phone.put(mine, tmp, p.mtime, false); if (a == null || b == null) throw new FileNotFoundException(); mark(mine, b, a); r.clash++; r.up++;
        down(k, k, n, p);
    }
    private String other(String k) { int s = k.lastIndexOf('/'), d = k.lastIndexOf('.'); if (d <= s + 1) d = k.length(); return Say.t("{0} (с телефона {1}){2}", k.substring(0, d), stamp, k.substring(d)); }
    private static String free(String k, Set<String> low) { int s = k.lastIndexOf('/'), d = k.lastIndexOf('.'); if (d <= s + 1) d = k.length(); String x = k; for (int i = 2; low.contains(x.toLowerCase(Locale.ROOT)); i++) x = k.substring(0, d) + " (" + i + ")" + k.substring(d); low.add(x.toLowerCase(Locale.ROOT)); return x; }
    private boolean same(String k, Meta p, Meta n) throws IOException { if (p.size != n.size) return false; String a = phone.md5(k, tmp), b = nas.md5(k, tmp); return a != null && a.equalsIgnoreCase(b); }
    static String md5(final File f) throws IOException { return String.valueOf(Twin.md5(new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(f); } }, f.length(), new Syno.Progress() { public void at(long d) { } })); }

    private Meta[] mark(String k) { JSONArray a = seen.optJSONArray(k); return a == null ? null : new Meta[] { new Meta(a.optLong(0), a.optLong(1)), new Meta(a.optLong(2), a.optLong(3)) }; }
    private void mark(String k, Meta p, Meta n) { try { seen.put(k, new JSONArray().put(p.size).put(p.mtime).put(n.size).put(n.mtime)); } catch (JSONException e) { throw new RuntimeException(e); } }
    /** A lost index is not a disaster: equal files are recognised, different ones are both kept. A damaged one is treated as lost. */
    private void load() { seen = new JSONObject(); if (!index.isFile()) return; try { InputStream i = new FileInputStream(index); try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); seen = new JSONObject(new String(o.toByteArray(), "UTF-8")); } finally { i.close(); } } catch (Exception e) { seen = new JSONObject(); } }
    private void save() throws IOException { index.getParentFile().mkdirs(); File t = new File(index.getPath() + ".new"); OutputStream o = new FileOutputStream(t); try { o.write(seen.toString().getBytes("UTF-8")); } finally { o.close(); } if (!t.renameTo(index)) { index.delete(); if (!t.renameTo(index)) throw new IOException("STORAGE"); } }
}
