// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.*;
import android.graphics.Point;
import android.net.Uri;
import android.os.*;
import android.os.storage.StorageManager;
import android.provider.*;
import android.system.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Shows the NAS in the system Files app and in every "choose a file" window. Off until the person turns it on. Document id: NAS id | path. */
public class DocsProvider extends DocumentsProvider {
    static final String AUTH = "ru.polka.nas.docs";
    private static final String[] ROOT = { "root_id", "document_id", "title", "summary", "flags", "icon", "mime_types" }, DOC = { "document_id", "_display_name", "mime_type", "_size", "last_modified", "flags" };
    private Handler io;

    static void changed(Context c) { c.getContentResolver().notifyChange(DocumentsContract.buildRootsUri(AUTH), null); }
    private boolean on() { return getContext().getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("docs", false); }
    @Override public boolean onCreate() { HandlerThread t = new HandlerThread("docs"); t.start(); io = new Handler(t.getLooper()); return true; }
    private Syno nas(String id) throws FileNotFoundException {
        if (!on()) throw new FileNotFoundException(Say.t("Выключено в настройках Polka"));
        try { return new Store(getContext()).syno(id.substring(0, id.indexOf('|'))); } catch (IOException e) { throw new FileNotFoundException(Say.t("Войдите в Polka")); }
    }
    private static String path(String id) { return id.substring(id.indexOf('|') + 1); }
    private static String parent(String id) { return id.substring(0, id.lastIndexOf('/')); }
    private static String q(String p) { return JSONObject.quote(p).replace("\\/", "/"); }
    private static Map<String, String> map(String... a) { Map<String, String> m = new LinkedHashMap<String, String>(); for (int i = 0; i < a.length; i += 2) m.put(a[i], a[i + 1]); return m; }
    private static FileNotFoundException fail(Exception e) { return new FileNotFoundException("NAS: " + Errors.of(e)); }

    @Override public Cursor queryRoots(String[] pr) {
        MatrixCursor c = new MatrixCursor(pr != null ? pr : ROOT); if (!on()) return c;
        try {
            JSONArray l = new Store(getContext()).open();
            for (int i = 0; i < l.length(); i++) { JSONObject o = l.getJSONObject(i); if (!o.optBoolean("signed") || Pve.is(o.optString("url"))) continue; /* ANY: no files there */
                String n = o.optString("name").length() > 0 ? o.optString("name") : o.optString("model").length() > 0 ? o.optString("model") : "NAS";
                c.newRow().add("root_id", o.getString("id")).add("document_id", o.getString("id") + "|").add("title", n).add("summary", "Polka").add("icon", R.mipmap.ic).add("mime_types", "*/*")
                    .add("flags", DocumentsContract.Root.FLAG_SUPPORTS_CREATE | DocumentsContract.Root.FLAG_SUPPORTS_IS_CHILD); }
        } catch (JSONException e) { }
        return c;
    }
    private static void row(MatrixCursor c, String id, Mirror.Item i) {
        String mime = i.dir ? DocumentsContract.Document.MIME_TYPE_DIR : OpenProvider.mime(i.name); boolean share = path(id).lastIndexOf('/') <= 0;
        int f = i.dir ? (path(id).length() > 0 ? DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE : 0) : DocumentsContract.Document.FLAG_SUPPORTS_WRITE;
        if (!share) f |= DocumentsContract.Document.FLAG_SUPPORTS_DELETE | 64; // 64 = FLAG_SUPPORTS_RENAME
        if (mime.startsWith("image/") || mime.startsWith("video/")) f |= DocumentsContract.Document.FLAG_SUPPORTS_THUMBNAIL;
        c.newRow().add("document_id", id).add("_display_name", i.name).add("mime_type", mime).add("_size", i.dir ? null : i.size).add("last_modified", i.mtime * 1000).add("flags", f);
    }
    private Mirror.Item info(String id) throws FileNotFoundException {
        if (path(id).length() == 0) { nas(id); Mirror.Item i = new Mirror.Item(); i.name = "NAS"; i.dir = true; return i; }
        try { JSONArray a = nas(id).call("SYNO.FileStation.List", 2, "getinfo", map("path", "[" + q(path(id)) + "]", "additional", "[\"size\",\"time\"]")).getJSONArray("files"); JSONObject o = a.getJSONObject(0); if (!o.has("isdir")) throw new FileNotFoundException(); Mirror.Item i = Offline.item(o); File own = Edits.pending(getContext(), id.substring(0, id.indexOf('|')), path(id)); if (own != null) { i.size = own.length(); i.mtime = own.lastModified() / 1000; } return i; }
        catch (FileNotFoundException e) { throw e; } catch (Exception e) { throw fail(e); }
    }
    @Override public Cursor queryDocument(String id, String[] pr) throws FileNotFoundException { MatrixCursor c = new MatrixCursor(pr != null ? pr : DOC); row(c, id, info(id)); return c; }
    @Override public Cursor queryChildDocuments(String id, String[] pr, String sort) throws FileNotFoundException {
        MatrixCursor c = new MatrixCursor(pr != null ? pr : DOC); Syno s = nas(id);
        try { for (Mirror.Item i : Offline.listing(s, path(id))) row(c, id + "/" + i.name, i); }
        catch (IOException e) { Bundle b = new Bundle(); b.putString(DocumentsContract.EXTRA_ERROR, Say.t("NAS не ответил. Откройте папку ещё раз.")); c.setExtras(b); }
        c.setNotificationUri(getContext().getContentResolver(), DocumentsContract.buildChildDocumentsUri(AUTH, id)); return c;
    }
    private void touched(String dir) { getContext().getContentResolver().notifyChange(DocumentsContract.buildChildDocumentsUri(AUTH, dir), null); }
    @Override public boolean isChildDocument(String p, String d) { return d.equals(p) || d.startsWith(p.endsWith("|") ? p : p + "/"); }
    @Override public String getDocumentType(String id) throws FileNotFoundException { Mirror.Item i = info(id); return i.dir ? DocumentsContract.Document.MIME_TYPE_DIR : OpenProvider.mime(i.name); }

