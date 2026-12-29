// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.util.*; import org.json.*;
public class LateTest { static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  public static void main(String[] a) throws Exception { ok(Late.newer("5.1.64-0", "5.1.9-3") && Late.newer("24.0.2-1606", "24.0.2-1535") && !Late.newer("1.0", "1.0-0") && !Late.newer("1.2", "1.10") && !Late.newer("", "1") && Late.newer("1.0.1b", "1.0"), "versions of packages");
    JSONArray own = new JSONArray("[{\"id\":\"arc-control\",\"name\":\"Arc Control\",\"version\":\"5.1.60-0\"},{\"id\":\"A\",\"version\":\"2.0\"},{\"id\":\"C\",\"version\":\"1\"}]"), s = new JSONArray("[{\"id\":\"A\",\"version\":\"2.0\"}]"), o = new JSONArray("[{\"package\":\"arc-control\",\"version\":\"5.1.64-0\"},{\"id\":\"A\",\"version\":\"9\"}]"); List<Late.One> l = Late.of(own, s, o); ok(l.size() == 1 && l.get(0).name.equals("Arc Control") && l.get(0).to.equals("5.1.64-0") && l.get(0).was.equals("5.1.60-0"), "only the older ones, Synology first, others too"); ok(Late.of(own, null, null).isEmpty() && Late.of(null, s).isEmpty(), "no catalogue, no news"); } }
