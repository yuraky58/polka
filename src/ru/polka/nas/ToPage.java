// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import org.json.*;

/** What the page gets back from a call. It is put into a line of code, so a bare word would be taken for a name, the line would fail and the page would wait for ever. Pure Java. */
final class ToPage {
    static String json(Object r) { if (r == null || r == JSONObject.NULL) return "null"; if (r instanceof JSONObject || r instanceof JSONArray || r instanceof Boolean) return r.toString(); if (r instanceof Number) { double d = ((Number) r).doubleValue(); return Double.isNaN(d) || Double.isInfinite(d) ? "null" : r.toString(); } return JSONObject.quote(r.toString()); }
}
