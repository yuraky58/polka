// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import org.json.*;
/** The answer of GitHub about the newest release. */
public class NewsTest { static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + "news: " + n); }
  static String no(String s) { try { News.read(s); return "taken"; } catch (Exception e) { return "refused"; } }
  public static void main(String[] v) throws Exception {
    { org.json.JSONObject g = new org.json.JSONObject("{status:'running',job:'both',percent:40,step:'kernel',message:''}"), d = new org.json.JSONObject("{status:'success',job:'rebuild'}"), b = new org.json.JSONObject("{status:'error',job:'both',error:'No space'}"), z = new org.json.JSONObject("{status:'idle'}");
      System.out.println((Arc.state(g) == 1 && Arc.state(d) == 2 && Arc.state(b) == 3 && Arc.state(z) == 0 && Arc.job(g, "arx").equals("Обновление Arx") && Arc.step(g).equals("kernel") && Arc.end(d, "arc")[0].equals("Arc пересобран") && Arc.end(b, "arx")[0].equals("Arx не обновлён") && Arc.end(b, "")[1].startsWith("No space. ") ? "PASS " : "FAIL ") + "loader: how the work goes and how it ended"); }

    ok(News.newer("8.10", "8.9.2") && News.newer("8.9.1", "8.9") && News.newer("9.0", "8.99") && !News.newer("8.12", "8.12") && !News.newer("8.12", "8.12.0") && !News.newer("8.9", "8.12"), "order of versions");
    JSONObject a = new JSONObject().put("tag_name", "Polka-8.13").put("body", "**\u041a\u0430\u043c\u0435\u0440\u044b**\r\n\r\n- \u0440\u0430\u0437 [x](http://evil.example/)\n- \u0434\u0432\u0430\n\nSHA-256 of it:\n```\nff\n```").put("assets", new JSONArray().put(new JSONObject().put("name", "Polka-8.13.apk").put("browser_download_url", "http://evil.example/a.apk"))), r = News.read(a.toString());
    ok(r.getString("ver").equals("8.13") && r.getString("text").equals("\u041a\u0430\u043c\u0435\u0440\u044b\n\n\u2022 \u0440\u0430\u0437 x\n\u2022 \u0434\u0432\u0430"), "words without marks: " + r.getString("text").replace("\n", "|")); ok(r.getString("file").equals("https://github.com/yuraky58/polka/releases/download/Polka-8.13/Polka-8.13.apk") && !r.toString().contains("evil"), "the address of the file is our own");
    ok(News.read(a.put("assets", new JSONArray()).toString()).isNull("file"), "no file yet: only the page"); boolean all = true; for (String t : new String[] { "Polka-8.13/../../x", "v8", "Polka-8", "Polka-8.1\n", "" }) all &= no(new JSONObject().put("tag_name", t).toString()).equals("refused"); ok(all && no("<html>").equals("refused") && no(new JSONObject().put("tag_name", "Polka-9.1").put("prerelease", true).toString()).equals("refused"), "anything else is refused"); } }
