// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import org.json.*;

/** Decides what in the disk report deserves a notification. Keys are stable, so one trouble is announced once. */
final class Health {
    private static final Set<String> GOOD = new HashSet<String>(Arrays.asList("", "normal", "not_use", "sys_partition_normal", "initialized", "safe", "data_scrubbing", "scrubbing", "optimizing", "background", "expanding"));
    /** Planned work of DSM is no trouble, whether it is done at once or in the background. */
    private static boolean good(String s) { return GOOD.contains(s.replaceFirst("^background_", "")); }
    /** The state in words, never the name from the program. */
    static String word(String s) {
        String k = s.toLowerCase(Locale.ROOT).replaceFirst("^background_", "");
        if (k.matches("degraded?")) return Say.t("работает без одного из дисков"); if (k.matches("crashed|faulted|unavail|suspended")) return Say.t("сбой"); if (k.matches("critical")) return Say.t("критическое состояние"); if (k.equals("failing")) return Say.t("выходит из строя");
        if (k.equals("read_only")) return Say.t("только чтение"); if (k.matches("attention|warning")) return Say.t("требует внимания"); if (k.equals("has_acceptable_disk")) return Say.t("есть диски с замечаниями"); if (k.equals("repairing")) return Say.t("восстанавливается"); if (k.equals("migrating")) return Say.t("меняется тип массива");
        if (k.matches("removed|offline|disabled")) return Say.t("отключён"); if (k.equals("damaged")) return Say.t("повреждён"); return Say.t("незнакомое состояние «{0}»", k.replace('_', ' '));
    }
    static Map<String, String> of(JSONObject st, int hot) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        JSONArray a = st.optJSONArray("disks");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject d = a.optJSONObject(i); if (d == null) continue; String id = d.optString("id"), n = d.optString("name", id);
            String s = d.optString("status"), q = d.optString("smart_status"); int t = d.optInt("temp");
            if (!good(s)) m.put("disk:" + id + ":" + s, Say.t("{0}: {1}", n, word(s)));
            if (!good(q)) m.put("smart:" + id + ":" + q, Say.t("{0}: SMART сообщает «{1}»", n, word(q)));
            if (t >= (("" + id + d.optString("diskType") + n).toLowerCase(Locale.ROOT).matches(".*(nvme|nvc|m\\.?2).*") ? hot + 15 : hot)) m.put("hot:" + id, Say.t("{0} нагрелся до {1} °C", n, t));
        }
        a = st.optJSONArray("volumes");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i); if (v == null) continue; String id = v.optString("vol_path", v.optString("id")), n = id.replaceFirst("^/?volume_?", Say.t("Том ")), s = v.optString("status");
            if (!good(s)) m.put("vol:" + id + ":" + s, Say.t("{0}: {1}", n, word(s)));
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
