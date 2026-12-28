// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import org.json.*;

/** Reads the list of Hyper Backup tasks and says which of them need a person. Pure Java; the page has the same rules in more.js. */
final class Copies {
    /** Keys are stable, so one failure is announced once and a new one after a good copy is announced again. now: NAS wall clock as UTC milliseconds. */
    static Map<String, String> of(JSONObject list, long now) {
        Map<String, String> m = new LinkedHashMap<String, String>(); JSONArray a = list.optJSONArray("task_list");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i); if (t == null) continue; String id = "copy:" + t.optString("task_id"), n = Say.t("Копия «{0}»", t.optString("name")), why = why(t, now);
            if (why.length() > 0) m.put(id + ":" + why + ":" + (why.equals("late") ? t.optString("next_bkp_time") : t.optString("last_bkp_time")), n + ": " + say(why));
        }
        return m;
    }
    /** One line for the widget; the first character says whether it is bad news. Empty when there are no tasks. */
    static String line(JSONObject list, long now) {
        JSONArray a = list.optJSONArray("task_list"); int bad = 0; String one = "", last = ""; if (a == null || a.length() == 0) return "";
        for (int i = 0; i < a.length(); i++) { JSONObject t = a.optJSONObject(i); if (t == null) continue; String w = why(t, now); if (w.length() > 0) { bad++; one = Say.t("Копия «{0}» {1}", t.optString("name"), say(w)); } if (time(t.optString("last_bkp_time")) > time(last)) last = t.optString("last_bkp_time"); }
        if (bad > 0) return "!" + (bad == 1 ? one : Say.t("Копии: замечаний {0}", bad)); long t = time(last); if (t == 0) return Say.t(" Копий ещё не было"); long d = now / 86400000L - t / 86400000L; Calendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC")); c.setTimeInMillis(t);
        return Say.t(" Копия: {0}{1}", (d == 0 ? Say.t("сегодня") : d == 1 ? Say.t("вчера") : String.format(Locale.ROOT, "%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1)), String.format(Locale.ROOT, Say.t(" в %d:%02d"), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
    }
    static String why(JSONObject t, long now) {
        String state = t.optString("state"), status = t.optString("status"), r = t.optString("last_bkp_result");
        if (state.equals("error_detect")) return ""; // no error: the integrity check is running
        if (state.equals("restore_only")) return "only";
        if (status.length() > 0 && !status.equals("none")) return ""; // busy: its result is not known yet
        if (state.matches("unauth|broken|endofservice|relinkable|error.*")) return "state";
        if (r.matches("cancel|suspend.*")) return "cancel"; if (r.equals("partial")) return "partial"; if (r.equals("failed_checking")) return "check"; // DSM words it as waiting to check the server: the copy has no outcome yet
        if (r.length() > 0 && !r.matches("done|success|none|backingup|resuming")) return "failed";
        JSONObject s = t.optJSONObject("schedule"); long next = time(t.optString("next_bkp_time"));
        return s != null && s.optBoolean("schedule_enable") && next > 0 && now - next > 86400000L ? "late" : "";
    }
    static String say(String why) { return why.equals("only") ? Say.t("хранилище повреждено, можно только восстановить") : why.equals("state") ? Say.t("нет связи с хранилищем копий") : why.equals("cancel") ? Say.t("прервана") : why.equals("check") ? Say.t("ждёт связи с хранилищем копий") : why.equals("partial") ? Say.t("сделана не полностью") : why.equals("late") ? Say.t("не запустилась по расписанию") : Say.t("не удалась"); }
    /** 2026/12/10 03:00 as if it were UTC; 0 when it is not a time. */
    static long time(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{4})[/-](\\d\\d?)[/-](\\d\\d?) (\\d\\d?):(\\d\\d).*").matcher(s); if (!m.matches()) return 0;
        Calendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC")); c.clear(); c.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5))); return c.getTimeInMillis();
    }
}
