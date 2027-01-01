// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import org.json.*;

/** The console of Proxmox. args: port, fingerprint. */
public class PveTtyTest {
    static final StringBuffer got = new StringBuffer(); static volatile String end; static int bad; static void ck(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) bad++; }
    static boolean see(String w, int ms) throws Exception { for (int i = 0; i < ms / 20; i++) { if (got.indexOf(w) >= 0) return true; Thread.sleep(20); } return false; }
    static Ssh.Out out() { return new Ssh.Out() { public void text(String t) { got.append(t); } public void closed(String why) { end = why; } }; }
    public static void main(String[] a) throws Exception {
        String url = "pve://127.0.0.1:" + a[0], fp = ""; try { new Pve(url, "root@pam", "pw", null).login(""); } catch (Exception e) { fp = Errors.of(e).substring(5); } JSONObject at = new JSONObject().put("node", "pve").put("id", "101");
        Pve s = new Pve(url, "root@pam", "pw", fp); PveTty t = s.console(at, 100, 30, out()); t.write("stty size; echo \u043f\u0440\u0438\u0432\u0435\u0442-$((40+2))\r"); ck(see("30 100", 4000) && see("\u043f\u0440\u0438\u0432\u0435\u0442-42", 4000), "a shell answers, of the right size: " + got.toString().replaceAll("\\s+", " "));
        t.size(70, 20); got.setLength(0); t.write("stty size\r"); ck(see("20 70", 4000), "another size"); got.setLength(0); StringBuilder b = new StringBuilder(); for (int i = 0; i < 9000; i++) b.append("\u0436\u20ac"); t.write("stty -echo -icanon; head -c 45000 | sha1sum\r"); Thread.sleep(300); got.setLength(0); t.write(b.toString()); byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest(b.toString().getBytes("UTF-8")); StringBuilder x = new StringBuilder(); for (byte q : h) x.append(String.format("%02x", q)); ck(see(x.toString(), 6000), "a long text arrives whole");
        t.write("stty sane\r"); got.setLength(0); t.write("python3 -c \"print(chr(0x416)*30000)\"\r"); Thread.sleep(1500); ck(got.indexOf("\ufffd") < 0 && got.toString().replaceAll("[^\u0416]", "").length() == 30000, "letters cut in two are put together: " + got.toString().replaceAll("[^\u0416]", "").length()); t.write("exit\r"); for (int i = 0; i < 200 && end == null; i++) Thread.sleep(20); ck("".equals(end), "the end of a session is no failure: " + end);
        end = null; t = s.console(at, 80, 24, out()); t.close(); Thread.sleep(300); ck("".equals(end), "closed by us: no word of a failure");
        try { s.console(new JSONObject().put("node", "pve").put("id", "666"), 80, 24, out()); ck(false, "a wrong ticket"); } catch (Exception e) { ck(Errors.of(e).equals("pve:console"), "a console that refuses the ticket: " + Errors.of(e)); }
        try { s.console(new JSONObject().put("node", "pve").put("id", "1/2"), 80, 24, out()); ck(false, "no such id"); } catch (Exception e) { ck(Errors.of(e).equals("dsm:418"), "no such number"); }
        Pve k = new Pve(url, "root@pam!polka", "secret-1", fp); got.setLength(0); t = k.console(at, 80, 24, out()); t.write("echo tok-$((1+1))\r"); ck(see("tok-2", 4000), "a token opens it too"); t.close();
        System.out.println(bad == 0 ? "PASS console to the end" : "FAIL " + bad); System.exit(0);
    }
}
