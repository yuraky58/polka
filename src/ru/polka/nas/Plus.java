// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Calls of the page that came with version 6. Everything here works from any thread and without the screen. */
final class Plus {
    static final Object NO = new Object();
    static Object call(Context c, Store store, Syno s, String m, JSONObject a) throws Exception {
        String nas = store.currentId();
        if (m.equals("arc")) { JSONObject r = s.arc(a.getString("path"), a.isNull("body") ? null : a.getString("body")); if (a.getString("path").equals("getFanCurves.cgi")) { StatusWidget.prefs(c).edit().remove("nofan:" + nas).apply(); StatusWidget.fans(c, nas, Face.fans(r)); } else if (a.getString("path").equals("loaderUpdate.cgi?action=status")) Loader.seen(c, nas, s, r); return r; }
        if (m.equals("rr")) { JSONObject r = Rr.run(s, a, nas); if (a.getString("op").equals("state")) Loader.seen(c, nas, s, Rr.status(r)); return r; }
        if (m.equals("arcLook")) return look(c, a.getString("model"), a.optString("kind"), a.optBoolean("force"));
        if (m.equals("arcMark")) { SharedPreferences p = WatchJob.prefs(c); if (a.isNull("loader") && a.isNull("control")) p.edit().remove("arc:" + nas).apply(); else { p.edit().putString("arc:" + nas, a.toString()).apply(); WatchJob.told(c, nas, Arc.news(a, a.optString("newLoader"), a.optString("newControl"))); } return null; }
        if (m.equals("arcSave")) { Transfers.T t = new Transfers.T(); t.kind = "down"; t.api = s; t.name = a.getString("name"); t.cgi = a.getString("path"); t.path = t.cgi.startsWith("rr:") ? "RR Manager" : "ARC Control"; t.size = -1; Transfers.add(c, t); return null; }
        if (m.equals("cams")) return new JSONObject().put("list", s.has(Cams.CAM) ? Cams.list(s) : new JSONArray()).put("mute", new JSONArray(Motion.mute(c, nas))).put("blind", WatchJob.prefs(c).getBoolean("camno:" + nas, false));
        if (m.equals("camCan")) return Cams.can(s, a.getInt("id"));
        if (m.equals("camMove")) { Cams.move(s, a.getInt("id"), a.getString("way"), a.getBoolean("on")); return null; }
        if (m.equals("camSpot")) { Cams.spot(s, a.getInt("id"), a.getInt("spot")); return null; }
        if (m.equals("voice")) return Voice.last;
        if (m.equals("exif")) return exif(s, a.getString("path"));
        if (m.equals("frame")) { Pics.frame(c, s, new File(c.getCacheDir(), "thumbs"), a.isNull("space") ? null : a.getString("space"), a.getString("key"), a.getString("id"), a.optInt("any"), a.optLong("size")); return null; }
        if (m.equals("full")) return Full.get(c, nas, s, a);
        if (m.equals("fullStop")) { Full.stop(); return null; }
        if (m.equals("frames")) return new JSONObject().put("made", Pics.made).put("whole", Pics.whole).put("failed", Pics.failed).put("why", Pics.why);
        if (m.equals("camLive")) { if (a.has("q")) Cams.Live.choose(a.getInt("id"), a.getInt("q")); return Cams.Live.state(a.getInt("id")).put("sound", Heard.state(a.getInt("id"))); }
        if (m.equals("camSound")) { Heard.set(c, s, a.getInt("id"), a.getBoolean("on")); return null; }
        if (m.equals("camRecs")) return Cams.records(s, a.getInt("id"), a.getLong("from"), a.getLong("to"), TimeZone.getDefault());
        if (m.equals("camMute")) { Motion.mute(c, nas, a.getInt("id"), a.getBoolean("off")); return null; }
        if (m.equals("camSave")) { Transfers.T t = new Transfers.T(); t.kind = "down"; t.api = s; t.name = a.getString("name"); t.cam = a.getJSONObject("what"); t.path = "Surveillance Station"; t.size = -1; Transfers.add(c, t); return null; }
        if (m.equals("exec")) return Shade.exec(c, nas, a.getInt("port"), a.getString("cmd"), a.getBoolean("root"), a.isNull("pass") ? null : a.getString("pass"), a.isNull("trust") ? null : a.getString("trust"), 120);
        if (m.equals("sshOwn")) return Shade.key(c, nas, a.getString("op"), a.optInt("port", 22), a.isNull("pass") ? null : a.getString("pass"), a.isNull("trust") ? null : a.getString("trust"));
        if (m.equals("shade")) { SharedPreferences p = Shade.prefs(c); if (a.has("k")) { if (a.isNull("v")) p.edit().remove(a.getString("k")).commit(); else p.edit().putString(a.getString("k"), a.getJSONObject("v").put("nas", nas).toString()).commit(); } return new JSONObject().put("copy", new JSONObject(p.getString("copy", "{}"))).put("cmd", new JSONObject(p.getString("cmd", "{}"))); }
        if (m.equals("past")) { JSONArray l = new JSONArray(); for (JSONObject o : Past.read(Past.file(c.getFilesDir(), nas))) l.put(o); return l; }
        if (m.equals("md5")) return s.md5(a.getString("path"));
        if (m.equals("pairs")) return Pairs.json(c);
        if (m.equals("pairAdd")) {
            JSONArray l = Pairs.list(c); for (int i = 0; i < l.length(); i++) { JSONObject o = l.getJSONObject(i); String x = o.getString("path") + "/", y = a.getString("path") + "/"; if (o.getString("nas").equals(nas) && o.getString("tree").equals(a.getString("tree")) || o.getString("nas").equals(nas) && (x.startsWith(y) || y.startsWith(x)) && (o.getString("mode").equals("both") || a.getString("mode").equals("both"))) throw new IOException("PAIRED"); }
            if (a.getString("path").lastIndexOf('/') > 0) NasSide.mkdir(s, a.getString("path")); JSONObject o = new JSONObject().put("id", UUID.randomUUID().toString()).put("nas", nas).put("on", true); for (String k : new String[] { "tree", "name", "path", "mode" }) o.put(k, a.getString(k)); o.put("wifi", a.optBoolean("wifi", true)); Pairs.put(c, o, true); Pairs.inApp(c, o.getString("id"), false); return Pairs.json(c);
        }
        if (m.equals("pairSet")) { JSONObject o = Pairs.find(c, a.getString("id")); if (o != null) { if (a.has("on")) o.put("on", a.getBoolean("on")); if (a.has("wifi")) o.put("wifi", a.getBoolean("wifi")); Pairs.put(c, o, false); } return Pairs.json(c); }
        if (m.equals("pairRemove")) { Pairs.remove(c, a.getString("id")); return Pairs.json(c); }
        if (m.equals("pairRun")) { Pairs.inApp(c, a.getString("id"), a.optBoolean("sure")); return null; }
        if (m.equals("pairStop")) { Pairs.stop = true; return null; }
        if (m.equals("phoneNew")) return Pics.recent(c, a.getInt("days"));
        if (m.equals("tvs")) return tvs();
        if (m.equals("castShow")) return cast(c, s, a);
        if (m.equals("castPause")) { Dlna.pause(a.getString("control"), a.getBoolean("on")); return null; }
        if (m.equals("castStop")) { Stream.unshare(); boolean was = Cast.stop(); if (!was && !a.isNull("control")) Dlna.stop(a.getString("control")); return null; }
        if (m.equals("photoEdit")) return edit(c, s, a);
        return NO;
    }
    /** Asked from GitHub at most every six hours, unless the person wants it now. */
    static JSONObject look(Context c, String model, String kind, boolean force) throws Exception {
        SharedPreferences p = c.getSharedPreferences("arc", Context.MODE_PRIVATE); JSONObject was = null; try { was = new JSONObject(p.getString("look", "")); } catch (JSONException e) { } if (was != null && (!was.optString("model").equals(model) || !was.optString("kind").equals(kind))) was = null;
        if (!force && was != null && Math.abs(System.currentTimeMillis() - was.optLong("at")) < 6 * 3600000L && !was.has("tableError")) return was;
        JSONObject o = Arc.look(model, kind); if (was != null && o.has("tableError") && was.has("builds")) o.put("builds", was.get("builds")).put("table", was.opt("table")).put("platform", was.optString("platform")); p.edit().putString("look", o.toString()).apply(); return o;
    }
    private static JSONObject cast(Context c, Syno s, JSONObject a) throws Exception {
        JSONObject o = a.getJSONObject("item"); String host = a.getString("host"), name = o.getString("name"), url; boolean video = a.getBoolean("video"); InetAddress me = Dlna.mine(host); if (me.isAnyLocalAddress() || me.isLoopbackAddress() && !host.startsWith("127.")) throw new IOException("LAN"); Stream.Entry e = new Stream.Entry(); e.api = s;
        if (o.has("phone")) { if (video) throw new IOException("NOTV"); File f = new File(new File(c.getCacheDir(), "thumbs"), "cast" + o.getLong("phone")); f.getParentFile().mkdirs(); Pics.copy(new ByteArrayInputStream(Pics.phone(c, o.getLong("phone"), false, 1920)), new FileOutputStream(f)); e.file = f; }
        else if (video) { e.size = o.optLong("size"); e.ver = 2; if (o.has("space")) { e.name = o.getString("space") + ".Download"; e.ver = 1; if (Immich.SPACE.equals(o.getString("space"))) { e.name = "IMMICH.Play"; e.size = 0; } e.params = Syno.photoParams(o.optString("unit"), o.optString("key")); } else { e.name = "SYNO.FileStation.Download"; e.params = Syno.fileParams(o.getString("path")); } }
        else e.file = still(c, s, o.has("space") ? o.getString("space") : null, o.has("space") ? "xl" : "large", o.has("space") ? o.optString("key") : a.optString("time"), o.has("space") ? o.optString("unit") : o.getString("path"));
        e.mime = video ? OpenProvider.mime(name) : "image/jpeg"; if (video && (!e.mime.startsWith("video") || "IMMICH.Play".equals(e.name))) e.mime = "video/mp4"; url = Stream.share(e, video ? Transfers.clean(name) : "photo.jpg", me, InetAddress.getByName(host)); TransferService.start(c); tell(a.optString("control"), host, url, name, e); return new JSONObject().put("ok", true);
    }
    /** First as galleries do it, then the older way. A TV may agree to everything and show nothing, so what counts is whether it came for the file. */
    private static void tell(String control, String host, String url, String name, Stream.Entry e) throws Exception {
        IOException why = null; try { if (Cast.show(host, url, name, e.mime) && came(e, 6000)) return; } catch (IOException x) { why = x; if (control.isEmpty()) throw x; }
        if (control.isEmpty()) throw new IOException("TVAWAY");
        Dlna.show(control, url, name, e.mime); if (came(e, 6000)) return;
        try { Dlna.stop(control); } catch (IOException x) { /* there was nothing to stop */ } Dlna.show(control, url, name, e.mime); if (!came(e, 6000)) throw why != null && "CASTFILE".equals(why.getMessage()) ? why : new IOException("TVAWAY");
    }
    private static boolean came(Stream.Entry e, int ms) throws InterruptedException { for (int i = 0; e.asked == 0 && i < ms; i += 100) Thread.sleep(100); return e.asked > 0; }
    /** Both kinds of TVs, each once. */
    private static JSONArray tvs() throws Exception {
        Cast.anew(); final List<String[]> l = Collections.synchronizedList(new ArrayList<String[]>()); Thread t = new Thread() { public void run() { try { l.addAll(Cast.find(4000, null)); } catch (IOException e) { } } }; t.start();
        Map<String, JSONObject> r = new LinkedHashMap<String, JSONObject>(); IOException bad = null; try { for (Dlna.Tv x : Dlna.find(4500, null)) r.put(x.host + (r.containsKey(x.host) ? x.control : ""), new JSONObject().put("name", x.name).put("control", x.control).put("host", x.host)); } catch (IOException e) { bad = e; }
        t.join(3000); for (String[] x : new ArrayList<String[]>(l)) if (!r.containsKey(x[0])) r.put(x[0], new JSONObject().put("name", x[1]).put("host", x[0]).put("control", "")); if (r.isEmpty() && bad != null) throw bad; return new JSONArray(r.values());
    }
    /** What the camera has written into the beginning of a picture. The rest of the file is not asked for. */
    private static JSONObject exif(Syno s, String path) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); java.net.HttpURLConnection c = s.open("SYNO.FileStation.Download", 2, "download", Syno.fileParams(path), "bytes=0-393215"); try { InputStream in = c.getInputStream(); byte[] b = new byte[32768]; int n; while (o.size() < 393216 && (n = in.read(b)) > 0) o.write(b, 0, n); } finally { c.disconnect(); }
        JSONObject r = new JSONObject(); android.media.ExifInterface x; try { x = android.media.ExifInterface.class.getConstructor(InputStream.class).newInstance(new ByteArrayInputStream(o.toByteArray())); } catch (Exception e) { return r; } // API 24
        for (String[] k : new String[][] { { "taken", "DateTimeOriginal", "DateTime" }, { "make", "Make" }, { "model", "Model" }, { "lens", "LensModel" }, { "f", "FNumber" }, { "time", "ExposureTime" }, { "iso", "PhotographicSensitivity", "ISOSpeedRatings" }, { "focal", "FocalLength" }, { "w", "PixelXDimension", "ImageWidth" }, { "h", "PixelYDimension", "ImageLength" } }) for (int i = 1; i < k.length; i++) { String v = x.getAttribute(k[i]); if (v != null && v.trim().length() > 0 && !v.equals("0")) { r.put(k[0], v.trim()); break; } } return r;
    }
    /** The preview of the NAS or, when it has none, a picture made of the original. */
    static File still(Context c, Syno s, String space, String size, String key, String id) throws IOException {
        File dir = new File(c.getCacheDir(), "thumbs");
        try { return Thumbs.get(s, dir, space, size, key, id); } catch (IOException e) {
            File f = Thumbs.file(s, dir, space, size, key, id), t = File.createTempFile("orig", null, c.getCacheDir());
            try { fetch(s, space, id, key, t, 80000000L); dir.mkdirs(); Thumbs.write(f, new ByteArrayInputStream(Pics.jpeg(Pics.read(t, 2048), 88))); return f; } catch (OutOfMemoryError x) { throw new IOException("BIG"); } finally { t.delete(); } }
    }
    static void fetch(Syno s, String space, String id, String key, File to, final long max) throws IOException { OutputStream o = new FileOutputStream(to); Syno.Progress p = new Syno.Progress() { public void at(long d) throws IOException { if (d > max) throw new IOException("BIG"); } }; try { if (space == null) s.download(id, o, p); else s.downloadPhoto(space, id, key, o, p); } finally { o.close(); } }
    /** The changed copy goes beside the original, which stays as it was. */
    private static JSONObject edit(Context c, Syno s, JSONObject a) throws Exception {
        JSONObject o = a.getJSONObject("item"); JSONArray k = a.getJSONArray("cut"); double[] cut = { k.getDouble(0), k.getDouble(1), k.getDouble(2), k.getDouble(3) }; boolean photo = o.has("space"); String name = o.getString("name"); int d = name.lastIndexOf('.'); String made = Say.t("{0} (правка).jpg", (d > 0 ? name.substring(0, d) : name));
        File t = File.createTempFile("orig", null, c.getCacheDir()), r = File.createTempFile("edit", ".jpg", c.getCacheDir());
        try { fetch(s, photo ? o.getString("space") : null, photo ? o.optString("unit") : o.getString("path"), o.optString("key"), t, 200000000L); Pics.edit(t, a.getInt("turn"), cut, r); final File f = r; Syno.Source src = new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(f); } }; Syno.Progress p = new Syno.Progress() { public void at(long x) { } }; long mt = a.optLong("mtime");
            if (photo) s.uploadPhoto(o.getString("space"), made, r.length(), mt, "rename", src, p); else { String dir = o.getString("path"); dir = dir.substring(0, dir.lastIndexOf('/')); String stem = made.substring(0, made.length() - 5), n = made; for (int i = 2; !s.upload(dir, n, r.length(), mt, false, src, p); i++) { if (i > 50) throw new IOException("STORAGE"); n = stem + " " + i + ").jpg"; } made = n; }
            return new JSONObject().put("name", made); } finally { t.delete(); r.delete(); }
    }
}
