// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;

/** The language of the texts. They are written in Russian where they are used; the dictionary has them in another language, and what it lacks stays Russian. The same dictionary serves the pages (lang.js). No Android classes here: App.java reads the files and the setting. */
final class Say {
    static final String OWN = "ru"; private static volatile Map<String, String> dict = Collections.emptyMap(); private static volatile String lang = OWN;
    /** Where Russian is the language people read an app in when there is none in their own. */
    private static final Set<String> NEAR = new HashSet<String>(Arrays.asList("ru", "be", "kk", "ky", "uz", "tg", "tk", "hy", "az", "tt", "ba"));
    /** saved: what was chosen in the settings, empty for "as the phone has it"; have: languages there is a dictionary for. */
    static String pick(String saved, String phone, Collection<String> have) {
        if (OWN.equals(saved) || have.contains(saved)) return saved; String p = phone == null ? "" : phone.toLowerCase(Locale.ROOT).split("[-_]")[0];
        return have.contains(p) ? p : NEAR.contains(p) || !have.contains("en") ? OWN : "en";
    }
    static synchronized void use(String l, Map<String, String> d) { dict = d == null ? Collections.<String, String>emptyMap() : d; lang = l; }
    static String lang() { return lang; }
    private static String get(String k) { String r = dict.get(k); return r == null || r.length() == 0 ? k : r; }
    static String fill(String t, Object... v) { if (v.length == 0 || t.indexOf('{') < 0) return t; StringBuilder b = new StringBuilder(); for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c == '{' && i + 2 < t.length() && t.charAt(i + 2) == '}' && Character.isDigit(t.charAt(i + 1)) && t.charAt(i + 1) - '0' < v.length) { b.append(v[t.charAt(i + 1) - '0']); i += 2; } else b.append(c); } return b.toString(); }
    static String t(String s, Object... v) { return fill(get(s), v); }
    /** The same word in another sense. */
    static String c(String sense, String s, Object... v) { String k = s + "@@" + sense, r = get(k); return fill(r.equals(k) ? s : r, v); }
    /** Which of the forms goes with a number; lang.js has the same rules. */
    static int form(long n, String l) {
        n = Math.abs(n); long a = n % 10, b = n % 100; boolean few = a >= 2 && a <= 4 && (b < 12 || b > 14); if (l.matches("ru|uk|be|sr")) return a == 1 && b != 11 ? 0 : few ? 1 : 2; if (l.equals("pl")) return n == 1 ? 0 : few ? 1 : 2;
        if (l.matches("cs|sk")) return n == 1 ? 0 : n >= 2 && n <= 4 ? 1 : 2; if (l.matches("zh|ja|ko|vi|id|th")) return 0; return l.matches("fr|pt") ? n < 2 ? 0 : 1 : n == 1 ? 0 : 1;
    }
    /** The word that goes with a number, its forms with | between them; {0} is the number. */
    static String n(long n, String s, Object... v) { String t = get(s); String[] f = t.split("\\|"); Object[] a = new Object[v.length + 1]; a[0] = n; System.arraycopy(v, 0, a, 1, v.length); return fill(f[Math.min(form(n, t.equals(s) ? OWN : lang), f.length - 1)], a); }
}
