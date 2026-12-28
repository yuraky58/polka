// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.util.*; import org.json.*;
/** DSM behind a proxy on another port. args: port of a stranger with https, port of the proxy, port of a proxy without a NAS behind it, port of DSM itself, a dead port */
public class WhereTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  public static void main(String[] v) throws Exception {
    int odd = Integer.parseInt(v[0]), proxy = Integer.parseInt(v[1]), empty = Integer.parseInt(v[2]), dsm = Integer.parseInt(v[3]), dead = Integer.parseInt(v[4]);
    JSONObject w = Where.find("nas.polka.test", odd, proxy); ok(w.optString("url").equals("https://nas.polka.test:" + proxy) && w.getString("st").equals("self"), "a stranger on 5001, DSM behind the proxy: " + w);
    w = Where.find("nas.polka.test", dead, proxy); ok(w.optString("url").endsWith(":" + proxy), "nothing on 5001: " + w); w = Where.find("nas.polka.test", dsm, proxy); ok(w.optString("url").endsWith(":" + dsm), "both answer, its own port wins: " + w);
    w = Where.find("nas.polka.test", odd, empty); ok(!w.has("url") && w.getJSONObject("seen").getString("" + odd).equals("notdsm:404") && w.getJSONObject("seen").getString("" + empty).equals("busy"), "told why: " + w); w = Where.find("no-such-name.invalid", 5001, 443); ok(w.getJSONObject("seen").getString("443").equals("host"), "unknown name: " + w);
    String u = "https://nas.polka.test:" + proxy, pin = null; try { new Syno(u, "u", "p&ss=\u0451", null, null).login(""); } catch (Syno.CertError e) { pin = e.fp; } Syno s = new Syno(u, "u", "p&ss=\u0451", null, pin); s.login(""); Map<String,String> m = new HashMap<>(); m.put("folder_path", "\"/backup\""); ok(s.call("SYNO.FileStation.List", 2, "list", m).has("files"), "signed in and listed through the proxy");
    byte[] b = new byte[3000000]; Arrays.fill(b, (byte) 'a'); new Random(1).nextBytes(b); s.upload("/backup", "px.txt", b.length, 0, true, () -> new ByteArrayInputStream(b), d -> { }); ByteArrayOutputStream o = new ByteArrayOutputStream(); s.download("/backup/px.txt", o, d -> { }); ok(Arrays.equals(b, o.toByteArray()), "a file there and back");
    java.net.HttpURLConnection c = s.open("SYNO.FileStation.Download", 2, "download", Syno.fileParams("/backup/px.txt"), "bytes=1000-1999"); ok(c.getResponseCode() == 206 && c.getInputStream().readAllBytes().length == 1000, "a part of a file, as films are read");
  }
}
