// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.util.*; import java.net.*; import org.json.*;
/** 7.4: where passwords go, whom the home address belongs to, coming back after a break. args: switch of the test server */
public class LinkTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  static String ctl; static JSONObject get(String q) throws Exception { try (InputStream i = new URL(ctl + q).openStream()) { return new JSONObject(new String(i.readAllBytes(), "UTF-8")); } }
  static String fp(String u) throws Exception { try { new Syno(u, "u", "p&ss=\u0451", null, null).login(""); } catch (Syno.CertError e) { return e.fp; } return null; }
  static Map<String,String> dir() { Map<String,String> m = new HashMap<>(); m.put("folder_path", "\"/backup\""); return m; }
  static Syno nas(String base, String pin, String home) throws IOException { Syno s = new Syno(base, "u", "p&ss=\u0451", null, pin); s.home(home, null); return s; }
  public static void main(String[] v) throws Exception {
    ctl = v[0]; String tls = "https://127.0.0.1:5901", plain = "http://127.0.0.1:5900", f = fp(tls); Syno s = nas(tls, f, plain); get("/logins");
    s.checkHome(); ok(s.atHome(), "home over http"); s.login(""); JSONArray l = get("/logins").getJSONArray("at"); ok(l.length() == 1 && l.getInt(0) == 5901, "the password goes over https even at home: " + l);
    get("/expire"); ok(s.call("SYNO.FileStation.List", 2, "list", dir()).has("files") && s.atHome(), "a dead session is renewed"); l = get("/logins").getJSONArray("at"); ok(l.length() == 1 && l.getInt(0) == 5901, "and again over https: " + l);
    s.callSafe("SYNO.FileStation.List", 2, "list", dir()); ok(s.atHome() && s.proved(), "the certificate has proved the home address");
    get("/expire"); int c[] = { 0 }; Thread[] t = new Thread[4]; for (int i = 0; i < 4; i++) { t[i] = new Thread(() -> { try { if (s.call("SYNO.FileStation.List", 2, "list", dir()).has("files")) synchronized (c) { c[0]++; } } catch (IOException e) { } }); t[i].start(); } for (Thread x : t) x.join(); l = get("/logins").getJSONArray("at"); ok(c[0] == 4 && l.length() == 1, "four requests at once, one sign-in " + l);
    // the same numbers in a strange network: a DSM is there, but no certificate of ours behind it
    Syno z = nas("https://localhost:5904", null, "http://127.0.0.1:5900"); z.demand(true); get("/logins"); boolean no = false; try { z.checkHome(); } catch (IOException e) { no = true; } ok(no && !z.atHome(), "without the proof a once proved home is not used"); z.demand(false); z.fresh(); z.checkHome(); ok(z.atHome() && !z.proved(), "one that never had it works as before");
    try { z.login(""); } catch (IOException e) { } l = get("/logins").getJSONArray("at"); boolean open = false; for (int i = 0; i < l.length(); i++) open |= l.getInt(i) == 5900; ok(!open, "but the password is never sent there " + l);
    Syno h = new Syno(plain, "u", "p&ss=\u0451", null, null); h.login(""); ok(get("/logins").getJSONArray("at").getInt(0) == 5900, "a NAS added by plain http, with a warning, still signs in");
    s.login(""); ok(s.alive(), "alive"); get("/down"); long a = System.currentTimeMillis(); String err = ""; try { s.call("SYNO.FileStation.List", 2, "list", dir()); } catch (IOException e) { err = Errors.of(e); } ok(err.equals("busy") && !s.alive() && System.currentTimeMillis() - a < 3000, "a NAS that is starting: " + err); get("/up"); ok(s.alive() && s.call("SYNO.FileStation.List", 2, "list", dir()).has("files"), "and it is back"); ok(s.atHome(), "at home again");
    ok(!nas("https://127.0.0.1:1", null, "http://127.0.0.1:2").alive(), "nothing answers");
  }
}
