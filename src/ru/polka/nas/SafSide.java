// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;

/** The phone end of a pair: a folder the person gave access to through the system picker. */
final class SafSide implements Pair.Side {
    private static final String[] COLS = { "document_id", "_display_name", "mime_type", "_size", "last_modified" }; private static final String DIR = DocumentsContract.Document.MIME_TYPE_DIR;
    private final ContentResolver r; private final Uri tree; private final String top; private final File safe; private final Syno.Progress pr; private final Map<String, String> ids = new HashMap<String, String>(), dirs = new HashMap<String, String>();
    SafSide(Context c, Uri tree, File safe, Syno.Progress pr) { r = c.getContentResolver(); this.tree = tree; this.safe = safe; this.pr = pr; top = DocumentsContract.getTreeDocumentId(tree); dirs.put("", top); }
    private Uri uri(String id) { return DocumentsContract.buildDocumentUriUsingTree(tree, id); }
    public Map<String, Pair.Meta> list() throws IOException { ids.clear(); dirs.clear(); dirs.put("", top); Map<String, Pair.Meta> m = new HashMap<String, Pair.Meta>(); walk(top, "", m); return m; }
    /** A cloud folder may come half read or with an error instead of its files; taken at its word, it would look as if they had been removed. */
    private static void whole(Cursor c) throws IOException { android.os.Bundle b = c.getExtras(); if (b != null && (b.getBoolean("loading", false) || b.getString("error") != null)) throw new IOException("FOLDER"); }
    private void walk(String id, String rel, Map<String, Pair.Meta> m) throws IOException {
        pr.at(0); Cursor c; try { c = r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), COLS, null, null, null); } catch (RuntimeException e) { throw new IOException("FOLDER"); } if (c == null) throw new IOException("FOLDER"); List<String[]> sub = new ArrayList<String[]>();
        try { whole(c);
            while (c.moveToNext()) { String n = c.getString(1); if (n == null || n.indexOf('/') >= 0) continue; String k = rel.length() > 0 ? rel + "/" + n : n; if (Pair.skip(k)) continue; if (DIR.equals(c.getString(2))) { dirs.put(k, c.getString(0)); sub.add(new String[] { c.getString(0), k }); } else { ids.put(k, c.getString(0)); m.put(k, new Pair.Meta(c.getLong(3), c.getLong(4))); } } } finally { c.close(); }
        for (String[] s : sub) walk(s[0], s[1], m);
    }
    public Pair.Meta stat(String k) throws IOException { String id = ids.get(k); if (id == null) { String p = parent(k), d = dirs.get(p); if (d == null) return null; id = child(d, name(k), false); if (id == null) return null; ids.put(k, id); } return meta(id); }
    private Pair.Meta meta(String id) { Cursor c = null; try { c = r.query(uri(id), COLS, null, null, null); return c != null && c.moveToFirst() ? new Pair.Meta(c.getLong(3), c.getLong(4)) : null; } catch (RuntimeException e) { return null; } finally { if (c != null) c.close(); } }
    private String child(String dir, String n, boolean folder) throws IOException { Cursor c; try { c = r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir), COLS, null, null, null); } catch (RuntimeException e) { throw new IOException("FOLDER"); } if (c == null) throw new IOException("FOLDER"); try { whole(c); while (c.moveToNext()) if (n.equals(c.getString(1)) && DIR.equals(c.getString(2)) == folder) return c.getString(0); return null; } finally { c.close(); } }
    public void get(String k, File to) throws IOException { InputStream i = null; try { i = r.openInputStream(uri(ids.get(k))); } catch (RuntimeException e) { } if (i == null) throw new FileNotFoundException(); copy(i, new FileOutputStream(to)); }
    public String md5(final String k, File tmp) throws IOException { get(k, tmp); return Pair.md5(tmp); }
    private void copy(InputStream i, OutputStream o) throws IOException { try { try { byte[] b = new byte[65536]; int n; long d = 0; while ((n = i.read(b)) > 0) { o.write(b, 0, n); pr.at(d += n); } } finally { o.close(); } } finally { i.close(); } }
    /** Written beside under a temporary name and renamed at the end, so a cut never leaves half a file. */
    public Pair.Meta put(String k, File from, long mtime, boolean over) throws IOException {
        String d = folder(parent(k)), n = name(k); Uri t; try { t = DocumentsContract.createDocument(r, uri(d), "application/octet-stream", n + ".polka-part"); } catch (RuntimeException e) { throw new IOException("NAME"); } if (t == null) throw new IOException("NAME"); boolean ok = false;
        try { OutputStream o = r.openOutputStream(t); if (o == null) throw new IOException("FOLDER"); copy(new FileInputStream(from), o); Uri u; try { u = DocumentsContract.renameDocument(r, t, n); } catch (RuntimeException e) { throw new IOException("NAME"); } if (u == null) u = t; ok = true; String id = DocumentsContract.getDocumentId(u); ids.put(k, id); return meta(id); }
        catch (SecurityException e) { throw new IOException("FOLDER"); }
        finally { if (!ok) try { DocumentsContract.deleteDocument(r, t); } catch (Exception e) { } }
    }
    private String folder(String p) throws IOException { String id = dirs.get(p); if (id != null) return id; String up = folder(parent(p)); id = child(up, name(p), true); if (id == null) { Uri u; try { u = DocumentsContract.createDocument(r, uri(up), DIR, name(p)); } catch (RuntimeException e) { throw new IOException("NAME"); } if (u == null) throw new IOException("NAME"); id = DocumentsContract.getDocumentId(u); } dirs.put(p, id); return id; }
    public void aside(String k) throws IOException {
        File f = new File(safe, k); f.getParentFile().mkdirs(); for (int i = 2; f.exists(); i++) f = new File(safe, i + "/" + k); f.getParentFile().mkdirs(); get(k, f); Pair.Meta m = stat(k); if (m == null || m.size != f.length()) { f.delete(); throw new FileNotFoundException(); }
        boolean gone; try { gone = DocumentsContract.deleteDocument(r, uri(ids.get(k))); } catch (RuntimeException e) { throw new IOException("FOLDER"); } if (!gone) throw new IOException("FOLDER"); ids.remove(k);
    }
    private static String parent(String k) { int c = k.lastIndexOf('/'); return c < 0 ? "" : k.substring(0, c); }
    private static String name(String k) { return k.substring(k.lastIndexOf('/') + 1); }
}
