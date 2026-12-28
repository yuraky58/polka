// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import org.json.*;

/** Decides what in the disk report deserves a notification. Keys are stable, so one trouble is announced once. */
final class Health {
    private static final Set<String> GOOD = new HashSet<String>(Arrays.asList("", "normal", "not_use", "sys_partition_normal", "initialized", "safe", "data_scrubbing", "background", "expanding"));
    static Map<String, String> of(JSONObject st, int hot) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        JSONArray a = st.optJSONArray("disks");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject d = a.optJSONObject(i); if (d == null) continue; String id = d.optString("id"), n = d.optString("name", id);
            String s = d.optString("status"), q = d.optString("smart_status"); int t = d.optInt("temp");
            if (!GOOD.contains(s)) m.put("disk:" + id + ":" + s, Say.t("{0}: состояние диска {1}", n, s));
            if (!GOOD.contains(q)) m.put("smart:" + id + ":" + q, Say.t("{0}: SMART сообщает {1}", n, q));
            if (t >= (("" + id + d.optString("diskType") + n).toLowerCase(Locale.ROOT).matches(".*(nvme|nvc|m\\.?2).*") ? hot + 15 : hot)) m.put("hot:" + id, Say.t("{0} нагрелся до {1} °C", n, t));
        }
        a = st.optJSONArray("volumes");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i); if (v == null) continue; String id = v.optString("vol_path", v.optString("id")), n = id.replaceFirst("^/?volume_?", Say.t("Том ")), s = v.optString("status");
            if (!GOOD.contains(s)) m.put("vol:" + id + ":" + s, Say.t("{0}: состояние {1}", n, s));
            JSONObject z = v.optJSONObject("size"); double t = z == null ? 0 : z.optDouble("total", 0), u = z == null ? 0 : z.optDouble("used", 0);
            if (t > 0 && u / t > 0.95) m.put("full:" + id, Say.t("{0} заполнен на {1} %", n, Math.round(u / t * 100)));
        }
        return m;
    }
    /** What is new since the last look. A hot disk is announced again only after it has cooled down. */
    static List<String> fresh(Map<String, String> now, Set<String> before) {
        List<String> l = new ArrayList<String>(); for (Map.Entry<String, String> e : now.entrySet()) if (!before.contains(e.getKey())) l.add(e.getValue()); return l;
    }
}
