// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import org.json.*;
public class ToPageTest { static void ok(Object r, String want) { String g = ToPage.json(r); System.out.println((g.equals(want) ? "PASS " : "FAIL ") + "answer: " + want + (g.equals(want) ? "" : " got " + g)); }
  public static void main(String[] a) throws Exception { ok("ecdsa", "\"ecdsa\""); ok("", "\"\""); ok("http://127.0.0.1:5/x", new JSONArray().put("http://127.0.0.1:5/x").toString().replaceAll("^.|.$", "")); ok("a\"b\n", "\"a\\\"b\\n\""); ok(null, "null"); ok(true, "true"); ok(7, "7"); ok(Double.NaN, "null"); ok(new JSONObject().put("a", 1), "{\"a\":1}"); ok(new JSONArray(), "[]"); } }