    @Override public ParcelFileDescriptor openDocument(final String id, String mode, CancellationSignal sg) throws FileNotFoundException {
        final Syno s = nas(id); final String path = path(id);
        if (!mode.contains("w")) {
            File own = Edits.pending(getContext(), id.substring(0, id.indexOf('|')), path); if (own != null) return ParcelFileDescriptor.open(own, ParcelFileDescriptor.MODE_READ_ONLY); // saved here, still on its way
            final long size = info(id).size; final RangeReader r = new RangeReader(s, path, size);
            ProxyFileDescriptorCallback cb = new ProxyFileDescriptorCallback() {
                @Override public long onGetSize() { return size; }
                @Override public int onRead(long at, int n, byte[] b) throws ErrnoException { try { return r.read(at, b, n); } catch (IOException e) { throw new ErrnoException("read", OsConstants.EIO); } }
                @Override public void onRelease() { r.close(); Looper.myLooper().quitSafely(); }
            };
            HandlerThread t = new HandlerThread("doc"); // a thread per file, so that one slow reader does not hold the others
            t.start();
            try { return (ParcelFileDescriptor) StorageManager.class.getMethod("openProxyFileDescriptor", int.class, ProxyFileDescriptorCallback.class, Handler.class).invoke(getContext().getSystemService(Context.STORAGE_SERVICE), ParcelFileDescriptor.MODE_READ_ONLY, cb, new Handler(t.getLooper())); }
            catch (Exception e) { t.quitSafely(); throw fail(e); }
        }
        // Written aside; when the other app closes it, the changes go the same way as those of "Edit" in Polka: kept until they are sent, never over somebody else's version.
        final Context c = getContext().getApplicationContext(); final String nas = id.substring(0, id.indexOf('|')); final File f = Edits.aside(c, path.substring(path.lastIndexOf('/') + 1));
        try {
            final long was = Edits.mtime(s, path); final String md5; File mine = Edits.pending(c, nas, path);
            if (mode.contains("t") || mode.equals("w")) { f.createNewFile(); md5 = mine == null ? "" : Edits.md5(mine); }
            else { OutputStream o = new FileOutputStream(f); if (mine != null) Pics.copy(new FileInputStream(mine), o); else try { s.download(path, o, new Syno.Progress() { public void at(long n) { } }); } finally { o.close(); } md5 = Edits.md5(f); }
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode), io, new ParcelFileDescriptor.OnCloseListener() { public void onClose(IOException e) {
                if (e != null) { Mirror.wipe(f.getParentFile()); return; } // the writer crashed: keep what is on the NAS
                new Thread() { public void run() { try { Edits.commit(c, nas, path, f, was, md5); Edits.check(c); touched(parent(id)); } catch (IOException x) { } } }.start();
            } });
        } catch (IOException e) { Mirror.wipe(f.getParentFile()); throw fail(e); }
    }
    @Override public AssetFileDescriptor openDocumentThumbnail(String id, Point hint, CancellationSignal sg) throws FileNotFoundException {
        try { File f = Thumbs.get(nas(id), new File(getContext().getCacheDir(), "thumbs"), null, "small", "docs", path(id)); return new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, f.length()); }
        catch (IOException e) { throw fail(e); }
    }
    @Override public String createDocument(String dir, String mime, String name) throws FileNotFoundException {
        Syno s = nas(dir); name = Transfers.clean(name); String p = path(dir); if (p.length() == 0) throw new FileNotFoundException(Say.t("Выберите общую папку"));
        try {
            Set<String> have = new HashSet<String>(); for (Mirror.Item i : Offline.listing(s, p)) have.add(i.name.toLowerCase(Locale.ROOT));
            String n = name; int dot = name.lastIndexOf('.'); for (int i = 1; have.contains(n.toLowerCase(Locale.ROOT)); i++) n = dot > 0 ? name.substring(0, dot) + " (" + i + ")" + name.substring(dot) : name + " (" + i + ")";
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) s.call("SYNO.FileStation.CreateFolder", 2, "create", map("folder_path", "[" + q(p) + "]", "name", "[" + q(n) + "]"));
            else s.upload(p, n, 0, 0, false, new Syno.Source() { public InputStream open() { return new ByteArrayInputStream(new byte[0]); } }, new Syno.Progress() { public void at(long d) { } });
            touched(dir); return dir + "/" + n;
        } catch (IOException e) { throw fail(e); }
    }
    @Override public void deleteDocument(String id) throws FileNotFoundException {
        if (path(id).lastIndexOf('/') <= 0) throw new FileNotFoundException(Say.t("Общую папку удалить нельзя"));
        try {
            new NasSide(nas(id), "", "", new Syno.Progress() { public void at(long d) { } }).job("SYNO.FileStation.Delete", 2, map("path", "[" + q(path(id)) + "]", "recursive", "true", "bin", "true")); // ANY: DSM has a bin of its own and does not know this word
            touched(parent(id));
        } catch (Exception e) { throw fail(e); }
    }
    @Override public String renameDocument(String id, String name) throws FileNotFoundException {
        name = Transfers.clean(name); try { nas(id).call("SYNO.FileStation.Rename", 2, "rename", map("path", "[" + q(path(id)) + "]", "name", "[" + q(name) + "]")); } catch (IOException e) { throw fail(e); }
        touched(parent(id)); return parent(id) + "/" + name;
    }
}
