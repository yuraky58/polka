// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.util.*; import org.json.*;
/** For the page tests: the real Arr.java behind the page. A line in {url,kind,key,user,pass,jelly,m,p,q,b}, a line out {r} or {e}. */
public class ArrServer {
  public static void main(String[] v) throws Exception { BufferedReader in = new BufferedReader(new InputStreamReader(System.in, "UTF-8")); PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"); Map<String, Arr> l = new HashMap<String, Arr>(); String s;
    while ((s = in.readLine()) != null) { JSONObject o = new JSONObject(s), a = new JSONObject(); try { String k = o.getString("kind") + o.getString("url") + o.optString("key") + o.optString("user") + o.optString("pass"); Arr x = l.get(k); if (x == null) { x = new Arr(o.getString("kind"), o.getString("url"), o.optString("key"), o.optString("user"), o.optString("pass"), o.optBoolean("jelly"), null); l.put(k, x); }
        String m = o.getString("m"); if (m.equals("who")) a.put("r", x.who()); else if (m.equals("pic")) { byte[] b = x.picture(o.getString("p"), null, false); a.put("r", java.util.Base64.getEncoder().encodeToString(b)); } else a.put("r", x.call(m, o.getString("p"), o.optJSONObject("q"), o.isNull("b") ? null : o.get("b"))); } catch (Exception e) { a.put("e", Errors.of(e)); } out.println(a.toString()); } }
}
