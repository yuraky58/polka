// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.io.*; import java.nio.file.*; import java.util.*; import org.json.*;
/** Files saved through the system Files app: the queue and the phone are stood in for by test/fake, the NAS by a map. */
public class EditsTest {
  static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  static class Nas extends Syno { final Map<String, byte[]> f = new TreeMap<>(); final Map<String, Long> t = new HashMap<>(); long clock = 1000; Nas() throws IOException { super("https://x", "u", "p", null, null); }
    void set(String p, String s) { f.put(p, s.getBytes()); t.put(p, clock += 10); } String get(String p) { return f.containsKey(p) ? new String(f.get(p)) : null; }
    @Override public JSONObject call(String api, int v, String m, Map<String, String> p) throws IOException { try { String k = new JSONArray(p.get("path")).getString(0); if (!f.containsKey(k)) throw new ApiError(408, api); return new JSONObject().put("files", new JSONArray().put(new JSONObject().put("isdir", false).put("name", k).put("additional", new JSONObject().put("size", f.get(k).length).put("time", new JSONObject().put("mtime", t.get(k)))))); } catch (JSONException e) { throw new IOException(e); } }
    @Override public boolean upload(String dir, String n, long z, long mt, boolean over, Source s, Progress pr) throws IOException { String k = dir + "/" + n; if (f.containsKey(k) && !over) return false; try (InputStream i = s.open()) { f.put(k, i.readAllBytes()); } t.put(k, clock += 10); return true; }
    @Override public String md5(String p) throws IOException { byte[] b = f.get(p); return Twin.md5(() -> new ByteArrayInputStream(b), b.length, d -> { }); } }
  static android.content.Context c; static Nas n; static final String P = "/doc/a.txt";
  /** One "open, write, close" of another app. With null it opens and closes without a word. */
  static class Open { final File f; final long was; final String md5; Open(boolean cut) throws IOException { f = Edits.aside(c, "a.txt"); was = Edits.mtime(n, P); File mine = Edits.pending(c, "id", P); if (cut) { f.createNewFile(); md5 = mine == null ? "" : Edits.md5(mine); } else { Files.write(f.toPath(), mine != null ? Files.readAllBytes(mine.toPath()) : n.f.get(P)); md5 = Edits.md5(f); } }
    void close(String s) throws IOException { if (s != null) Files.write(f.toPath(), s.getBytes()); Edits.commit(c, "id", P, f, was, md5); Edits.check(c); } }
  static void fresh(String s) throws IOException { c = new android.content.Context(Files.createTempDirectory("ed").toFile()); n = new Nas(); Store.s = n; Transfers.list.clear(); n.set(P, s); }
  public static void main(String[] a) throws Exception {
    fresh("one"); new Open(true).close("two"); ok(Edits.waiting(c, "id") == 1 && Edits.pending(c, "id", P) != null, "a saved file waits on the phone, not in the cache"); Transfers.go(c); ok(n.get(P).equals("two") && Edits.waiting(c, "id") == 0 && Edits.pending(c, "id", P) == null, "and reaches the NAS");
    fresh("one"); new Open(true).close(null); ok(n.get(P).equals("one") && Transfers.list.isEmpty(), "an empty file does not go over a good one"); new Open(false).close(null); ok(Transfers.list.isEmpty(), "opened and closed without changes: nothing is sent");
    fresh("one"); Open o = new Open(true); n.set(P, "theirs"); o.close("mine"); Transfers.go(c); ok(n.get(P).equals("theirs") && n.f.size() == 2 && n.f.values().stream().anyMatch(b -> new String(b).equals("mine")), "changed on the NAS meanwhile: both versions stay");
    fresh("one"); new Open(true).close("two"); new Open(true).close("three"); int sent = Transfers.go(c); ok(n.get(P).equals("three") && n.f.size() == 1 && sent == 1, "two quick saves: the last one wins, no copies " + n.f.keySet());
    fresh("one"); new Open(true).close("two"); Open q = new Open(true); Transfers.go(c); q.close("three"); Transfers.go(c); ok(n.get(P).equals("three") && n.f.size() == 1, "saved again while the first was on its way " + n.f.keySet());
    fresh("one"); new Open(true).close("two"); Open w = new Open(false); ok(new String(Files.readAllBytes(w.f.toPath())).equals("two"), "opened again before it was sent: the version of the phone is shown"); w.close("two and more"); Transfers.go(c); new Open(true).close("four"); Transfers.go(c); ok(n.get(P).equals("four") && n.f.size() == 1, "one after another " + n.f.keySet());
    ok(new File(c.getFilesDir(), "edit-tmp").list().length == 0, "nothing is left behind"); }
}
