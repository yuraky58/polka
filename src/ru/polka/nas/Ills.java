// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** What deserves a notification on a system without DSM. The keys are stable, as in Health, so one trouble is said once. Pure Java. */
final class Ills {
    private static final Pattern MARK = Pattern.compile("@(\\w+)(?: (\\S+))?"), VDEV = Pattern.compile("^\\s+(\\S+)\\s+(ONLINE|DEGRADED|FAULTED|OFFLINE|UNAVAIL|REMOVED)\\s+(\\d\\S*)\\s+(\\d\\S*)\\s+(\\d\\S*).*"), MD = Pattern.compile("^(md\\w+) : active .*"), DISK = Pattern.compile("^(?:/dev/)?((?:nvme\\d+n\\d+|mmcblk\\d+)|[shv]d[a-z]+).*");
    private static String part(String p) { Matcher m = DISK.matcher(p); return m.matches() ? m.group(1) : ""; }

    /** Folders on one disk share its free space: it is said once, under the first of them. */
    static void space(JSONArray l, Map<String, String> now) {
        Set<Long> seen = new HashSet<Long>();
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i), a = o == null ? null : o.optJSONObject("additional"), v = a == null ? null : a.optJSONObject("volume_status"); if (v == null) continue; long t = v.optLong("totalspace"), f = v.optLong("freespace");
            if (t > 0 && (double) f / t < 0.05 && seen.add(f >> 26)) now.put("full:" + o.optString("name"), Say.t("{0} заполнен на {1} %", o.optString("name"), Math.round(100 - 100.0 * f / t)));
        }
    }

    static void disks(String text, int hot, Other.Look w) {
        Map<String, StringBuilder> sec = new LinkedHashMap<String, StringBuilder>(); StringBuilder cur = null;
        for (String l : text.split("\n")) { Matcher m = MARK.matcher(l); if (m.matches()) { sec.put(m.group(1) + (m.group(2) == null ? "" : " " + m.group(2)), cur = new StringBuilder()); continue; } if (cur != null) cur.append(l).append('\n'); }
        Map<String, Integer> warm = new HashMap<String, Integer>();
        for (String l : get(sec, "warm")) { String[] x = l.trim().split("\\s+"); if (x.length == 2 && x[1].matches("\\d{1,7}")) warm.put(x[0], Integer.parseInt(x[1]) / 1000); }
        // ZFS
        for (String l : get(sec, "zpool")) { String[] x = l.split("\t"); if (x.length > 4 && !x[4].trim().equals("ONLINE")) w.now.put("vol:" + x[0] + ":" + x[4].trim(), Say.t("Пул {0}: {1}", x[0], Health.word(x[4].trim()))); }
        String pool = ""; for (String l : get(sec, "zstat")) { if (l.trim().startsWith("pool: ")) pool = l.trim().substring(6); Matcher m = VDEV.matcher(l); if (!m.matches()) continue; String d = part(m.group(1)); if (d.length() == 0) continue;
            if (!m.group(2).equals("ONLINE")) w.now.put("disk:" + d + ":" + m.group(2), Say.t("Диск {0}: {1}", d, Health.word(m.group(2)))); else if (!(m.group(3) + m.group(4) + m.group(5)).equals("000")) w.now.put("disk:" + d + ":sums", Say.t("{0} в пуле {1}: ошибки чтения, записи или контрольных сумм", d, pool)); }
        // the arrays of Linux: a hole in [UU_] is a disk that is missing
        List<String> md = get(sec, "md"); for (int i = 0; i + 1 < md.size(); i++) { Matcher m = MD.matcher(md.get(i)); if (m.matches() && md.get(i + 1).matches(".*\\[[U_]*_[U_]*\\].*")) w.now.put("vol:" + m.group(1) + ":hole", Say.t("Массив {0} работает без одного из дисков", m.group(1))); }
        // Unraid
        Map<String, String> dev = new HashMap<String, String>(); String name = ""; for (String l : get(sec, "ini")) { if (l.startsWith("[")) { name = l.replaceAll("[\\[\\]\"]", ""); continue; } int q = l.indexOf('='); if (q < 0) continue; String k = l.substring(0, q), v = l.substring(q + 1).replace("\"", "").trim();
            if (k.equals("device") && v.length() > 0) dev.put(name, v); if (k.equals("temp") && v.matches("\\d{1,3}") && dev.containsKey(name)) warm.put(dev.get(name), Integer.parseInt(v));
            if (k.equals("status") && v.matches("DISK_(DSBL|INVALID|NP_DSBL|NP_MISSING|WRONG).*")) w.now.put("disk:" + name + ":" + v, Say.t("{0}: диск выпал из массива", name)); }
        // the disks themselves. One that sleeps does not answer, and what was said about it stays said
        Set<String> told = new HashSet<String>();
        for (Map.Entry<String, StringBuilder> e : sec.entrySet()) { if (!e.getKey().startsWith("smart ")) continue; String d = e.getKey().substring(6); JSONObject s; try { s = new JSONObject(e.getValue().toString().trim()); } catch (JSONException x) { continue; } JSONObject st = s.optJSONObject("smart_status"); if (st == null || !st.has("passed")) continue; told.add(d);
            JSONObject t = s.optJSONObject("temperature"), nv = s.optJSONObject("nvme_smart_health_information_log"); if (t != null && t.optInt("current") > 0) warm.put(d, t.optInt("current")); long wait = raw(s, 197);
            if (!st.optBoolean("passed")) w.now.put("smart:" + d + ":failing", Say.t("{0}: SMART предупреждает, что диск выходит из строя", d)); else if (wait > 0) w.now.put("smart:" + d + ":sectors", Say.t("{0}: нестабильных секторов {1}", d, wait)); else if (nv != null && nv.optInt("critical_warning") > 0) w.now.put("smart:" + d + ":nvme", Say.t("{0}: SMART сообщает {1}", d, "critical warning " + nv.optInt("critical_warning"))); }
        for (String b : w.before) if (b.startsWith("smart:") && !told.contains(b.split(":")[1])) w.now.put(b, b);
        for (Map.Entry<String, Integer> e : warm.entrySet()) if (e.getValue() >= (e.getKey().startsWith("nvme") ? hot + 15 : hot)) w.now.put("hot:" + e.getKey(), Say.t("{0} нагрелся до {1} °C", e.getKey(), e.getValue()));
    }
    private static List<String> get(Map<String, StringBuilder> m, String k) { StringBuilder b = m.get(k); return b == null ? Collections.<String>emptyList() : Arrays.asList(b.toString().split("\n")); }
    private static long raw(JSONObject s, int id) { JSONObject a = s.optJSONObject("ata_smart_attributes"); JSONArray t = a == null ? null : a.optJSONArray("table"); for (int i = 0; t != null && i < t.length(); i++) { JSONObject x = t.optJSONObject(i); if (x != null && x.optInt("id") == id) { JSONObject r = x.optJSONObject("raw"); return r == null ? 0 : r.optLong("value"); } } return 0; }

    /** A container that the person has stopped is no trouble: only one that ran at the last look and has ended with an error. */
    static void conts(String text, Other.Look w) {
        Set<String> ran = new HashSet<String>(Arrays.asList(w.get("ran").split(" "))); StringBuilder on = new StringBuilder();
        for (String l : text.split("\n")) { JSONObject c; try { c = new JSONObject(l); } catch (JSONException e) { continue; } String n = c.optString("Names").split(",")[0], s = c.optString("Status"), st = c.optString("State", s.startsWith("Up") ? "running" : "exited"), k = "cont:" + n + ":"; if (n.length() == 0) continue;
            if (st.equals("running")) { on.append(n).append(' '); if (w.before.contains(k + "loop") && s.matches("Up (Less than|About a|[0-9]+ seconds|[12]?[0-9] minutes).*")) w.now.put(k + "loop", k + "loop"); /* between two falls it runs for a while: that is the same trouble, not a new one */ if (s.contains("unhealthy")) w.now.put(k + "sick", Say.t("Контейнер {0} работает, но не отвечает на проверку", n)); continue; }
            if (st.equals("restarting")) { on.append(n).append(' '); w.now.put(k + "loop", Say.t("Контейнер {0} перезапускается по кругу", n)); continue; }
            Matcher m = Pattern.compile("Exited \\((\\d+)\\).*").matcher(s); if (m.matches() && !m.group(1).matches("0|130|137|143") && (ran.contains(n) || w.before.contains(k + "dead"))) w.now.put(k + "dead", Say.t("Контейнер {0} остановился с ошибкой, код {1}", n, m.group(1))); }
        w.put("ran", on.toString().trim());
    }
}
