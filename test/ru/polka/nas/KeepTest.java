// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.nio.file.*; import java.util.*;
/** Copies of files lent by other apps. */
public class KeepTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  static Syno.Source src(final byte[] b, final int bad) { return new Syno.Source() { public InputStream open() { return new InputStream() { int at; public int read() { return -1; } @Override public int read(byte[] t, int o, int n) throws IOException { if (bad >= 0 && at >= bad) throw new IOException("gone"); if (at >= b.length) return -1; int k = Math.min(Math.min(n, 100000), b.length - at); System.arraycopy(b, at, t, o, k); at += k; return k; } }; } }; }
  public static void main(String[] v) throws Exception {
    File d = Files.createTempDirectory("keep").toFile(), box = new File(d, "outbox"); byte[] b = new byte[3000000]; new Random(1).nextBytes(b); final int[] n = { 0 }; Keep.Stop no = new Keep.Stop() { public boolean now() { return false; } }, soon = new Keep.Stop() { public boolean now() { return ++n[0] > 5; } };
    File f = Keep.copy(box, src(b, -1), b.length, no); ok(f != null && Arrays.equals(Files.readAllBytes(f.toPath()), b), "a copy, byte for byte"); ok(Keep.copy(box, src(b, -1), b.length, soon) == null && box.list().length == 1, "not needed any more: nothing is left behind");
    String e = ""; try { Keep.copy(box, src(b, 1000000), b.length, no); } catch (IOException x) { e = x.getMessage(); } ok(e.equals("gone") && box.list().length == 1, "half a file is no copy"); ok(Keep.copy(box, src(b, -1), box.getUsableSpace(), no) == null, "too big for the phone: left as it is"); ok(!Keep.room(Keep.SPARE + 5, 6) && Keep.room(Keep.SPARE + 6, 6) && Keep.room(Keep.SPARE, -1), "two gigabytes stay free");
    File g = Keep.copy(box, src(b, -1), -1, no); Keep.sweep(box, new HashSet<String>(Arrays.asList(g.getName()))); ok(!f.exists() && g.exists(), "what no transfer names goes"); Keep.sweep(new File(d, "none"), new HashSet<String>()); 
    String[] a = { "a.flac", "b.flac", "c.flac" }; long[] s = { 10, 20, -1 }, t = { 1, 2, 3 }; ok(Keep.match(a, s, t, "b.flac", 20, 0) == 1 && Keep.match(a, s, t, "c.flac", 7, 0) == 2, "by name and length"); ok(Keep.match(a, s, t, "b.flac", 21, 2) == -1, "the same name, another file"); ok(Keep.match(a, s, t, "x.flac", 10, 1) == 0 && Keep.match(a, s, t, "x.flac", 10, 9) == -1, "renamed on the way: by length and time");
  } }
