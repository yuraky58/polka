// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.util.*; import java.net.*; import org.json.*;
/** DSM ties a session to the address it was opened from. At home the phone has one, through the outside address it has that of the router. args: switch of the test server */
public class TiedTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + "tied: " + n); }
  static String ctl; static JSONObject get(String q) throws Exception { try (InputStream i = new URL(ctl + "/tied" + q).openStream()) { return new JSONObject(new String(i.readAllBytes(), "UTF-8")); } }
  static Map<String, String> dir() { Map<String, String> m = new HashMap<>(); m.put("folder_path", "\"/backup\""); return m; }
  /** Rounds of four requests at once, as a page asks. Returns the faults. */
  static int page(Syno s, int rounds, boolean mixed) throws Exception { int[] bad = { 0 }; for (int r = 0; r < rounds; r++) { Thread[] t = new Thread[4]; for (int i = 0; i < 4; i++) { int n = i; t[i] = new Thread(() -> { try { if (mixed && n == 0) s.callSafe("SYNO.FileStation.List", 2, "list", dir()); else if (n == 1) s.open("SYNO.FileStation.Download", 2, "download", Syno.fileParams("/backup/log-3.txt")).disconnect(); else s.call("SYNO.FileStation.List", 2, "list", dir()); } catch (IOException e) { synchronized (bad) { bad[0]++; } last = Errors.of(e); } }); t[i].start(); } for (Thread x : t) x.join(); } return bad[0]; }
  static volatile String last = "";
  static Syno nas(String f) throws Exception { Syno s = new Syno("https://localhost:5904", "u", "p&ss=\u0451", null, f); s.home("http://127.0.0.1:5900", null); try { s.checkHome(); } catch (IOException e) { } return s; }
  public static void main(String[] v) throws Exception { ctl = v[0]; String f = null; try { new Syno("https://localhost:5904", "u", "x", null, null).login(""); } catch (Syno.CertError e) { f = e.fp; }
    get("?on=1&notls=0&forget=1"); Syno s = nas(f); int bad = page(s, 5, false); JSONObject o = get(""); ok(bad == 0 && s.atHome() && o.getInt("logins") == 1, "at home, all is well: " + bad + " faults, " + o);
    get("?notls=1&forget=1"); s = nas(f); bad = page(s, 8, false); o = get(""); ok(bad == 0 && o.getInt("logins") <= 2, "https at home does not answer: " + bad + " faults " + last + ", " + o + ", " + s.via()); last = "";
    get("?notls=0&forget=1"); s = nas(f); bad = page(s, 2, false); for (int i = 0; i < 6; i++) { get("?notls=" + (i % 2 == 0 ? 1 : 0)); s.fresh(); try { s.checkHome(); } catch (IOException e) { } bad += page(s, 3, true); } o = get(""); ok(bad == 0, "https at home comes and goes, passwords in between: " + bad + " faults " + last);
    get("?notls=0"); s = nas(f); page(s, 1, false); s.callSafe("SYNO.FileStation.List", 2, "list", dir()); get(""); bad = 0; for (int i = 0; i < 6; i++) { if (i % 2 == 0) s.home("http://127.0.0.1:2", null); else s.home("http://127.0.0.1:5900", null); try { s.checkHome(); } catch (IOException e) { } bad += page(s, 3, false); } o = get(""); ok(bad == 0 && o.getInt("logins") <= 1 && o.getInt("bad") == 0, "home, outside, home again: every address keeps its own session: " + bad + " faults " + last + ", " + o);
    get("?on=0&notls=0"); } }
