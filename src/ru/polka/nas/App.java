// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import java.io.*;
import java.util.*;
import org.json.*;

/** Comes before every screen, widget and service, so the language is known to all of them. */
public final class App extends Application {
    private static volatile String page;
    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(c); System.setProperty("http.maxConnections", "12"); /* open connections kept for reuse: six previews at a time and the rest; five by default, and every other one would begin with a new handshake */ speak(c); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); String was = Say.lang(); speak(getBaseContext()); if (!was.equals(Say.lang())) StatusWidget.respeak(this); }
    static String saved(Context c) { return c.getSharedPreferences("lang", MODE_PRIVATE).getString("is", ""); }
    static List<String> have(Context c) { List<String> l = new ArrayList<String>(); try { for (String f : c.getAssets().list("lang")) if (f.matches("[a-z]{2}\\.json")) l.add(f.substring(0, 2)); } catch (IOException e) { } return l; }
    static void choose(Context c, String l) { c.getSharedPreferences("lang", MODE_PRIVATE).edit().putString("is", l).commit(); String was = Say.lang(); speak(c); if (!was.equals(Say.lang())) StatusWidget.respeak(c); }
    /** Without a dictionary, or with a broken one, all is in Russian. */
    @SuppressWarnings("deprecation") static synchronized void speak(Context c) {
        String l = Say.pick(saved(c), c.getResources().getConfiguration().locale.getLanguage(), have(c)); if (l.equals(Say.OWN)) { page = null; Say.use(l, null); return; } if (l.equals(Say.lang()) && page != null) return;
        try { InputStream i = c.getAssets().open("lang/" + l + ".json"); ByteArrayOutputStream o = new ByteArrayOutputStream(); try { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); } finally { i.close(); }
            JSONObject d = new JSONObject(o.toString("UTF-8")); Map<String, String> m = new HashMap<String, String>(); for (Iterator<String> k = d.keys(); k.hasNext(); ) { String s = k.next(); m.put(s, d.getString(s)); } page = "const LANG = " + JSONObject.quote(l) + ", DICT = " + d + ";"; Say.use(l, m);
        } catch (Exception e) { page = null; Say.use(Say.OWN, null); }
    }
    /** dict.js for the page; null: the one in the package will do. */
    static String page() { return page; }
}
