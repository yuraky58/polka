// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;

/** Which folders of the phone the photo backup takes. A folder that was added later may be gone through from its first picture; how far that has come is kept as "till:done:path". Pure Java. */
final class Dirs {
    static final String CAMERA = "camera", ALL = "all", SOME = "dirs";
    private static final java.util.regex.Pattern PICKER = java.util.regex.Pattern.compile("/picker[a-z_]*/\\d+/com\\.(?:google\\.)?android\\.providers\\.media\\.photopicker/media/(\\d{1,18})");
    /** The photo picker of Android hides the name of a file and gives its number in the phone's own list instead: that number, or -1 when it is not of this phone. */
    static long picked(String authority, String path) { java.util.regex.Matcher m = PICKER.matcher(path == null ? "" : path); return "media".equals(authority) && m.matches() ? Long.parseLong(m.group(1)) : -1; }
    /** A name by the time of taking for a file whose own name is not known, the end of the number keeps two of one second apart. */
    static String dated(String name, long when, boolean video, TimeZone z) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{5,})(\\.[A-Za-z0-9]{1,5})?").matcher(name == null ? "" : name); if (!m.matches() || when < 86400000L) return name;
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT); f.setTimeZone(z); return (video ? "VID_" : "IMG_") + f.format(new Date(when)) + "_" + m.group(1).substring(m.group(1).length() - 3) + (m.group(2) == null ? "" : m.group(2));
    }
    static String quote(String s) { return "'" + s.replace("'", "''").replace("\0", "") + "'"; }
    /** A condition for the media list of Android, starting with " AND", or nothing. */
    static String sql(String src, Collection<String> dirs) {
        if (src.equals(ALL)) return ""; if (!src.equals(SOME)) return " AND relative_path LIKE 'DCIM/%'"; if (dirs.isEmpty()) return " AND 0";
        StringBuilder b = new StringBuilder(); for (String d : new TreeSet<String>(dirs)) b.append(b.length() > 0 ? "," : "").append(quote(d)); return " AND relative_path IN (" + b + ")";
    }
    static final String PHONE = "phone", DATE = "date", FLAT = "flat";
    /** The folder on the NAS for a picture that lies in this folder of the phone and was taken then: as on the phone, by year and month, or all together. */
    static String place(String dest, String lay, String path, long taken, TimeZone z) {
        StringBuilder b = new StringBuilder(dest); if (lay.equals(FLAT)) return dest;
        if (lay.equals(DATE)) { Calendar c = new GregorianCalendar(z); c.setTimeInMillis(taken); return b.append(String.format(Locale.ROOT, "/%04d/%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)).toString(); }
        for (String s : path.split("/")) if (s.length() > 0 && !s.equals(".") && !s.equals("..")) b.append('/').append(s); return b.toString();
    }
    /** A folder the person chose, or nothing for Synology Photos. */
    static String dest(String s) { s = s == null ? "" : s.replaceFirst("/+$", ""); return s.startsWith("/") && !(s + "/").contains("/../") && s.indexOf('\0') < 0 ? s : ""; }
    static boolean covers(String src, Collection<String> dirs, String path) { return src.equals(ALL) || (src.equals(SOME) ? dirs.contains(path) : path.regionMatches(true, 0, "DCIM/", 0, 5)); }
    private static long[] nums(String e) { int a = e.indexOf(':'), b = e.indexOf(':', a + 1); return new long[] { Long.parseLong(e.substring(0, a)), Long.parseLong(e.substring(a + 1, b)) }; }
    private static String path(String e) { return e.substring(e.indexOf(':', e.indexOf(':') + 1) + 1); }
    /** The pictures that were there before their folder was chosen. */
    static String old(Collection<String> fill, String src, Collection<String> dirs) { StringBuilder b = new StringBuilder(); for (String e : new TreeSet<String>(fill)) if (covers(src, dirs, path(e))) { long[] n = nums(e); b.append(" OR (relative_path=").append(quote(path(e))).append(" AND _id>").append(n[1]).append(" AND _id<=").append(n[0]).append(")"); } return b.toString(); }
    static Set<String> add(Collection<String> fill, Collection<String> more, long till) { Set<String> r = new TreeSet<String>(); Set<String> m = new HashSet<String>(more); for (String e : fill) if (!m.contains(path(e))) r.add(e); for (String p : m) r.add(till + ":0:" + p); return r; }
    /** Folders of which only what came after a moment is wanted, kept as "seconds:path": the first big upload may still be far behind that moment. By time and not by number, as Android may number everything anew. */
    static String late(Collection<String> late) { StringBuilder b = new StringBuilder(); for (String e : new TreeSet<String>(late)) { int k = e.indexOf(':'); b.append(" AND (relative_path IS NULL OR relative_path<>").append(quote(e.substring(k + 1))).append(" OR date_added>=").append(Long.parseLong(e.substring(0, k))).append(")"); } return b.toString(); }
    static Set<String> late(Collection<String> late, Collection<String> more, long now) { Set<String> r = less(late, more); for (String p : more) r.add(now + ":" + p); return r; }
    /** Without these folders. */
    static Set<String> less(Collection<String> late, Collection<String> gone) { Set<String> r = new TreeSet<String>(); for (String e : late) if (!gone.contains(e.substring(e.indexOf(':') + 1))) r.add(e); return r; }
    static Set<String> drop(Collection<String> fill, Collection<String> gone) { Set<String> r = new TreeSet<String>(); for (String e : fill) if (!gone.contains(path(e))) r.add(e); return r; }
    /** This one is dealt with. Pictures come in the order of their numbers. */
    static Set<String> done(Collection<String> fill, String path, long id) { Set<String> r = new TreeSet<String>(); for (String e : fill) { long[] n = nums(e); if (path(e).equals(path) && id > n[1] && id <= n[0]) r.add(n[0] + ":" + id + ":" + path); else r.add(e); } return r; }
    /** Android has numbered everything anew: these folders start again, the NAS knows what it already has. */
    static Set<String> anew(Collection<String> fill, long till) { Set<String> r = new TreeSet<String>(); for (String e : fill) r.add(till + ":0:" + path(e)); return r; }
}
