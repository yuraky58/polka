// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import javax.net.SocketFactory;
import org.json.*;

/** The list of known holes and the knock at the door from outside. args: port of a page of DSM over https, one over http, something else, something silent, a closed one. */
public class OutTest {
    static int bad; static void ck(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) bad++; }
    static String err(java.util.concurrent.Callable<?> c) { try { c.call(); return "ok"; } catch (Exception e) { return Errors.of(e); } }
    public static void main(String[] a) throws Exception {
        final String own = new String(Files.readAllBytes(Paths.get("assets/threats.json")), "UTF-8"); JSONObject o = Threats.read(own); ck(o.getJSONArray("list").length() > 8, "the list that comes with the app is sound: " + o.getJSONArray("list").length());
        for (final String[] z : new String[][] { { "\"v\": 1", "\"v\": 2" }, { o.getString("date"), "soon" }, { "\"lv\": \"bad\"", "\"lv\": \"x\"" }, { "\"id\": \"sa2420\"", "\"id\": \"A b\"" }, { "\"en\"", "\"xx\"" } }) { ck(own.contains(z[0]), "the sample has " + z[0]); ck(err(new java.util.concurrent.Callable<Object>() { public Object call() throws Exception { return Threats.read(own.replace(z[0], z[1])); } }).equals("badlist"), "not taken: " + z[1]); }
        String later = own.replace(o.getString("date"), "2030-01-01"), before = own.replace(o.getString("date"), "2020-01-01"); ck(Threats.newer(own, later).getString("date").equals("2030-01-01") && Threats.newer(own, before).getString("date").equals(o.getString("date")) && Threats.newer(own, null).getString("date").equals(o.getString("date")) && Threats.newer(own, "{broken").getString("date").equals(o.getString("date")), "the newer one wins, a broken one is as none");
        for (String s : new String[] { "192.168.1.1", "10.0.0.1", "127.0.0.1", "100.64.0.1", "172.16.0.1", "169.254.1.1", "0.0.0.0", "224.0.0.1", "256.1.1.1", "nas.example.org", "1.1.1", "", null, "::1" }) ck(!Outside.open(s), "never asked: " + s); ck(Outside.open("8.8.8.8") && Outside.open("172.32.0.1") && Outside.open("100.128.0.1"), "addresses of the internet");
        ck(err(new java.util.concurrent.Callable<Object>() { public Object call() throws Exception { return Outside.look(SocketFactory.getDefault(), "127.0.0.1", new JSONArray("[80]")); } }).equals("badip"), "an address of a home is refused here too");
        Outside.TEST = true; Outside.WAIT = 1500; JSONArray p = new JSONArray(); for (String s : a) p.put(Integer.parseInt(s)); long t = System.currentTimeMillis(); JSONArray r = Outside.look(SocketFactory.getDefault(), "127.0.0.1", p); t = System.currentTimeMillis() - t;
        String s = ""; for (int i = 0; i < r.length(); i++) s += (r.getJSONObject(i).getBoolean("open") ? "1" : "0") + (r.getJSONObject(i).getBoolean("dsm") ? "D" : "-") + " "; ck(s.equals("1D 1D 1- 1- 0- "), "who answers: " + s); ck(t < 9000, "the silent one does not hold it long: " + t);
        System.out.println(bad == 0 ? "PASS outside to the end" : "FAIL " + bad); System.exit(0);
    }
}
