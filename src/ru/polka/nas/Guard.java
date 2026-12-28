// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Reads the sign-in log of DSM: an address never seen before, a row of wrong passwords. Pure Java. */
final class Guard {
    static final class Look { final Map<String, String> say = new LinkedHashMap<String, String>(); final Set<String> known = new TreeSet<String>(); String last = ""; }
    private static final Pattern BR = Pattern.compile("\\[([^\\]]*)\\]"), IP = Pattern.compile("\\d{1,3}(?:\\.\\d{1,3}){3}|[0-9a-fA-F]{0,4}(?::[0-9a-fA-F]{0,4}){2,7}");
    /** items: newest first. last: time of the newest entry seen before, empty on the first look, which only learns. own: when Polka itself signed in, in the wall clock of the NAS as UTC. */
    static Look look(JSONArray items, Set<String> known, String last, List<Long> own) {
        Look r = new Look(); r.known.addAll(known); r.last = last; boolean first = last.length() == 0; int fails = 0; Set<String> from = new LinkedHashSet<String>(); String when = "";
        for (int i = items == null ? -1 : items.length() - 1; i >= 0; i--) { JSONObject x = items.optJSONObject(i); if (x == null) continue; String d = x.optString("descr", x.optString("msg")), t = x.optString("time"); if (t.compareTo(last) <= 0 && !first) continue; if (t.compareTo(r.last) > 0) r.last = t;
            String ip = "", who = x.optString("who"); Matcher m = BR.matcher(d); boolean one = true; while (m.find()) { String v = m.group(1); Matcher q = IP.matcher(v); if (ip.length() == 0 && q.find()) ip = q.group(); else if (one) { if (who.length() == 0 || who.equals("SYSTEM")) who = v; one = false; } }
            if (ip.length() == 0) continue; if (ip.toLowerCase(Locale.ROOT).startsWith("::ffff:")) ip = ip.substring(7);
            if (failed(x, d)) { if (!first) { fails++; from.add(ip); when = t; } continue; }
            if (!entered(d)) continue; long at = Copies.time(t); boolean me = false; for (long o : own) if (Math.abs(o - at) <= 120000) me = true; // the log keeps minutes in some versions
            if (r.known.add(ip) && !first && !me && !home(ip)) r.say.put("in:" + ip + ":" + t, Say.t("Вход с нового адреса {0}, {1}", ip, who)); }
        if (fails >= 5) r.say.put("fail:" + when, Say.t("Неудачных попыток входа: {0}, {1}", fails, (from.size() == 1 ? Say.t("адрес {0}", from.iterator().next()) : Say.t("адресов: {0}", from.size()))));
        while (r.known.size() > 500) r.known.remove(r.known.iterator().next()); return r;
    }
    static boolean failed(JSONObject x, String d) { return Pattern.compile("fail|wrong|denied|неуда|не удал|ошиб|невер", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(d).find() || x.optString("level").matches("(?i)warn.*|err.*") && !entered(d); }
    private static boolean entered(String d) { return Pattern.compile("(signed|logged|sign|log) ?in|вош[её]л|вход", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(d).find(); }
    /** An address of a home network. */
    static boolean home(String ip) { return ip.matches("(10|127)\\..*|192\\.168\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*|169\\.254\\..*|::1|(?i)f[cd][0-9a-f]{2}:.*|(?i)fe80:.*"); }
}
