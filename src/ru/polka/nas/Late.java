// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import org.json.*;

/** Which packages of the NAS have a newer version in its catalogues. */
final class Late {
    static final class One { String id, name, was, to; }
    static List<One> of(JSONArray own, JSONArray... cat) {
        Map<String, String> to = new HashMap<String, String>(); for (JSONArray c : cat) for (int i = 0; c != null && i < c.length(); i++) { JSONObject x = c.optJSONObject(i); if (x == null) continue; String id = x.optString("id", x.optString("package")), v = x.optString("version"); if (id.length() > 0 && v.length() > 0 && !to.containsKey(id)) to.put(id, v); }
        List<One> r = new ArrayList<One>(); for (int i = 0; own != null && i < own.length(); i++) { JSONObject x = own.optJSONObject(i); if (x == null) continue; String id = x.optString("id"), v = to.get(id); if (v == null || !newer(v, x.optString("version"))) continue; One o = new One(); o.id = id; o.name = x.optString("name").length() > 0 ? x.optString("name") : id; o.was = x.optString("version"); o.to = v; r.add(o); }
        return r;
    }
    /** As DSM writes them: 5.1.64-0 or 24.0.2-1535. */
    static boolean newer(String a, String b) { String[] x = a.split("[.-]"), y = b.split("[.-]"); for (int i = 0; i < Math.max(x.length, y.length); i++) { long d = num(x, i) - num(y, i); if (d != 0) return d > 0; } return false; }
    private static long num(String[] s, int i) { if (i >= s.length) return 0; String d = s[i].replaceFirst("^(\\d{0,15}).*$", "$1"); return d.length() == 0 ? 0 : Long.parseLong(d); }
}
