// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.PendingIntent;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** Frees the phone from pictures that are already on the NAS or in Immich. Every one is compared by its checksum first, and Android itself asks before removing. */
final class Free {
    private static final class Item { Uri uri; long size, mtime; String twin, mark; }
    static final AtomicBoolean running = new AtomicBoolean();
    static volatile boolean stop;
    private static volatile int done, total, missing; private static volatile long bytes; private static volatile String name = "", error = "", stage = "";
    private static final List<Item> found = Collections.synchronizedList(new ArrayList<Item>());
    private static List<Item> asked; private static volatile Syno nas; private static volatile boolean immich;

    static JSONObject json() throws JSONException { return new JSONObject().put("running", running.get()).put("stage", stage).put("done", done).put("total", total).put("n", found.size()).put("bytes", bytes).put("missing", missing).put("name", name).put("error", error).put("im", immich).put("can", Build.VERSION.SDK_INT >= 30); }

    static void scan(final Context c, final Syno s, final int days, final boolean camera, final boolean im) {
        if (!running.compareAndSet(false, true)) return;
        stop = false; done = total = missing = 0; bytes = 0; name = error = ""; stage = "index"; found.clear(); TransferService.start(c); Transfers.ping(true);
        new Thread() { public void run() { try { look(c, s, days, camera, im); } catch (Throwable e) { if (!stop) error = "GEO".equals(e.getMessage()) ? "geo" : "PERMISSION".equals(e.getMessage()) ? "permission" : Errors.of(e); } finally { stage = ""; name = ""; running.set(false); Transfers.ping(true); } } }.start();
    }
    private static void look(final Context c, Syno s, int days, boolean camera, boolean im) throws IOException {
        if (!Backup.allowed(c)) throw new IOException("PERMISSION");
        // Without it Android hides where a picture was taken, and a stripped copy would pass for a whole one.
        if (c.checkSelfPermission("android.permission.ACCESS_MEDIA_LOCATION") != 0) throw new IOException("GEO");
        Syno.Progress go = new Syno.Progress() { public void at(long d) throws IOException { if (stop) throw new Syno.Halt(); Transfers.ping(false); } };
        nas = s; immich = im; final Immich to = im ? s.im() : null; final Map<String, Item> asking = new LinkedHashMap<String, Item>(); Twin t = new Twin(s); if (!im) { boolean team = Backup.prefs(c).getBoolean("team", false); String own = Backup.prefs(c).getString("nas", "").equals(new Store(c).currentId()) ? Backup.prefs(c).getString("dest", "") : ""; try { t.index("/home/Photos", go); } catch (Syno.ApiError e) { if (!team && own.isEmpty()) throw e; } if (team) t.index("/photo", go); if (!own.isEmpty() && !(own + "/").startsWith("/home/Photos/") && !(team && (own + "/").startsWith("/photo/"))) t.index(own, go); // where the shared space keeps its pictures
        }
         stage = "check";
        Cursor q = c.getContentResolver().query(Uri.parse("content://media/external/file"), new String[] { "_id", "_display_name", "_size", "date_modified", "media_type" },
            "media_type IN (1,3) AND date_added<?" + (camera ? " AND relative_path LIKE 'DCIM/%'" : ""), new String[] { String.valueOf(System.currentTimeMillis() / 1000 - days * 86400L) }, "date_added ASC");
        try {
            total = q == null ? 0 : q.getCount();
            while (q != null && q.moveToNext()) {
                if (stop) return;
                final Item i = new Item(); i.uri = ContentUris.withAppendedId(Uri.parse("content://media/external/" + (q.getInt(4) == 3 ? "video" : "images") + "/media"), q.getLong(0)); i.size = q.getLong(2); i.mtime = q.getLong(3); name = String.valueOf(q.getString(1));
                Syno.Source src = new Syno.Source() { public InputStream open() throws IOException {
                    try { InputStream in = c.getContentResolver().openInputStream(i.uri.buildUpon().appendQueryParameter("requireOriginal", "1").build()); if (in == null) throw new FileNotFoundException(); return in; }
                    catch (RuntimeException e) { throw new FileNotFoundException(); }
                } };
                if (im) { // asked by the hundred: a question for each would take hours
                    String sum = null; try { sum = Immich.sha1(src, i.size, go); } catch (FileNotFoundException e) { } catch (Syno.SizeError e) { }
                    if (sum == null || i.size <= 0) missing++; else { if (asking.containsKey(sum)) settle(to, asking); i.twin = sum; asking.put(sum, i); if (asking.size() >= 100) settle(to, asking); } done++; Transfers.ping(false); continue;
                }
                String twin = null; try { twin = t.find(name, i.size, src, go); } catch (FileNotFoundException e) { } catch (Syno.ApiError e) { if (e.code < 400) throw e; }
                if (twin != null) { i.twin = twin; i.mark = t.mark(twin); found.add(i); bytes += i.size; } else missing++;
                done++; Transfers.ping(false);
            }
            if (!asking.isEmpty()) settle(to, asking);
        } finally { if (q != null) q.close(); }
    }
    private static void settle(Immich to, Map<String, Item> l) throws IOException { Set<String> ok = to.safe(l.keySet()).keySet(); for (Map.Entry<String, Item> e : l.entrySet()) if (ok.contains(e.getKey())) { found.add(e.getValue()); bytes += e.getValue().size; } else missing++; l.clear(); }
    private static Set<String> there(Immich to, List<Item> all) throws IOException { Map<String, Long> size = new HashMap<String, Long>(), ask = new LinkedHashMap<String, Long>(); for (Item i : all) size.put(i.twin, i.size); Map<String, String> ids = to.safe(size.keySet()); for (Map.Entry<String, String> e : ids.entrySet()) ask.put(e.getValue(), size.get(e.getKey())); Set<String> ok = to.whole(ask), r = new HashSet<String>(); for (Map.Entry<String, String> e : ids.entrySet()) if (ok.contains(e.getValue())) r.add(e.getKey()); return r; }
    /** Asks Android to remove the next lot. Files changed since the check, here or on the NAS, are left alone; without the NAS nothing is removed. */
    static PendingIntent request(Context c, boolean trash) throws Exception {
        if (Build.VERSION.SDK_INT < 30 || running.get()) return null;
        asked = new ArrayList<Item>(); List<Uri> u = new ArrayList<Uri>(); List<Item> all; synchronized (found) { all = new ArrayList<Item>(found); }
        if (all.size() > 1000) all = all.subList(0, 1000); Map<String, String> want = new HashMap<String, String>(); for (Item i : all) want.put(i.twin, i.mark); Set<String> safe = immich ? there(nas.im(), all) : Twin.still(nas, want);
        for (Item i : all) {
            if (!safe.contains(i.twin)) { found.remove(i); bytes -= i.size; missing++; continue; }
            Cursor q = null; boolean same = false;
            try { q = c.getContentResolver().query(i.uri, new String[] { "_size", "date_modified" }, null, null, null); same = q != null && q.moveToFirst() && q.getLong(0) == i.size && q.getLong(1) == i.mtime; } catch (RuntimeException e) { } finally { if (q != null) q.close(); }
            if (same) { asked.add(i); u.add(i.uri); } else { found.remove(i); bytes -= i.size; }
        }
        if (u.isEmpty()) return null;
        return (PendingIntent) (trash ? MediaStore.class.getMethod("createTrashRequest", ContentResolver.class, Collection.class, boolean.class).invoke(null, c.getContentResolver(), u, true)
            : MediaStore.class.getMethod("createDeleteRequest", ContentResolver.class, Collection.class).invoke(null, c.getContentResolver(), u));
    }
    /** Android has removed the lot. Returns how many are still to go. */
    static JSONObject removed() throws JSONException {
        long z = 0; int n = 0; List<Item> l = asked; asked = null; if (l != null) for (Item i : l) if (found.remove(i)) { n++; z += i.size; } bytes -= z;
        return new JSONObject().put("n", n).put("bytes", z).put("left", found.size());
    }
}
