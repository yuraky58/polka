// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import java.util.*;
import org.json.*;

/** Players of other apps. A film is handed to the one that was chosen and to no other: whoever has its address may read the file. */
final class Films {
    static final String VLC = "org.videolan.vlc"; private static final Set<String> KNOWN = new HashSet<String>(Arrays.asList(VLC, "is.xyz.mpv", "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro", "com.brouken.player", "dev.anilbeesetti.nextplayer", "org.xbmc.kodi", "org.courville.nova"));
    /** Those that can open a film from an address, the well-known first. Browsers say so too, but only show a page. */
    static JSONArray list(Context c) throws JSONException {
        PackageManager m = c.getPackageManager(); Set<String> web = new HashSet<String>(); for (ResolveInfo i : m.queryIntentActivities(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")).addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.MATCH_ALL)) web.add(i.activityInfo.packageName);
        Map<String, String> all = new LinkedHashMap<String, String>(); for (ResolveInfo i : m.queryIntentActivities(view("http://127.0.0.1/a.mkv"), PackageManager.MATCH_ALL)) { String p = i.activityInfo.packageName; if (!p.equals(c.getPackageName()) && (KNOWN.contains(p) || !web.contains(p)) && i.activityInfo.exported) all.put(p, String.valueOf(i.activityInfo.applicationInfo.loadLabel(m))); }
        if (!all.containsKey(VLC) && has(c, VLC)) all.put(VLC, "VLC"); List<String> l = new ArrayList<String>(all.keySet()); final Map<String, String> names = all; Collections.sort(l, new Comparator<String>() { public int compare(String a, String b) { return a.equals(VLC) ? -1 : b.equals(VLC) ? 1 : names.get(a).compareToIgnoreCase(names.get(b)); } });
        JSONArray r = new JSONArray(); for (String p : l) r.put(new JSONObject().put("p", p).put("n", p.equals(VLC) ? "VLC" : all.get(p))); return r;
    }
    static boolean has(Context c, String p) { if (p == null || p.length() == 0) return false; try { return c.getPackageManager().getApplicationInfo(p, 0).enabled; } catch (PackageManager.NameNotFoundException e) { return false; } }
    private static Intent view(String url) { return new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*"); }
    /** VLC takes the place to begin as a long, the others (MX Player, mpv, Just Player, Next Player) as an int. */
    static Intent open(String p, String url, String title, long at) { Intent i = view(url).setPackage(p).putExtra("title", title); if (p.equals(VLC)) return i.putExtra("position", at); return at > 0 ? i.putExtra("position", (int) Math.min(at, Integer.MAX_VALUE)) : i; }
}
