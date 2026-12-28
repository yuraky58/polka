// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.util.*; import org.json.*;
/** args: address of a 4.6, address of a 5.2, address of something else, its number of the pair */
public class QbitTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  static String err(Qbit q) { try { q.version(); return "none"; } catch (Exception e) { return Errors.of(e); } }
  public static void main(String[] v) throws Exception { for (int i = 0; i < 2; i++) { String n = i == 0 ? "4.6: " : "5.2: ", a = "", b = ""; for (int k = 0; k < 40; k++) { a += "a"; b += "b"; }
      Qbit q = new Qbit(v[i], "admin", "p&ss=\u0451", null); ok(q.version().startsWith("2."), n + "signed in, " + q.version()); JSONArray l = q.list(); ok(l.length() == 2 && l.getJSONObject(0).getString("name").startsWith("Ubuntu") && !l.toString().contains("passkey"), n + "list without what the page does not need");
      q.act("stop", a, false); ok(q.list().getJSONObject(0).getString("state").matches("(paused|stopped)DL"), n + "paused"); q.act("start", a, false); ok(q.list().getJSONObject(0).getString("state").equals("downloading"), n + "goes on"); q.act("delete", b, false); ok(q.list().length() == 1, n + "removed from the list");
      q.add("magnet:?xt=urn:btih:abc&dn=x y", null, null, "/downloads/\u041a\u0438\u043d\u043e"); q.add(null, "a\"b.torrent", "d8:announce3:abce".getBytes(), ""); String e = ""; try { q.add("http://x/twice", null, null, ""); } catch (Exception x) { e = Errors.of(x); } ok(e.equals("qb:have"), n + "the same again: " + e); e = ""; try { q.add(null, "x.torrent", "zzz".getBytes(), ""); } catch (Exception x) { e = Errors.of(x); } ok(e.equals("qb:bad"), n + "not a torrent: " + e);
      java.lang.reflect.Field f = Qbit.class.getDeclaredField("cookie"); f.setAccessible(true); f.set(q, "SID=old"); ok(q.list().length() == 1, n + "a dead session is renewed"); Qbit w = new Qbit(v[i], "admin", "no", null); ok(err(w).equals("qb:auth"), n + "wrong password"); err(w); err(w); ok(err(w).equals("qb:ban"), n + "banned"); }
    String o = err(new Qbit(v[2], "admin", "x", null)); ok(o.equals("qb:none") || o.startsWith("notdsm"), "not qBittorrent: " + o); ok(err(new Qbit("http://127.0.0.1:5998", "a", "b", null)).equals("refused"), "nobody there"); boolean bad = false; try { new Qbit(v[0], "a", "b", null).act("stop", "all", false); } catch (Exception e) { bad = true; } ok(bad, "only one torrent at a time"); }
}
