// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.IOException;
import org.json.*;

/** The list of known holes: names, words and versions where they are closed. Nothing in it is ever run. One copy comes with the app, a newer one is taken from GitHub when the person has agreed to it. No Android classes. */
final class Threats {
    static String URL = "https://raw.githubusercontent.com/yuraky58/polka/main/assets/threats.json"; static final int MAX = 128 << 10;
    static JSONObject ask() throws IOException, JSONException { return read(new String(Arc.read(URL, MAX), "UTF-8")); }
    /** Only a list of the form that this version knows. */
    static JSONObject read(String s) throws IOException, JSONException {
        JSONObject o = new JSONObject(s); JSONArray l = o.optJSONArray("list"); if (o.optInt("v") != 1 || !o.optString("date").matches("20\\d\\d-[01]\\d-[0-3]\\d") || l == null || l.length() == 0 || l.length() > 200) throw new IOException("BADLIST");
        for (int i = 0; i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x == null || !x.optString("id").matches("[a-z0-9-]{1,40}") || !x.optString("lv").matches("bad|soso") || words(x, "ru") || words(x, "en") || x.optJSONArray("dsm") == null && x.optJSONArray("packs") == null) throw new IOException("BADLIST"); }
        return o;
    }
    private static boolean words(JSONObject x, String k) { JSONArray a = x.optJSONArray(k); return a == null || a.length() != 2 || a.optString(0).length() == 0 || a.optString(0).length() > 120 || a.optString(1).length() > 800; }
    /** The newer of the two; a kept copy that went bad is as if there were none. */
    static JSONObject newer(String own, String kept) throws IOException, JSONException { JSONObject a = read(own), b = null; if (kept != null) try { b = read(kept); } catch (IOException e) { } catch (JSONException e) { } return b != null && b.getString("date").compareTo(a.getString("date")) > 0 ? b : a; }
}
