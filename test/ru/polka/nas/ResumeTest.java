// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.util.*; import java.net.*; import org.json.*;
/** Uploads in pieces, downloads that go on, the speed limit. args: base of the NAS, base of the test switch */
public class ResumeTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  static String ctl; static JSONObject set(String q) throws Exception { try (InputStream i = new URL(ctl + "/slice?" + q).openStream()) { return new JSONObject(new String(i.readAllBytes(), "UTF-8")); } }
  static byte[] get(Syno s, String p) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); s.download(p, o, d -> {}); return o.toByteArray(); }
  static boolean clean(Syno s) throws IOException { for (Mirror.Item i : NasSide.listing(s, "/backup")) if (i.name.startsWith("polka-")) return false; return true; }
  public static void main(String[] v) throws Exception {
    ctl = v[1]; Syno s = new Syno(v[0], "u", "p&ss=\u0451", null, null); s.login(""); Syno.Progress np = d -> {}; byte[] b = new byte[1000003]; new Random(7).nextBytes(b); int[] opened = { 0 }; Syno.Source src = () -> { opened[0]++; return new ByteArrayInputStream(b); };
    Slices.PIECE = 100000; String f = "/backup", t = "\u0424\u0438\u043b\u044c\u043c \"1\".mkv", p = f + "/big.mkv";
    set("mode=new"); ok(Slices.can(s, "a", f) && clean(s), "this NAS takes pieces, the trial leaves nothing behind"); set("mode=old"); ok(!Slices.can(s, "b", f) && clean(s), "an old one does not, and that is noticed on a tiny file"); set("mode=new");
    Slices.At a = new Slices.At(); long[] last = { 0 }; ok(Slices.send(s, a, f, "big.mkv", b.length, 1700000000000L, false, src, d -> last[0] = d) && Arrays.equals(get(s, p), b) && last[0] == b.length && clean(s), "sent in pieces, byte for byte");
    ok(!Slices.send(s, a, f, "big.mkv", b.length, 0, false, src, np), "a taken name is skipped"); ok(Slices.send(s, a, f, "big.mkv", b.length, 0, true, src, np) && Arrays.equals(get(s, p), b) && clean(s), "or replaced");
    int n = set("cut=5").getInt("n"); a = new Slices.At(); String err = ""; try { Slices.send(s, a, f, "cut.mkv", b.length, 0, true, src, np); } catch (IOException e) { err = Errors.of(e); } ok(err.equals("net") && a.off == 400000 && a.tmp != null, "the line breaks at the fifth piece: " + err + " " + a.off);
    Slices.At c = new Slices.At(); c.tmp = a.tmp; c.part = a.part; c.off = a.off; s.logout(); set("got=0"); long[] first = { -1 }; ok(Slices.send(s, c, f, "cut.mkv", b.length, 0, true, src, d -> { if (first[0] < 0) first[0] = d; }) && Arrays.equals(get(s, f + "/cut.mkv"), b) && first[0] == 400000 && set("x=1").getInt("got") == b.length - 400000, "after a restart and a new sign-in only the rest is sent");
    set("mute=4"); a = new Slices.At(); err = ""; try { Slices.send(s, a, f, "mute.mkv", b.length, 0, true, src, np); } catch (IOException e) { err = Errors.of(e); } boolean unfit = false; try { Slices.send(s, a, f, "mute.mkv", b.length, 0, true, src, np); } catch (Slices.Unfit e) { unfit = true; } ok(err.equals("net") && unfit && clean(s) && Slices.size(s, f + "/mute.mkv") < 0, "a piece that arrived twice is found out, nothing wrong is left on the NAS");
    a = new Slices.At(); a.tmp = "/volume1/@tmp/gone"; a.part = "polka-1.part"; a.off = 300000; unfit = false; try { Slices.send(s, a, f, "g.mkv", b.length, 0, true, src, np); } catch (Slices.Unfit e) { unfit = true; } ok(unfit && a.off == 0, "the NAS has cleared the pieces: from the start");
    for (int d : new int[] { -5, 5 }) { boolean bad = false; try { Slices.send(s, new Slices.At(), f, "s.mkv", b.length + d, 0, true, src, np); } catch (Syno.SizeError e) { bad = true; } ok(bad && Slices.size(s, f + "/s.mkv") < 0, "a wrong size is noticed " + d); }
    set("taken=2"); opened[0] = 0; ok(s.upload(f, "two.jpg", b.length, 0, false, src, np) && Arrays.equals(get(s, f + "/two.jpg"), b) && opened[0] == 3, "refused for a name that nobody has: sent again from the start"); set("taken=1"); ok(!s.upload(f, "two.jpg", b.length, 0, false, src, np), "and a name that is really taken is skipped"); set("taken=9"); err = ""; try { s.upload(f, "three.jpg", b.length, 0, false, src, np); } catch (IOException e) { err = Errors.of(e); } set("taken=0"); ok(err.equals("dsm:414"), "but not for ever: " + err);
    // downloads
    final File x = File.createTempFile("polka", "r"); final String[] st = { null }; Syno.Target to = new Syno.Target() { public long have() { return x.length(); } public OutputStream open(boolean on) throws IOException { return new FileOutputStream(x, on); } public String stamp() { return st[0]; } public void stamp(String q) { st[0] = q; } };
    try { s.resume("SYNO.FileStation.Download", 2, Syno.fileParams(p), to, b.length, d -> { if (d > 500000) throw new Syno.Halt(); }); ok(false, ""); } catch (Syno.Halt e) { ok(x.length() > 400000 && x.length() < b.length, "download stopped half way " + x.length()); }
    long had = x.length(); first[0] = -1; s.resume("SYNO.FileStation.Download", 2, Syno.fileParams(p), to, b.length, d -> { if (first[0] < 0) first[0] = d; }); byte[] g = java.nio.file.Files.readAllBytes(x.toPath()); ok(first[0] == had && Arrays.equals(g, b), "and goes on from there");
    s.resume("SYNO.FileStation.Download", 2, Syno.fileParams(p), to, b.length, np); ok(x.length() == b.length, "a complete one is not fetched again");
    byte[] nw = "0123456789".getBytes(); s.upload(f, "big.mkv", 10, 0, true, () -> new ByteArrayInputStream(nw), np); s.resume("SYNO.FileStation.Download", 2, Syno.fileParams(p), to, b.length, np); ok(Arrays.equals(java.nio.file.Files.readAllBytes(x.toPath()), nw), "the file on the NAS has changed: from the start");
    s.resume("SYNO.Foto.Download", 1, Syno.photoParams("5", "k"), to, 10, np); ok(x.length() == 10 || x.length() == 8, "photos too");
    // speed
    long w = 0; for (int i = 0; i < 20; i++) w = Throttle.book(65536, 1000, 1 << 20); ok(w >= 950 && w <= 1050, "20 pieces at 1 MB/s take a second and a quarter less a quarter: " + w); ok(Throttle.book(65536, 60000, 1 << 20) == 0, "after a rest no debt");
    Throttle.perSecond = 1 << 20; Throttle.awayOnly = true; ok(!Throttle.on(true) && Throttle.on(false), "at home without a limit"); Throttle.awayOnly = false; ok(Throttle.on(true), "or everywhere"); Throttle.perSecond = 0; ok(!Throttle.on(false), "off");
  }
}
