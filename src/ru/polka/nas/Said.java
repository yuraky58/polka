// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import org.json.*;

/** What the notifications about a NAS have said: they are easily swiped away. The last two hundred, on the phone only. Pure Java. */
final class Said {
    static final int KEEP = 200;
    static File file(File dir, String nas) { return new File(new File(dir, "said"), nas.replaceAll("[^A-Za-z0-9-]", "_") + ".jsonl"); }
    static synchronized void add(File f, List<String> lines, String kind, long now) {
        if (lines.isEmpty()) return;
        try { List<JSONObject> l = Past.read(f); l.add(new JSONObject().put("t", now).put("k", kind).put("l", new JSONArray(lines))); if (l.size() > KEEP) l = l.subList(l.size() - KEEP, l.size()); f.getParentFile().mkdirs(); File t = new File(f.getPath() + ".new"); OutputStream o = new BufferedOutputStream(new FileOutputStream(t)); try { for (JSONObject x : l) o.write((x + "\n").getBytes("UTF-8")); } finally { o.close(); } if (!t.renameTo(f)) { f.delete(); t.renameTo(f); }
        } catch (IOException e) { /* no room: the notification itself has been shown */ } catch (JSONException e) { }
    }
    /** The newest first. */
    static synchronized JSONArray read(File f) throws IOException { List<JSONObject> l = Past.read(f); Collections.reverse(l); return new JSONArray(l); }
    static synchronized void forget(File f) { f.delete(); }
}
