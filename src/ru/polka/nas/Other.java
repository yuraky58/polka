// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.IOException;
import java.util.*;
import org.json.*;

/** ANY: a source that is not DSM. Whatever it does not know how to do it refuses by itself, so nothing meant for DSM is ever sent to it. Pure Java. */
abstract class Other extends Syno {
    /** at: only for the parent, which must be given something like an address; nothing is ever sent there. */
    Other(String at, String user, String pass) throws IOException { super(at, user, pass, null, null); }
    static boolean is(String url) { return Any.is(url) || Pve.is(url); }
    /** Does it keep files that Polka can open? */
    abstract boolean files();
    /** What is wrong there now, key by key as in Health. Throws only when the whole source is out of reach. */
    abstract void ills(Look w) throws IOException;

    /** One look in the background: what was found, what was known before, and the small notes from one look to the next. */
    abstract static class Look {
        final Map<String, String> now; final Set<String> before;
        Look(Map<String, String> now, Set<String> before) { this.now = now; this.before = before; }
        abstract boolean want(String what); abstract String get(String k); abstract void put(String k, String v);
        /** This part was not learnt: what was said about it stays said. */
        abstract void missed(String part, Exception e);
        void stay(String... pre) { for (String b : before) for (String k : pre) if (b.startsWith(k)) now.put(b, b); }
    }

    @Override public JSONObject call(String api, int ver, String method, Map<String, String> p) throws IOException { throw new ApiError(102, api); }
    @Override public java.net.HttpURLConnection open(String api, int ver, String method, Map<String, String> p, String range) throws IOException { throw new ApiError(102, api); }
    @Override public boolean upload(String folder, String name, long size, long mtime, boolean overwrite, Source src, Progress pr) throws IOException { throw new ApiError(102, "SYNO.FileStation.Upload"); }
    @Override String slice(String folder, String name, long size, long mtime, String tmp, byte[] b, int n, boolean last, Progress pr) throws IOException { throw new ApiError(102, "SYNO.FileStation.Upload"); }
    @Override public String md5(String path) throws IOException { throw new ApiError(102, "SYNO.FileStation.MD5"); }
    @Override public synchronized String login(String otp) throws IOException { hello(); return null; }
    @Override public void checkHome() { } @Override public boolean better() { return false; } @Override public boolean relayed() { return false; } @Override public String via() { return "main"; } @Override public boolean due() { return false; }
    @Override boolean secure() { return true; } @Override public boolean has(String api) { return false; } @Override public int max(String api, int want) { return 0; } @Override public void ready(String at) { }
    @Override public JSONObject callSafe(String api, int ver, String method, Map<String, String> p) throws IOException { return call(api, ver, method, p); } @Override public String text(String api, int ver, String method, Map<String, String> p) throws IOException { throw new ApiError(102, api); }
    @Override public JSONObject data(String api, int ver, String method, JSONObject d, boolean secret) throws IOException { throw new ApiError(102, api); }
}
