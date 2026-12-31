// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import ru.polka.jsch.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import org.json.*;

/**
 * Any other NAS: a machine with SSH and nothing of Synology. It answers the same questions about files as File Station does, over SFTP, so the rest of Polka does not know the difference.
 * This class and any.js are the whole of it: without them and the few lines marked ANY the app is as it was. Pure Java.
 */
class Any extends Syno {
    static final String MARK = "sftp://"; private static final int LANES = 5;
    private final String host, user, pass, known; private final int port; private volatile String at;
    /** at: the folders that are shown at the top. "/mnt/user/*" is each folder in there, "/home/anna" is that folder itself, null is to be found out. known: the key of the server. */
    Any(String url, String user, String pass, String known, String at) throws IOException {
        super("https://" + url.substring(MARK.length()), user, pass, null, null); /* for the parent it must look like an address; nothing is ever sent there */ if (!url.matches("sftp://[^/\\s]+:\\d{1,5}")) throw new UnknownHostException(url); int c = url.lastIndexOf(':');
        host = url.substring(MARK.length(), c).replaceAll("^\\[|\\]$", ""); port = Integer.parseInt(url.substring(c + 1)); this.user = user; this.pass = pass; this.known = known; this.at = at == null || at.trim().length() == 0 ? null : tidy(at);
    }
    static boolean is(String url) { return url != null && url.startsWith(MARK); }
    /** The first of these ports where an SSH server says its word, or 0. */
    static int port(String host, int[] ports) { for (int p : ports) { Socket s = new Socket(); try { s.connect(new InetSocketAddress(host, p), 3500); s.setSoTimeout(4000); byte[] b = new byte[4]; new DataInputStream(s.getInputStream()).readFully(b); if (new String(b, "US-ASCII").equals("SSH-")) return p; } catch (IOException e) { } catch (IllegalArgumentException e) { } finally { try { s.close(); } catch (IOException e) { } } } return 0; }
    static String tidy(String p) { p = "/" + p.trim().replaceAll("/+", "/").replaceAll("^/|/$", ""); return p.equals("/") ? "/*" : p; }
    String shown() { return at; }

    // ---- the connection: one session, a few lanes in it, since a lane does one thing at a time

