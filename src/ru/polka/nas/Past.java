// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import org.json.*;

/** Temperatures and filled space over time, a line for each look. Kept on the phone. Pure Java. */
final class Past {
    static final long STEP = 30 * 60000L, FINE = 14 * 86400000L, KEEP = 400 * 86400000L;
    static File file(File dir, String nas) { return new File(new File(dir, "past"), nas.replaceAll("[^A-Za-z0-9-]", "_") + ".jsonl"); }
    static synchronized boolean add(File f, JSONObject st, long now) {
        try {
            List<JSONObject> l = read(f); long last = l.isEmpty() ? 0 : l.get(l.size() - 1).optLong("t"); if (now >= last && now - last < STEP) return false; if (now < last) { while (!l.isEmpty() && l.get(l.size() - 1).optLong("t") > now) l.remove(l.size() - 1); } // the clock was set back
            JSONObject d = new JSONObject(), v = new JSONObject(); JSONArray a = st.optJSONArray("disks"); for (int i = 0; a != null && i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x != null && x.optInt("temp") > 0) d.put(x.optString("name", x.optString("id")), x.optInt("temp")); }
            a = st.optJSONArray("volumes"); for (int i = 0; a != null && i < a.length(); i++) { JSONObject x = a.optJSONObject(i), z = x == null ? null : x.optJSONObject("size"); if (z != null && z.optLong("total") > 0) v.put(x.optString("vol_path", x.optString("id")), new JSONArray().put(z.optLong("used")).put(z.optLong("total"))); }
            if (d.length() == 0 && v.length() == 0) return false; l.add(new JSONObject().put("t", now).put("d", d).put("v", v)); List<JSONObject> k = thin(l, now); f.getParentFile().mkdirs();
            if (k.size() == l.size() && f.exists() && now >= last) { OutputStream o = new FileOutputStream(f, true); try { o.write((l.get(l.size() - 1) + "\n").getBytes("UTF-8")); } finally { o.close(); } }
            else { File t = new File(f.getPath() + ".new"); OutputStream o = new BufferedOutputStream(new FileOutputStream(t)); try { for (JSONObject x : k) o.write((x + "\n").getBytes("UTF-8")); } finally { o.close(); } if (!t.renameTo(f)) { f.delete(); t.renameTo(f); } }
            return true;
        } catch (IOException e) { return false; } catch (JSONException e) { return false; }
    }
    /** Two weeks in full, one line a day before that. */
    static List<JSONObject> thin(List<JSONObject> l, long now) { List<JSONObject> r = new ArrayList<JSONObject>(); long day = -1; for (JSONObject x : l) { long t = x.optLong("t"); if (now - t > KEEP) continue; if (now - t <= FINE) { r.add(x); continue; } if (t / 86400000L != day) { day = t / 86400000L; r.add(x); } } return r; }
    static List<JSONObject> read(File f) throws IOException {
        List<JSONObject> l = new ArrayList<JSONObject>(); if (!f.isFile()) return l; BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        try { String s; while ((s = r.readLine()) != null) try { l.add(new JSONObject(s)); } catch (JSONException e) { /* a line cut by a power loss */ } } finally { r.close(); } return l;
    }
}
