// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import javax.net.SocketFactory;
import org.json.*;

/** The list of known holes and the knock at the door from outside. args: port of a page of DSM over https, one over http, something else, something silent, a closed one. */
public class OutTest {
    static String own_;
    static int bad; static void ck(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) bad++; }
    static String err(java.util.concurrent.Callable<?> c) { try { c.call(); return "ok"; } catch (Exception e) { return Errors.of(e); } }
    public static void main(String[] a) throws Exception {
        final String list = new String(Files.readAllBytes(Paths.get("assets/threats.json")), "UTF-8"); own_ = list; JSONObject o = Threats.read(list); ck(o.getJSONArray("list").length() > 8, "the list that comes with the app is sound: " + o.getJSONArray("list").length());
        for (final String[] z : new String[][] { { "\"v\": 1", "\"v\": 2" }, { o.getString("date"), "soon" }, { "\"lv\": \"bad\"", "\"lv\": \"x\"" }, { "\"id\": \"sa2420\"", "\"id\": \"A b\"" }, { "\"en\"", "\"xx\"" } }) { ck(list.contains(z[0]), "the sample has " + z[0]); ck(err(new java.util.concurrent.Callable<Object>() { public Object call() throws Exception { return Threats.read(list.replace(z[0], z[1])); } }).equals("badlist"), "not taken: " + z[1]); }
        String later = list.replace(o.getString("date"), "2030-01-01"), before = list.replace(o.getString("date"), "2020-01-01"); ck(Threats.newer(list, later).getString("date").equals("2030-01-01") && Threats.newer(list, before).getString("date").equals(o.getString("date")) && Threats.newer(list, null).getString("date").equals(o.getString("date")) && Threats.newer(list, "{broken").getString("date").equals(o.getString("date")), "the newer one wins, a broken one is as none");
        String L = "{\"v\":1,\"date\":\"2027-01-02\",\"list\":[{\"id\":\"d\",\"lv\":\"bad\",\"ru\":[\"Вход\",\"x\"],\"en\":[\"Entry\",\"x\"],\"src\":\"s\",\"dsm\":[[\"7.2.2\",72806,1],[\"7.2.1\",69057,6],[\"7.1.1\",42962,7]]},{\"id\":\"p\",\"lv\":\"bad\",\"ru\":[\"Пакет\",\"x\"],\"en\":[\"P\",\"x\"],\"src\":\"s\",\"packs\":[{\"id\":\"Chat\",\"fix\":{\"7.2\":\"2.4.5-22148\",\"7.0\":\"2.4.1-1\"}},{\"id\":\"Old\",\"fix\":{\"6.2\":\"\"}}]},{\"id\":\"q\",\"lv\":\"soso\",\"ru\":[\"Мелочь\",\"x\"],\"en\":[\"P\",\"x\"],\"src\":\"s\",\"packs\":[{\"id\":\"CMS\",\"fix\":{\"7.0\":\"9\"}}]}]}"; JSONObject z = Threats.read(L);
        String[][] dsm = { { "DSM 7.2.2-72806", "7.2.2-72806 Update 1" }, { "DSM 7.2.2-72806 Update 1", "" }, { "DSM 7.2.1-69057 Update 5", "7.2.1-69057 Update 6" }, { "DSM 7.2-64570 Update 9", "7.2.1-69057 Update 6" }, { "DSM 7.1.1-42962 Update 7", "" }, { "DSM 7.1-42661", "7.1.1-42962 Update 7" }, { "DSM 7.3.1-86003", "" }, { "DSM 6.2.4-25556", "" } };
        for (String[] t : dsm) { Map<String, String> g = Threats.of(z, t[0], null); ck(t[1].length() == 0 ? g.isEmpty() : g.size() == 1 && g.containsKey("thr:dsm:DSM " + t[1]) && g.values().iterator().next().contains(t[1] + " "), t[0] + ": " + g); }
        Map<String, String> many = Threats.of(Threats.read(own_), "DSM 7.2.1-69057 Update 6", null); ck(many.size() == 1 && many.values().iterator().next().endsWith(": 4") && many.values().iterator().next().contains("Update 14 "), "many holes, one line: " + many);
        JSONArray own = new JSONArray("[{\"id\":\"Chat\",\"name\":\"Chat\",\"version\":\"2.4.4-9\"},{\"id\":\"old\",\"version\":\"1\"},{\"id\":\"CMS\",\"version\":\"1\"}]"); Map<String, String> g = Threats.of(z, "DSM 7.2.2-72806 Update 3", own); ck(g.size() == 2 && g.get("thr:p:Chat").contains("2.4.5-22148") && g.get("thr:p:old").contains("больше не исправляют"), "packages, and nothing about what is not grave: " + g);
        ck(Threats.of(z, "DSM 7.2.2-72806 Update 3", new JSONArray("[{\"id\":\"Chat\",\"version\":\"2.4.5-22148\"}]")).isEmpty() && Threats.of(z, "DSM 7.0.1-42218", new JSONArray("[{\"id\":\"Chat\",\"version\":\"2.4.1-1\"}]")).isEmpty(), "a mended package is not told of"); ck(err(new java.util.concurrent.Callable<Object>() { public Object call() throws Exception { return Threats.of(Threats.read(own_), "?", null); } }) != "ok", "an unknown firmware is not called safe");
        for (String s : new String[] { "192.168.1.1", "10.0.0.1", "127.0.0.1", "100.64.0.1", "172.16.0.1", "169.254.1.1", "0.0.0.0", "224.0.0.1", "256.1.1.1", "nas.example.org", "1.1.1", "", null, "::1" }) ck(!Outside.open(s), "never asked: " + s); ck(Outside.open("8.8.8.8") && Outside.open("172.32.0.1") && Outside.open("100.128.0.1"), "addresses of the internet");
        ck(err(new java.util.concurrent.Callable<Object>() { public Object call() throws Exception { return Outside.look(SocketFactory.getDefault(), "127.0.0.1", new JSONArray("[80]")); } }).equals("badip"), "an address of a home is refused here too");
        ck(Outside.kind("<title>Hello! Welcome to Synology Web Station!</title>").equals("web") && Outside.kind("<p>Web Station has been enabled. see DSM Help").equals("web") && Outside.kind("<title>Synology - 404</title>").equals("web"), "the web server of the NAS is not its sign-in");
        ck(Outside.kind("<title>SA - Synology NAS</title><script src=\"webman/3rd.js\">").equals("dsm") && Outside.kind("<title>Keenetic</title>").equals("") && Outside.kind(null).equals(""), "the sign-in, and a stranger"); ck(Outside.title("x<TITLE> a <b").equals("a") && Outside.title("<title>\u00d0\u0094\u00d0\u00be\u00d0\u00bc &amp; \"x\"</title>").equals("\u0414\u043e\u043c & x"), "the name of a page: " + Outside.title("<title>\u00d0\u0094\u00d0\u00be\u00d0\u00bc &amp; \"x\"</title>"));
        Outside.TEST = true; Outside.WAIT = 1500; JSONArray p = new JSONArray(); for (String s : a) p.put(Integer.parseInt(s)); long t = System.currentTimeMillis(); JSONArray r = Outside.look(SocketFactory.getDefault(), "127.0.0.1", p); t = System.currentTimeMillis() - t;
        String s = ""; for (int i = 0; i < r.length(); i++) s += (r.getJSONObject(i).getBoolean("open") ? "1" : "0") + (r.getJSONObject(i).getBoolean("dsm") ? "D" : "-") + " "; ck(s.equals("1D 1D 1- 1- 0- "), "who answers: " + s); ck(t < 9000, "the silent one does not hold it long: " + t);
        System.out.println(bad == 0 ? "PASS outside to the end" : "FAIL " + bad); System.exit(0);
    }
}