    private Session link; private final Deque<ChannelSftp> idle = new ArrayDeque<ChannelSftp>(); private final Semaphore room = new Semaphore(LANES, true); private volatile boolean over;
    private synchronized Session line() throws IOException {
        if (over) throw new ConnectException("closed"); if (link != null && link.isConnected()) return link; idle.clear();
        try { return link = Ssh.link(host, port, user, pass, null, known); } catch (Ssh.AuthError e) { throw new ApiError(400, "SYNO.API.Auth"); }
        catch (Ssh.KeyError e) { throw new IOException((e.changed ? "ANYCHANGED " : "ANYKEY ") + e.fp); }
    }
    private ChannelSftp take() throws IOException {
        try { room.acquire(); } catch (InterruptedException e) { throw new InterruptedIOException(); } boolean ok = false;
        try { for (int i = 0; ; i++) { Session s = line(); synchronized (this) { ChannelSftp c; while ((c = idle.poll()) != null) if (c.isConnected()) { ok = true; return c; } }
            try { ChannelSftp c = (ChannelSftp) s.openChannel("sftp"); c.connect(12000); ok = true; return c; }
            catch (JSchException e) { if (s.isConnected() && i > 0) throw new IOException("ANYSFTP"); if (i > 0) throw new ConnectException("ssh"); if (!s.isConnected()) continue; } } } // the session may have died without telling
        finally { if (!ok) room.release(); }
    }
    private void give(ChannelSftp c, boolean whole) { if (whole && c.isConnected()) synchronized (this) { idle.push(c); } else c.disconnect(); room.release(); }
    /** A piece of work in a lane. A lane that has met a broken connection is not used again. */
    private abstract class Work<T> {
        abstract T run(ChannelSftp c) throws SftpException, IOException;
        T go(int other) throws IOException { ChannelSftp c = take(); boolean ok = false; try { T r = run(c); ok = true; return r; } catch (SftpException e) { IOException x = why(e, c, other); ok = x instanceof ApiError; throw x; } finally { give(c, ok); } }
    }
    private static IOException why(SftpException e, ChannelSftp c, int other) {
        if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return new ApiError(408, "SFTP"); if (e.id == ChannelSftp.SSH_FX_PERMISSION_DENIED) return new ApiError(407, "SFTP");
        if (!c.isConnected() || e.getCause() instanceof IOException || e.id == ChannelSftp.SSH_FX_CONNECTION_LOST || e.id == ChannelSftp.SSH_FX_NO_CONNECTION) return new SocketException("connection lost");
        return new ApiError(String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT).matches(".*(no space|quota).*") ? 416 : other, "SFTP");
    }
    /** The library takes these signs for a pattern. */
    static String esc(String p) { StringBuilder b = new StringBuilder(); for (char x : p.toCharArray()) { if (x == '*' || x == '?' || x == '\\') b.append('\\'); b.append(x); } return b.toString(); }
    /** For a command line: nothing inside single quotes is special. */
    static String sh(String p) { return "'" + p.replace("'", "'\\''") + "'"; }
    private String exec(String cmd, Job j) throws IOException {
        ChannelExec x = null; try { x = (ChannelExec) line().openChannel("exec"); x.setCommand(cmd); ByteArrayOutputStream bad = new ByteArrayOutputStream(); x.setErrStream(bad); InputStream in = x.getInputStream(); x.connect(12000);
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192];
            for (;;) { while (in.available() > 0) { int n = in.read(b); if (n < 0) break; if (o.size() < 1 << 20) o.write(b, 0, n); } if (x.isClosed() && in.available() <= 0) break; if (j != null && j.stop) throw new Halt(); if (!link.isConnected()) throw new SocketException("connection lost"); Thread.sleep(30); }
            if (x.getExitStatus() != 0) { String e = bad.toString("UTF-8").toLowerCase(Locale.ROOT); throw new ApiError(e.contains("no space") ? 416 : e.contains("denied") ? 407 : e.contains("read-only") ? 411 : 9000, "SSH"); } return o.toString("UTF-8");
        } catch (JSchException e) { throw new ApiError(9000, "SSH"); } catch (InterruptedException e) { throw new InterruptedIOException(); } finally { if (x != null) x.disconnect(); }
    }

    // ---- names: "/media/films" is what the page says, where it lies is known here

    private static ApiError bad() { return new ApiError(418, "SFTP"); }
    private static void sane(String name) throws IOException { if (name.length() == 0 || name.equals(".") || name.equals("..") || name.indexOf('/') >= 0 || name.indexOf(0) >= 0) throw bad(); }
    private boolean many() { return at.endsWith("/*"); }
    private String above() { return many() ? at.substring(0, at.length() - 2) : at.substring(0, at.lastIndexOf('/')); }
    private void placed() throws IOException { if (at == null) hello(); }
    String real(String p) throws IOException {
        placed(); if (!p.startsWith("/") || p.length() < 2) throw bad(); String[] l = p.substring(1).split("/", -1); for (String n : l) sane(n);
        if (!many() && !l[0].equals(base(at))) throw new ApiError(408, "SFTP"); return above() + p;
    }
    static String base(String p) { return p.substring(p.lastIndexOf('/') + 1); } static String dir(String p) { return p.substring(0, p.lastIndexOf('/')); }
    private static String one(String v) throws JSONException { return v == null ? "" : v.startsWith("\"") ? new JSONArray("[" + v + "]").getString(0) : v.startsWith("[") ? new JSONArray(v).getString(0) : v; }
    private static List<String> all(String v) throws JSONException { List<String> l = new ArrayList<String>(); if (v != null && v.startsWith("[")) { JSONArray a = new JSONArray(v); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); } else if (v != null) l.add(one(v)); return l; }

    // ---- what there is

    private static JSONObject item(String path, SftpATTRS a) throws JSONException {
        return new JSONObject().put("path", path).put("name", base(path)).put("isdir", a.isDir()).put("additional", new JSONObject().put("size", a.isDir() ? 0 : a.getSize()).put("time", new JSONObject().put("mtime", a.getMTime() & 0xffffffffL)));
    }
    private static SftpATTRS seen(ChannelSftp c, String p) throws SftpException { return c.stat(esc(p)); }
    private static SftpATTRS or(ChannelSftp c, String p) throws SftpException { try { return c.lstat(esc(p)); } catch (SftpException e) { if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return null; throw e; } }
    /** A folder with what its links lead to. A link into nowhere is not shown. */
    private static List<Object[]> ls(ChannelSftp c, String real) throws SftpException {
        if (!seen(c, real).isDir()) throw new SftpException(ChannelSftp.SSH_FX_NO_SUCH_FILE, "not a folder"); List<Object[]> r = new ArrayList<Object[]>();
        for (Object o : c.ls(esc(real) + "/")) { ChannelSftp.LsEntry e = (ChannelSftp.LsEntry) o; String n = e.getFilename(); if (n.equals(".") || n.equals("..")) continue; SftpATTRS a = e.getAttrs(); if (a.isLink()) try { a = seen(c, real + "/" + n); } catch (SftpException x) { continue; } if (a.isDir() || a.isReg()) r.add(new Object[] { n, a }); } return r;
    }
    private JSONObject shares() throws IOException { placed(); return new Work<JSONObject>() { JSONObject run(ChannelSftp c) throws SftpException, IOException { try {
        List<Object[]> l; if (many()) l = ls(c, above().length() == 0 ? "/" : above()); else { l = new ArrayList<Object[]>(); l.add(new Object[] { base(at), seen(c, at) }); } JSONArray r = new JSONArray(); int n = 0;
        for (Object[] e : l) { String s = (String) e[0]; SftpATTRS a = (SftpATTRS) e[1]; if (!a.isDir() || many() && s.startsWith(".")) continue; JSONObject o = item("/" + s, a); long[] v = n++ < 40 ? space(c, above() + "/" + s) : null; if (v != null) o.getJSONObject("additional").put("volume_status", new JSONObject().put("totalspace", v[0]).put("freespace", v[1]).put("readonly", false)); r.put(o); }
        return new JSONObject().put("shares", r).put("total", r.length()); } catch (JSONException e) { throw new IOException(e); } } }.go(408); }
    /** The whole and the free space where this folder lies; null when the server does not say. */
    private static long[] space(ChannelSftp c, String real) { try { SftpStatVFS v = c.statVFS(esc(real)); return v.getSize() > 0 ? new long[] { v.getSize() * 1024, v.getAvailForNonRoot() * 1024 } : null; } catch (SftpException e) { return null; } }
    private JSONObject folder(final String p) throws IOException { final String real = real(p); return new Work<JSONObject>() { JSONObject run(ChannelSftp c) throws SftpException, IOException { try { JSONArray r = new JSONArray(); for (Object[] e : ls(c, real)) r.put(item(p + "/" + e[0], (SftpATTRS) e[1])); return new JSONObject().put("files", r).put("total", r.length()).put("offset", 0); } catch (JSONException e) { throw new IOException(e); } } }.go(408); }
    private JSONObject about(final List<String> l) throws IOException { return new Work<JSONObject>() { JSONObject run(ChannelSftp c) throws SftpException, IOException { try { JSONArray r = new JSONArray(); for (String p : l) { String real = null; try { real = real(p); r.put(full(p, real, seen(c, real))); } catch (ApiError e) { r.put(new JSONObject().put("path", p).put("code", 408)); } catch (SftpException e) { if (e.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) throw e; r.put(new JSONObject().put("path", p).put("code", 408)); } } return new JSONObject().put("files", r); } catch (JSONException e) { throw new IOException(e); } } }.go(408); }
    private static JSONObject full(String p, String real, SftpATTRS a) throws JSONException { JSONObject o = item(p, a); o.getJSONObject("additional").put("real_path", real); return o; }

    // ---- long work, which the page asks about while it goes on

    private static final class Job { volatile boolean stop, done; volatile int code, n; volatile int all; volatile long bytes; int dirs, files; final JSONArray found = new JSONArray(); Thread t; }
    private final Map<String, Job> jobs = new ConcurrentHashMap<String, Job>(); private int no;
    private interface Doing { void run(Job j) throws Exception; }
    private JSONObject start(final Doing d) throws JSONException {
        final Job j = new Job(); String id; synchronized (jobs) { id = "any" + ++no; if (jobs.size() > 40) for (Iterator<Job> i = jobs.values().iterator(); i.hasNext(); ) if (i.next().done) i.remove(); jobs.put(id, j); }
        j.t = new Thread("any work") { public void run() { try { d.run(j); } catch (Halt e) { } catch (ApiError e) { j.code = e.code; } catch (Exception e) { j.code = 9001; } finally { j.done = true; } } }; j.t.setDaemon(true); j.t.start(); return new JSONObject().put("taskid", id);
    }
    private Job job(String id) throws IOException { Job j = jobs.get(id); if (j == null) throw new ApiError(599, "SFTP"); return j; }
    private static void on(Job j) throws Halt { if (j.stop) throw new Halt(); }

    private static void wipe(ChannelSftp c, String real, SftpATTRS a, Job j) throws SftpException, Halt {
        if (j != null) on(j); if (a.isDir() && !a.isLink()) { for (Object o : c.ls(esc(real) + "/")) { ChannelSftp.LsEntry e = (ChannelSftp.LsEntry) o; if (!e.getFilename().equals(".") && !e.getFilename().equals("..")) wipe(c, real + "/" + e.getFilename(), e.getAttrs(), j); } c.rmdir(esc(real)); } else c.rm(esc(real)); // a link goes, not what it leads to
    }
    /** The folders at the top are not ours to remove or to move. */
    private String below(String p) throws IOException { String r = real(p); if (p.indexOf('/', 1) < 0) throw new ApiError(407, "SFTP"); return r; }
    private void delete(final List<String> l, final Job j) throws IOException { if (j != null) j.all = l.size(); final List<String> r = new ArrayList<String>(); for (String p : l) r.add(below(p)); new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { for (String p : r) { wipe(c, p, c.lstat(esc(p)), j); if (j != null) j.n++; } return null; } }.go(407); }

    /** Within one file system a move is a new name. Copying is done by the NAS itself: through the phone it would go there and back. */
    private void carry(List<String> l, String to, boolean over, boolean move, Job j) throws IOException {
        j.all = l.size(); final String box = real(to); for (String p : l) { final String from = move ? below(p) : real(p), dst = box + "/" + base(from); on(j);
            if (dst.equals(from) || (dst + "/").startsWith(from + "/")) throw bad();
            boolean there = new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException { return or(c, dst) != null; } }.go(407);
            if (there && !over) { j.n++; continue; }
            boolean moved = move && !there && new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException { try { c.rename(esc(from), esc(dst)); return true; } catch (SftpException e) { if (e.id == ChannelSftp.SSH_FX_FAILURE && c.isConnected()) return false; throw e; } } }.go(1200);
            if (!moved) { String a = sh(from), b = sh(dst); exec("if [ -d " + a + " ] && [ -d " + b + " ]; then cp -a -- " + a + "/. " + b + "/; elif [ -e " + b + " ]; then t=" + sh(box + "/.polka-" + Long.toHexString(System.nanoTime())) + "; cp -a -- " + a + " \"$t\" && [ ! -d " + b + " ] && mv -f -- \"$t\" " + b + " || { rm -rf -- \"$t\"; false; }; else cp -a -- " + a + " " + b + "; fi", j); if (move) { on(j); delete(Collections.singletonList(p), null); } }
            j.n++;
        }
    }
    private static final Set<String> DULL = new HashSet<String>(Arrays.asList("#recycle", "@eaDir", ".zfs", ".snapshot", ".snapshots", ".Trash-1000", "lost+found"));
    private interface Met { void at(String path, SftpATTRS a) throws IOException; }
    private void walk(final String p, final Job j, final Met m) throws IOException {
        List<Object[]> l; final String real = real(p); on(j); try { l = new Work<List<Object[]>>() { List<Object[]> run(ChannelSftp c) throws SftpException { List<Object[]> r = new ArrayList<Object[]>(); for (Object o : c.ls(esc(real) + "/")) { ChannelSftp.LsEntry e = (ChannelSftp.LsEntry) o; String n = e.getFilename(); if (!n.equals(".") && !n.equals("..") && !e.getAttrs().isLink()) r.add(new Object[] { n, e.getAttrs() }); } return r; } }.go(407); } catch (ApiError e) { if (e.code == 407 || e.code == 408) return; throw e; } // links are not followed: they may lead round in a circle
        for (Object[] e : l) { on(j); m.at(p + "/" + e[0], (SftpATTRS) e[1]); } for (Object[] e : l) if (((SftpATTRS) e[1]).isDir() && !DULL.contains(e[0])) walk(p + "/" + e[0], j, m);
    }
    private static java.util.regex.Pattern like(String q) { StringBuilder b = new StringBuilder(); for (String s : q.split(",")) { s = s.trim(); if (s.length() == 0) continue; if (b.length() > 0) b.append('|'); boolean w = s.matches(".*[*?].*"); if (!w) b.append(".*"); for (char x : s.toCharArray()) b.append(x == '*' ? ".*" : x == '?' ? "." : java.util.regex.Pattern.quote(String.valueOf(x))); if (!w) b.append(".*"); } return java.util.regex.Pattern.compile(b.toString(), java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE | java.util.regex.Pattern.DOTALL); }

    // ---- the questions of File Station

    @Override public JSONObject call(String api, int ver, String method, final Map<String, String> p) throws IOException {
        if (api.startsWith("IMMICH.")) return super.call(api, ver, method, p); try {
            if (api.equals("SYNO.FileStation.List")) { if (method.equals("list_share")) return shares(); if (method.equals("list")) return folder(one(p.get("folder_path"))); if (method.equals("getinfo")) return about(all(p.get("path"))); }
            if (api.equals("SYNO.FileStation.CreateFolder")) { final List<String> d = all(p.get("folder_path")), n = all(p.get("name")); for (int i = 0; i < n.size(); i++) { sane(n.get(i)); mkdir(real(d.get(Math.min(i, d.size() - 1)) + "/" + n.get(i)), "true".equals(p.get("force_parent"))); } return new JSONObject(); }
            if (api.equals("SYNO.FileStation.Rename")) { List<String> l = all(p.get("path")), n = all(p.get("name")); for (int i = 0; i < l.size(); i++) { sane(n.get(i)); final String a = below(l.get(i)), b = dir(a) + "/" + n.get(i); new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { SftpATTRS there = or(c, b); if (there != null && !a.equalsIgnoreCase(b)) throw new ApiError(414, "SFTP"); c.rename(esc(a), esc(b)); return null; } }.go(1200); } return new JSONObject(); }
            if (method.equals("status") || method.equals("list") && api.endsWith(".Search")) { Job j = job(one(p.get("taskid"))); JSONObject o = new JSONObject().put("finished", j.done).put("progress", j.all > 0 ? (double) j.n / j.all : 0); if (j.code != 0) { if (j.code == 9001) throw new SocketException("connection lost"); o.put("error", new JSONObject().put("code", j.code)); }
                if (api.endsWith(".Search")) synchronized (j.found) { o.put("files", new JSONArray(j.found.toString())).put("total", j.found.length()); } if (api.endsWith(".DirSize")) o.put("total_size", j.bytes).put("num_file", j.files).put("num_dir", j.dirs); return o; }
            if (method.equals("stop") || method.equals("clean")) { for (String id : all(p.get("taskid"))) { Job j = jobs.get(id); if (j != null) { j.stop = true; if (method.equals("clean")) jobs.remove(id); } } return new JSONObject(); }
            if (api.equals("SYNO.FileStation.Delete")) { final List<String> l = all(p.get("path")); if (method.equals("delete")) { delete(l, null); return new JSONObject(); } return start(new Doing() { public void run(Job j) throws Exception { delete(l, j); } }); }
            if (api.equals("SYNO.FileStation.CopyMove")) { final List<String> l = all(p.get("path")); final String to = one(p.get("dest_folder_path")); final boolean over = "true".equals(p.get("overwrite")), move = "true".equals(p.get("remove_src")); return start(new Doing() { public void run(Job j) throws Exception { carry(l, to, over, move, j); } }); }
            if (api.equals("SYNO.FileStation.DirSize")) { final List<String> l = all(p.get("path")); return start(new Doing() { public void run(final Job j) throws Exception { for (String f : l) walk(f, j, new Met() { public void at(String x, SftpATTRS a) { if (a.isDir()) j.dirs++; else { j.files++; j.bytes += a.getSize(); } } }); } }); }
            if (api.equals("SYNO.FileStation.Search")) { final List<String> l = all(p.get("folder_path")); final java.util.regex.Pattern q = like(one(p.get("pattern"))); final boolean only = "file".equals(one(p.get("filetype"))), deep = !"false".equals(p.get("recursive")); return start(new Doing() { public void run(final Job j) throws Exception { for (final String f : l) walk(f, j, new Met() { public void at(String x, SftpATTRS a) throws IOException { if (!deep && !dir(x).equals(f)) throw new Halt(); if (only && a.isDir() || !q.matcher(base(x)).matches()) return; synchronized (j.found) { try { j.found.put(item(x, a)); } catch (JSONException e) { } if (j.found.length() >= 1000) throw new Halt(); } } }); } }); }
            if (api.equals("SYNO.FileStation.MD5") && method.equals("start")) throw new ApiError(102, api);
            if (api.equals("SYNO.Core.System.Utilization")) return load(); if (api.equals("SYNO.Core.System")) return system();
        } catch (JSONException e) { throw bad(); }
        throw new ApiError(102, api); // there is no such thing on this NAS
    }
    private void mkdir(final String real, final boolean parents) throws IOException { new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { SftpATTRS a = or(c, real); if (a != null) { if (parents && seen(c, real).isDir()) return null; throw new ApiError(414, "SFTP"); } if (parents) deep(c, dir(real)); c.mkdir(real); return null; } }.go(1100); }
    private void deep(ChannelSftp c, String real) throws SftpException { if (real.length() <= above().length() + 1 || or(c, real) != null) return; deep(c, dir(real)); c.mkdir(real); }

    // ---- how it is doing: a Linux tells that in files

    private String text(final String real) throws IOException { return new Work<String>() { String run(ChannelSftp c) throws SftpException, IOException { InputStream in = c.get(real); try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0 && o.size() < 1 << 18) o.write(b, 0, n); return o.toString("UTF-8"); } finally { in.close(); } } }.go(102); }
    private long[] cpu, net; private long netAt;
    private synchronized JSONObject load() throws IOException, JSONException {
        String[] c = text("/proc/stat").split("\n")[0].trim().split("\\s+"); long all = 0, idle = 0; for (int i = 1; i < c.length && i < 9; i++) { long v = Long.parseLong(c[i]); all += v; if (i == 4 || i == 5) idle += v; } long[] was = cpu; cpu = new long[] { all, idle }; int busy = was == null || all <= was[0] ? 0 : (int) Math.round(100.0 * (all - was[0] - idle + was[1]) / (all - was[0]));
        long total = 0, free = -1; for (String l : text("/proc/meminfo").split("\n")) { String[] w = l.split("\\s+"); if (w[0].equals("MemTotal:")) total = Long.parseLong(w[1]); else if (w[0].equals("MemAvailable:")) free = Long.parseLong(w[1]); }
        long rx = 0, tx = 0, now = System.nanoTime(); for (String l : text("/proc/net/dev").split("\n")) { int k = l.indexOf(':'); if (k < 0 || !l.substring(0, k).trim().matches("(e(th|n|m)|wl|ib)\\w*")) continue; String[] w = l.substring(k + 1).trim().split("\\s+"); rx += Long.parseLong(w[0]); tx += Long.parseLong(w[8]); } double s = net == null ? 0 : (now - netAt) / 1e9; long[] n = net; net = new long[] { rx, tx }; netAt = now;
        return new JSONObject().put("cpu", new JSONObject().put("user_load", busy).put("system_load", 0).put("other_load", 0)).put("memory", new JSONObject().put("real_usage", total > 0 && free >= 0 ? Math.round(100.0 * (total - free) / total) : 0).put("total_real", total)).put("network", new JSONArray().put(new JSONObject().put("device", "total").put("rx", s > 0 ? Math.max(0, Math.round((rx - n[0]) / s)) : 0).put("tx", s > 0 ? Math.max(0, Math.round((tx - n[1]) / s)) : 0)));
    }
    private JSONObject system() throws IOException, JSONException { placed(); JSONObject o = new JSONObject().put("model", kind).put("at", at); try { long s = (long) Double.parseDouble(text("/proc/uptime").split(" ")[0]); o.put("up_time", s / 3600 + ":" + s / 60 % 60 + ":" + s % 60); } catch (IOException e) { if (!(e instanceof ApiError)) throw e; } catch (NumberFormatException e) { } return o; }
    private volatile String kind = "";
    String kind() { return kind; }
    /** Looks where the files are and what kind of system it is. */
    @Override void hello() throws IOException { new Work<Void>() {
        boolean has(ChannelSftp c, String p) throws SftpException { try { c.stat(p); return true; } catch (SftpException e) { if (!c.isConnected()) throw e; return false; } }
        boolean any(ChannelSftp c, String p, String like) throws SftpException { try { for (Object[] e : ls(c, p)) if (((SftpATTRS) e[1]).isDir() && ((String) e[0]).matches(like)) return true; } catch (SftpException e) { if (!c.isConnected()) throw e; } return false; }
        Void run(ChannelSftp c) throws SftpException, IOException {
            String h = tidy(c.getHome()); boolean un = has(c, "/mnt/user"), tos = has(c, "/Volume1"), omv = has(c, "/etc/openmediavault"), tn = has(c, "/usr/bin/midclt") || has(c, "/data/freenas-v1.db"); kind = un ? "Unraid" : tn ? "TrueNAS" : tos ? "TerraMaster" : omv ? "OpenMediaVault" : "";
            String a = un ? "/mnt/user/*" : tos ? "/Volume1/*" : tn && any(c, "/mnt", "[^.].*") ? "/mnt/*" : omv && any(c, "/srv", "(dev-disk-|mergerfs|remotemount).*") ? "/srv/*" : h; if (at != null) { a = at; if (!seen(c, many() ? above().length() == 0 ? "/" : above() : at).isDir()) throw new ApiError(408, "SFTP"); } at = a; return null; } }.go(408); }

    // ---- the content of files

    private static String quote(String v) { return "\"" + v + "\""; }
    @Override public HttpURLConnection open(String api, int ver, String method, Map<String, String> p, String range) throws IOException {
        if (api.startsWith("IMMICH.")) return super.open(api, ver, method, p, range); final String path; try { path = one(p.get("path")); } catch (JSONException e) { throw bad(); }
        if (api.equals("SYNO.FileStation.Thumb")) return new Reply(small(path)); if (!api.equals("SYNO.FileStation.Download")) throw new ApiError(102, api);
        String real = real(path); ChannelSftp c = take(); boolean ok = false;
        try { SftpATTRS a = seen(c, real); if (!a.isReg()) throw new ApiError(408, "SFTP"); long size = a.getSize(), from = 0, to = size - 1; boolean part = false;
            if (range != null && range.matches("bytes=\\d+-\\d*")) { String[] r = range.substring(6).split("-", -1); from = Long.parseLong(r[0]); if (r[1].length() > 0) to = Math.min(to, Long.parseLong(r[1])); if (from >= size && size > 0 || from > to && size > 0) throw new IOException("HTTP 416"); part = size > 0; }
            InputStream in = c.get(esc(real), null, from); Reply r = new Reply(new Flow(c, in, to - from + 1), to - from + 1, a, part ? "bytes " + from + "-" + to + "/" + size : null, base(path)); ok = true; return r;
        } catch (SftpException e) { throw why(e, c, 408); } finally { if (!ok) give(c, false); }
    }
    /** Hands the lane back when the reader is done. One left half way is closed: what was asked for ahead is still on its way in it. */
    private final class Flow extends InputStream {
        private final ChannelSftp c; private final InputStream in; private long left; private boolean shut;
        Flow(ChannelSftp c, InputStream in, long left) { this.c = c; this.in = in; this.left = left; }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 1 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int o, int n) throws IOException { if (n == 0) return 0; if (shut || left <= 0) return -1; int r; try { r = in.read(b, o, (int) Math.min(n, left)); } catch (IOException e) { close(); throw c.isConnected() ? e : new SocketException("connection lost"); } if (r < 0) { left = 0; return -1; } left -= r; return r; }
        @Override public void close() { synchronized (this) { if (shut) return; shut = true; } give(c, false); }
        @Override protected void finalize() { close(); }
    }
    /** An answer that looks like one of a web server to those who read files. */
    private static final class Reply extends HttpURLConnection {
        private final InputStream in; private final Map<String, String> h = new HashMap<String, String>(); private final boolean part;
        Reply(byte[] b) throws IOException { super(null); in = new ByteArrayInputStream(b); part = false; h.put("content-length", String.valueOf(b.length)); h.put("content-type", "image/jpeg"); }
        Reply(InputStream in, long n, SftpATTRS a, String range, String name) { super(null); this.in = in; part = range != null; if (part) h.put("content-range", range); h.put("content-length", String.valueOf(n)); h.put("accept-ranges", "bytes"); h.put("etag", quote(Long.toHexString(a.getMTime() & 0xffffffffL) + "-" + Long.toHexString(a.getSize()))); String t = URLConnection.guessContentTypeFromName(name); h.put("content-type", t == null ? "application/octet-stream" : t); }
        @Override public int getResponseCode() { return part ? 206 : 200; } @Override public InputStream getInputStream() { return in; } @Override public String getHeaderField(String k) { return h.get(String.valueOf(k).toLowerCase(Locale.ROOT)); }
        @Override public String getContentType() { return h.get("content-type"); } @Override public int getContentLength() { try { return Integer.parseInt(h.get("content-length")); } catch (NumberFormatException e) { return -1; } } @Override public String getContentEncoding() { return null; }
        @Override public void disconnect() { try { in.close(); } catch (IOException e) { } } @Override public boolean usingProxy() { return false; } @Override public void connect() { }
    }
    /** The small picture that a camera puts into the beginning of its photo. */
    private byte[] small(String path) throws IOException {
        Map<String, String> p = new HashMap<String, String>(); p.put("path", JSONObject.quote(path)); HttpURLConnection c = open("SYNO.FileStation.Download", 2, "download", p, "bytes=0-196607"); byte[] b; try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] x = new byte[16384]; int n; InputStream in = c.getInputStream(); while ((n = in.read(x)) > 0) o.write(x, 0, n); b = o.toByteArray(); } finally { c.disconnect(); } byte[] r = inside(b); if (r == null) throw new ApiError(408, "SFTP"); return r;
    }
    static byte[] inside(byte[] b) {
        if (b.length < 20 || (b[0] & 255) != 0xFF || (b[1] & 255) != 0xD8) return null;
        for (int i = 2; i + 10 < b.length && (b[i] & 255) == 0xFF; ) { int m = b[i + 1] & 255, n = (b[i + 2] & 255) << 8 | b[i + 3] & 255, end = Math.min(b.length, i + 2 + n); if (m == 0xDA) return null; if (m == 0xE1 && b[i + 4] == 'E' && b[i + 5] == 'x') for (int k = i + 10; k + 3 < end; k++) if ((b[k] & 255) == 0xFF && (b[k + 1] & 255) == 0xD8 && (b[k + 2] & 255) == 0xFF) for (int e = end - 2; e > k + 100; e--) if ((b[e] & 255) == 0xFF && (b[e + 1] & 255) == 0xD9) return Arrays.copyOfRange(b, k, e + 2); i += 2 + n; } return null;
    }

    /** Under a name of its own first: a broken connection must not leave half a file in the place of a whole one. */
    @Override public boolean upload(final String folder, final String name, final long size, final long mtime, final boolean overwrite, final Source src, final Progress pr) throws IOException {
        sane(name); final String box = real(folder), to = box + "/" + name, part = box + "/.polka-" + UUID.randomUUID().toString().substring(0, 8) + ".part";
        return new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException, IOException {
            SftpATTRS old = or(c, to); if (old != null && !overwrite) return false; if (old != null && seen(c, to).isDir()) throw new ApiError(414, "SFTP"); deep(c, box); boolean ok = false; InputStream in = src.open();
            try { long d = 0; OutputStream o = c.put(esc(part), (SftpProgressMonitor) null, ChannelSftp.OVERWRITE); try { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) { o.write(b, 0, n); d += n; pr.at(d); } } finally { shut(o); } if (d != size || c.stat(esc(part)).getSize() != size) throw new SizeError();
                if (mtime > 0) c.setMtime(esc(part), (int) (mtime / 1000)); if (old != null && !old.isLink()) try { c.chmod(old.getPermissions() & 07777, esc(part)); } catch (SftpException e) { }
                if (!overwrite && or(c, to) != null) return false; swap(c, part, to, old != null); ok = true; return true;
            } finally { try { in.close(); } catch (IOException e) { } if (!ok && c.isConnected()) try { c.rm(esc(part)); } catch (SftpException e) { } }
        } }.go(1800);
    }
    /** The library wraps what the server says into an IOException of its own. */
    private static void shut(OutputStream o) throws IOException, SftpException { try { o.close(); } catch (IOException e) { if (e.getCause() instanceof SftpException) throw (SftpException) e.getCause(); throw e; } }
    /** Not every server puts one file over another: then the old one steps aside until the new one is in its place. */
    private static void swap(ChannelSftp c, String part, String to, boolean there) throws SftpException { try { c.rename(esc(part), esc(to)); } catch (SftpException e) { if (!there || !c.isConnected()) throw e; String aside = part + ".old"; c.rename(esc(to), esc(aside)); try { c.rename(esc(part), esc(to)); } catch (SftpException x) { c.rename(esc(aside), esc(to)); throw x; } c.rm(esc(aside)); } }
    /** A piece goes to its own place in the file, so one that arrives twice does no harm. */
    @Override String slice(final String folder, final String name, final long size, final long mtime, final String tmp, final byte[] b, final int n, final boolean last, final Progress pr) throws IOException {
        sane(name); final String box = real(folder), part = box + "/" + name; final long at = tmp == null ? 0 : Long.parseLong(tmp.substring(2));
        return new Work<String>() { String run(ChannelSftp c) throws SftpException, IOException {
            if (at == 0) deep(c, box); long have = at == 0 ? 0 : c.stat(esc(part)).getSize(); if (have < at) throw new ApiError(408, "SFTP"); OutputStream o = c.put(esc(part), null, at == 0 ? ChannelSftp.OVERWRITE : ChannelSftp.RESUME, at - have);
            try { for (int i = 0; i < n; i += 65536) { o.write(b, i, Math.min(65536, n - i)); pr.at(Math.min(n, i + 65536)); } } finally { shut(o); } if (last && mtime > 0) c.setMtime(esc(part), (int) (mtime / 1000)); return "at" + (at + n);
        } }.go(1800);
    }
    @Override public String md5(String path) throws IOException { String r = exec("md5sum -- " + sh(real(path)) + " || md5 -q " + sh(real(path)), null).trim().replaceFirst("^\\\\", ""); if (!r.matches("(?s)[0-9a-f]{32}.*")) throw new ApiError(102, "SSH"); return r.substring(0, 32); }

    // ---- what the rest of the app asks about the way to the NAS

    @Override public synchronized String login(String otp) throws IOException { hello(); return null; }
    @Override public void logout() { over = true; Session s; synchronized (this) { s = link; link = null; idle.clear(); } for (Job j : jobs.values()) j.stop = true; if (s != null) s.disconnect(); }
    @Override public boolean alive() { Socket s = new Socket(); try { s.connect(new InetSocketAddress(host, port), 4000); return true; } catch (IOException e) { return false; } finally { try { s.close(); } catch (IOException e) { } } }
    /** After a change of network the old session would hang until its time runs out. */
    @Override public void fresh() { Session s; synchronized (this) { s = link; link = null; idle.clear(); } if (s != null) s.disconnect(); }
    @Override public void checkHome() { } @Override public boolean better() { return false; } @Override public boolean relayed() { return false; } @Override public String via() { return "main"; } @Override public boolean due() { return false; }
    @Override public String host() { return host; } @Override public List<String> hosts() { return new ArrayList<String>(Collections.singletonList(host)); } @Override boolean secure() { return true; }
    @Override public boolean has(String api) { return false; } @Override public int max(String api, int want) { return 0; } @Override public void ready(String at) { } @Override public String story() { return "SFTP" + (kind.length() > 0 ? ", " + kind : ""); }
    @Override public JSONObject callSafe(String api, int ver, String method, Map<String, String> p) throws IOException { return call(api, ver, method, p); } @Override public String text(String api, int ver, String method, Map<String, String> p) throws IOException { throw new ApiError(102, api); }
    @Override public JSONObject data(String api, int ver, String method, JSONObject d, boolean secret) throws IOException { throw new ApiError(102, api); }
}
