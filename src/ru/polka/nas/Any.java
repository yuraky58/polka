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
class Any extends Other {
    static final String MARK = "sftp://"; private static final int LANES = 5;
    private final String host, user, pass, known; private final int port; private volatile String at;
    /** at: the folders that are shown at the top. "/mnt/user/*" is each folder in there, "/home/anna" is that folder itself, null is to be found out. known: the key of the server. */
    Any(String url, String user, String pass, String known, String at) throws IOException {
        super("https://" + url.substring(MARK.length()).replaceFirst(":\\d+$", "") + ":1", user, pass); /* for the parent it must look like an address; nothing is ever sent there */ if (!url.matches("sftp://[^/\\s]+:\\d{1,5}")) throw new UnknownHostException(url); int c = url.lastIndexOf(':');
        host = url.substring(MARK.length(), c).replaceAll("^\\[|\\]$", ""); port = Integer.parseInt(url.substring(c + 1)); this.user = user; this.pass = pass; this.known = known; this.at = at == null || at.trim().length() == 0 ? null : tidy(at);
    }
    static boolean is(String url) { return url != null && url.startsWith(MARK); }
    /** The first of these ports where an SSH server says its word, or 0. */
    static int port(String host, int[] ports) { for (int p : ports) { Socket s = new Socket(); try { s.connect(new InetSocketAddress(host, p), 3500); s.setSoTimeout(4000); byte[] b = new byte[4]; new DataInputStream(s.getInputStream()).readFully(b); if (new String(b, "US-ASCII").equals("SSH-")) return p; } catch (IOException e) { } catch (IllegalArgumentException e) { } finally { try { s.close(); } catch (IOException e) { } } } return 0; }
    static String tidy(String p) { p = "/" + p.trim().replaceAll("/+", "/").replaceAll("^/|/$", ""); return p.equals("/") ? "/*" : p; }
    String shown() { return at; }

    // ---- the connection: one session, a few lanes in it, since a lane does one thing at a time

    private Session link; private final Deque<ChannelSftp> idle = new ArrayDeque<ChannelSftp>(); private final Semaphore room = new Semaphore(LANES, true); private volatile boolean over, refused; private volatile long used;
    private synchronized Session line() throws IOException {
        if (over) throw new ConnectException("closed"); if (refused) throw new ApiError(400, "SYNO.API.Auth"); /* asking again with the same password would only get the phone banned */ if (link != null && link.isConnected()) return link; idle.clear();
        try { link = Ssh.link(host, port, user, pass, null, known); used = System.currentTimeMillis(); watch(link); return link; } catch (Ssh.AuthError e) { refused = true; throw new ApiError(400, "SYNO.API.Auth"); }
        catch (Ssh.KeyError e) { throw new IOException((e.changed ? "ANYCHANGED " : "ANYKEY ") + e.fp); }
    }
    /** Nobody asks for anything: the session goes, or it would keep the radio of the phone awake. */
    private void watch(final Session s) { Thread t = new Thread("any idle") { public void run() { try { while (s.isConnected()) { Thread.sleep(IDLE / 4); boolean quiet = room.availablePermits() == LANES && busy.get() == 0 && System.currentTimeMillis() - used > IDLE; for (Job j : jobs.values()) quiet &= j.done; if (quiet) { synchronized (Any.this) { if (link == s) { link = null; idle.clear(); } } s.disconnect(); } } } catch (InterruptedException e) { } } }; t.setDaemon(true); t.start(); }
    synchronized boolean quiet() { return link == null; }
    static long IDLE = 120000; private final java.util.concurrent.atomic.AtomicInteger busy = new java.util.concurrent.atomic.AtomicInteger();
    private ChannelSftp take() throws IOException {
        used = System.currentTimeMillis(); try { if (!room.tryAcquire(45, java.util.concurrent.TimeUnit.SECONDS)) throw new SocketTimeoutException("lanes"); } catch (InterruptedException e) { throw new InterruptedIOException(); } boolean ok = false;
        try { for (int i = 0; ; i++) { Session s = line(); synchronized (this) { ChannelSftp c; while ((c = idle.poll()) != null) if (c.isConnected()) { ok = true; return c; } }
            try { ChannelSftp c = (ChannelSftp) s.openChannel("sftp"); c.connect(12000); ok = true; return c; }
            catch (JSchException e) { if (s.isConnected() && i > 0) throw new IOException("ANYSFTP"); if (i > 0) throw new ConnectException("ssh"); if (!s.isConnected()) continue; } } } // the session may have died without telling
        finally { if (!ok) room.release(); }
    }
    /** A lane may be let go from any thread, also from the one that draws, and closing it talks to the network. */
    private void give(final ChannelSftp c, boolean whole) { used = System.currentTimeMillis(); if (whole && c.isConnected()) { synchronized (this) { idle.push(c); } room.release(); return; } Thread t = new Thread("any lane") { public void run() { try { c.disconnect(); } finally { room.release(); } } }; t.setDaemon(true); t.start(); }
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
    /** root: by way of sudo, which takes the password from its input, so that it is never seen in a command line; the command itself gets an empty input. */
    String exec(String cmd, Job j, boolean root) throws IOException {
        ChannelExec x = null; busy.incrementAndGet(); used = System.currentTimeMillis(); String pid = null; Session s = line(); boolean sudo = root && !user.equals("root");
        try { x = (ChannelExec) s.openChannel("exec"); String c = "exec </dev/null; PATH=$PATH:/usr/local/bin:/usr/bin:/bin:/usr/local/sbin:/usr/sbin:/sbin; export PATH; echo \"PID $$\"; " + cmd; x.setCommand((sudo ? "sudo -k -S -p '' -- " : "exec ") + "/bin/sh -c " + sh(c)); ByteArrayOutputStream bad = new ByteArrayOutputStream(), o = new ByteArrayOutputStream(); x.setErrStream(bad); InputStream in = x.getInputStream(); OutputStream w = x.getOutputStream(); x.connect(12000);
            if (sudo) w.write((pass + "\n").getBytes("UTF-8")); w.close(); byte[] b = new byte[8192]; long halt = 0, end = System.currentTimeMillis() + (j == null ? 60000 : 24 * 3600000L);
            for (;;) { while (in.available() > 0) { int n = in.read(b); if (n < 0) break; if (o.size() < 4 << 20) o.write(b, 0, n); } if (x.isClosed() && in.available() <= 0) break; if (pid == null) { java.util.regex.Matcher m = PID.matcher(o.toString("UTF-8")); if (m.find()) pid = m.group(1); }
                if (j != null && j.stop) { if (halt == 0) halt = System.currentTimeMillis() + 5000; /* stopped in its first moments: the command is already on its way, and only its number can end it */ if (pid != null) stop(s, pid); if (pid != null || System.currentTimeMillis() > halt) throw new Halt(); } if (!s.isConnected()) throw new SocketException("connection lost"); if (System.currentTimeMillis() > end) { if (pid != null && !sudo) stop(s, pid); throw new SocketTimeoutException("command"); } Thread.sleep(30); }
            int code = x.getExitStatus(); if (code != 0) { String e = bad.toString("UTF-8").toLowerCase(Locale.ROOT); throw new ApiError(sudo && (pid(o) == null) ? 9011 : code == 127 ? 102 : code == 17 ? 1805 : code >= 90 && code < 100 ? 9000 + code : e.contains("no space") ? 416 : e.contains("denied") || e.contains("must be root") || e.contains("not permitted") ? 407 : e.contains("read-only") ? 411 : 9000, "SSH"); }
            return o.toString("UTF-8").replaceFirst("^PID \\d+\n", "");
        } catch (JSchException e) { if (!s.isConnected()) throw new SocketException("connection lost"); throw new ApiError(9010, "SSH"); } catch (InterruptedException e) { throw new InterruptedIOException(); } finally { busy.decrementAndGet(); used = System.currentTimeMillis(); if (x != null) x.disconnect(); }
    }
    private static final java.util.regex.Pattern PID = java.util.regex.Pattern.compile("^PID (\\d+)\n"); private static String pid(ByteArrayOutputStream o) throws IOException { java.util.regex.Matcher m = PID.matcher(o.toString("UTF-8")); return m.find() ? m.group(1) : null; }
    /** The end of the channel does not end the command: without this "stopped" would not be true. */
    private static void stop(Session s, String pid) { ChannelExec x = null; try { x = (ChannelExec) s.openChannel("exec"); x.setCommand("exec /bin/sh -c 'pkill -TERM -P " + pid + "; kill -TERM " + pid + "'"); x.connect(8000); for (int i = 0; i < 60 && !x.isClosed(); i++) Thread.sleep(50); } catch (JSchException e) { } catch (InterruptedException e) { } finally { if (x != null) x.disconnect(); } }
    /** The beginning of a script that works beside the place where its result goes: what is unfinished is taken away however it ends. */
    private static String beside(String box, String tail) { return "t=" + sh(box + "/.polka-" + Long.toHexString(System.nanoTime()) + tail) + "; trap 'rm -rf -- \"$t\"' EXIT; trap 'exit 143' TERM HUP INT; "; }

    // ---- names: "/media/films" is what the page says, where it lies is known here

    private static ApiError bad() { return new ApiError(418, "SFTP"); }
    private static void sane(String name) throws IOException { if (name.length() == 0 || name.equals(".") || name.equals("..") || name.indexOf('/') >= 0 || name.indexOf(0) >= 0) throw bad(); }
    private boolean many() { return at.endsWith("/*"); }
    private String above() { return many() ? at.substring(0, at.length() - 2) : at.substring(0, at.lastIndexOf('/')); }
    private void placed() throws IOException { if (at == null) hello(); }
    String real(String p) throws IOException {
        placed(); if (!p.startsWith("/") || p.length() < 2) throw bad(); String[] l = p.substring(1).split("/", -1); for (String n : l) sane(n);
        if (!many() && !l[0].equals(base(at))) throw new ApiError(408, "SFTP"); if (l.length > 1 && l[1].equals("#recycle")) p = "/" + l[0] + "/" + bin(l[0]) + p.substring(l[0].length() + 10); return above() + p;
    }
    /** What is deleted goes here, inside the same shared folder. One that is already there, as on disks that came from a Synology, is used as it is. */
    static final String BIN = ".polka-recycle"; private final Map<String, String> bins = new ConcurrentHashMap<String, String>();
    private String bin(final String share) throws IOException { String b = bins.get(share); if (b == null) { final String p = above() + "/" + share + "/#recycle"; b = new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException { SftpATTRS a = or(c, p); return a != null && a.isDir(); } }.go(407) ? "#recycle" : BIN; bins.put(share, b); } return b; }
    static boolean binned(String p) { return p.matches("(?s)/[^/]+/#recycle(/.*)?"); }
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
        for (Object o : c.ls(esc(real) + "/")) { ChannelSftp.LsEntry e = (ChannelSftp.LsEntry) o; String n = e.getFilename(); if (n.equals(".") || n.equals("..")) continue; SftpATTRS a = e.getAttrs(); if (a.isLink()) try { a = seen(c, real + "/" + n); } catch (SftpException x) { if (!c.isConnected() || x.getCause() instanceof IOException) throw x; /* half a list must not pass for a whole one: a sync would take the rest for deleted */ continue; } if (a.isDir() || a.isReg()) r.add(new Object[] { n, a }); } return r;
    }
    private JSONObject shares() throws IOException { placed(); return new Work<JSONObject>() { JSONObject run(ChannelSftp c) throws SftpException, IOException { try {
        List<Object[]> l; if (many()) l = ls(c, above().length() == 0 ? "/" : above()); else { l = new ArrayList<Object[]>(); l.add(new Object[] { base(at), seen(c, at) }); } JSONArray r = new JSONArray(); int n = 0;
        for (Object[] e : l) { String s = (String) e[0]; SftpATTRS a = (SftpATTRS) e[1]; if (!a.isDir() || many() && s.startsWith(".")) continue; JSONObject o = item("/" + s, a); long[] v = n++ < 40 ? space(c, above() + "/" + s) : null; if (v != null) o.getJSONObject("additional").put("volume_status", new JSONObject().put("totalspace", v[0]).put("freespace", v[1]).put("readonly", false)); r.put(o); }
        return new JSONObject().put("shares", r).put("total", r.length()); } catch (JSONException e) { throw new IOException(e); } } }.go(408); }
    /** The whole and the free space where this folder lies; null when the server does not say. */
    private static long[] space(ChannelSftp c, String real) { try { SftpStatVFS v = c.statVFS(esc(real)); return v.getSize() > 0 ? new long[] { v.getSize() * 1024, v.getAvailForNonRoot() * 1024 } : null; } catch (SftpException e) { return null; } }
    private JSONObject folder(final String p) throws IOException { final String real = real(p); return new Work<JSONObject>() { JSONObject run(ChannelSftp c) throws SftpException, IOException { try { JSONArray r = new JSONArray(); for (Object[] e : ls(c, real)) if (!((String) e[0]).equals(BIN)) r.put(item(p + "/" + e[0], (SftpATTRS) e[1])); return new JSONObject().put("files", r).put("total", r.length()).put("offset", 0); } catch (JSONException e) { throw new IOException(e); } } }.go(408); }
    private JSONObject about(final List<String> l) throws IOException { final Map<String, String> where = new HashMap<String, String>(); for (String p : l) try { where.put(p, real(p)); } catch (ApiError e) { if (e.code != 408 && e.code != 418) throw e; } return new Work<JSONObject>() { JSONObject run(ChannelSftp c) throws SftpException, IOException { try { JSONArray r = new JSONArray(); for (String p : l) { String real = where.get(p); if (real == null) { r.put(new JSONObject().put("path", p).put("code", 408)); continue; } try { r.put(full(p, real, seen(c, real))); } catch (SftpException e) { if (e.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) throw e; r.put(new JSONObject().put("path", p).put("code", 408)); } } return new JSONObject().put("files", r); } catch (JSONException e) { throw new IOException(e); } } }.go(408); }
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
    /** Only a new name within the same file system. If that does not work nothing is deleted: whoever asked decides whether it may be for ever. */
    private void toBin(List<String> l, Job j) throws IOException {
        j.all = l.size(); String day = new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.ROOT).format(new Date());
        for (final String p : l) { on(j); if (binned(p)) { delete(Collections.singletonList(p), null); j.n++; continue; } final String from = below(p), share = p.substring(1, p.indexOf('/', 1)), rel = p.substring(share.length() + 1), to = real("/" + share + "/#recycle") + rel; int k = to.lastIndexOf('.'), c = to.lastIndexOf('/'); if (k <= c + 1) k = to.length(); final String other = to.substring(0, k) + " (" + day + ")" + to.substring(k);
            new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { c.lstat(esc(from)); deep(c, dir(to)); String dst = or(c, to) == null ? to : other; if (or(c, dst) != null) throw new ApiError(9020, "SFTP"); try { c.rename(esc(from), esc(dst)); } catch (SftpException e) { if (e.id == ChannelSftp.SSH_FX_FAILURE && c.isConnected()) throw new ApiError(9020, "SFTP"); throw e; } return null; } }.go(9020); j.n++; }
    }
    private void delete(final List<String> l, final Job j) throws IOException { if (j != null) j.all = l.size(); final List<String> r = new ArrayList<String>(); for (String p : l) r.add(below(p)); new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { for (String p : r) { wipe(c, p, c.lstat(esc(p)), j); if (j != null) j.n++; } return null; } }.go(407); }

    /** Within one file system a move is a new name. Copying is done by the NAS itself: through the phone it would go there and back. */
    private void carry(List<String> l, String to, boolean over, boolean move, Job j) throws IOException {
        j.all = l.size(); final String box = real(to); for (String p : l) { final String from = move ? below(p) : real(p), dst = box + "/" + base(from); on(j);
            if (dst.equals(from) || (dst + "/").startsWith(from + "/")) throw bad();
            boolean there = new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException { return or(c, dst) != null; } }.go(407);
            if (there && !over) { j.n++; continue; }
            boolean moved = move && !there && new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException { try { c.rename(esc(from), esc(dst)); return true; } catch (SftpException e) { if (e.id == ChannelSftp.SSH_FX_FAILURE && c.isConnected()) return false; throw e; } } }.go(1200);
            if (!moved) { String a = sh(from), b = sh(dst); exec(beside(box, "") + "if [ -d " + a + " ] && [ ! -L " + a + " ] && [ -d " + b + " ]; then cp -a -- " + a + "/. " + b + "/; elif [ -d " + b + " ]; then exit 17; else cp -a -- " + a + " \"$t\" && " + (over ? "" : "[ ! -e " + b + " ] && ") + "mv -f -- \"$t\" " + b + "; fi", j, false); if (move) { on(j); delete(Collections.singletonList(p), null); } }
            j.n++;
        }
    }
    private static final Set<String> DULL = new HashSet<String>(Arrays.asList(BIN, "#recycle", "@eaDir", ".zfs", ".snapshot", ".snapshots", ".Trash-1000", "lost+found"));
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
            if (api.equals("SYNO.FileStation.Rename")) { List<String> l = all(p.get("path")), n = all(p.get("name")); for (int i = 0; i < l.size(); i++) { sane(n.get(i)); final String a = below(l.get(i)), b = dir(a) + "/" + n.get(i); new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { SftpATTRS there = or(c, b); if (there != null && !a.equals(b)) { boolean own = a.equalsIgnoreCase(b); if (own) for (Object x : c.ls(esc(dir(b)) + "/")) if (((ChannelSftp.LsEntry) x).getFilename().equals(base(b))) own = false; if (!own) throw new ApiError(414, "SFTP"); } c.rename(esc(a), esc(b)); return null; } }.go(1200); } return new JSONObject(); }
            if (method.equals("status") || method.equals("list") && api.endsWith(".Search")) { Job j = job(one(p.get("taskid"))); JSONObject o = new JSONObject().put("finished", j.done).put("progress", j.all > 0 ? (double) j.n / j.all : 0); if (j.code != 0) { if (j.code == 9001) throw new SocketException("connection lost"); o.put("error", new JSONObject().put("code", j.code)); }
                if (api.endsWith(".Search")) synchronized (j.found) { o.put("files", new JSONArray(j.found.toString())).put("total", j.found.length()); } if (api.endsWith(".DirSize")) o.put("total_size", j.bytes).put("num_file", j.files).put("num_dir", j.dirs); return o; }
            if (method.equals("stop") || method.equals("clean")) { for (String id : all(p.get("taskid"))) { Job j = jobs.get(id); if (j != null) { j.stop = true; if (method.equals("clean")) jobs.remove(id); } } return new JSONObject(); }
            if (api.equals("SYNO.FileStation.Delete")) { final List<String> l = all(p.get("path")); if (method.equals("delete")) { delete(l, null); return new JSONObject(); } if ("true".equals(p.get("bin"))) return start(new Doing() { public void run(Job j) throws Exception { toBin(l, j); } }); return start(new Doing() { public void run(Job j) throws Exception { delete(l, j); } }); }
            if (api.equals("SYNO.FileStation.CopyMove")) { final List<String> l = all(p.get("path")); final String to = one(p.get("dest_folder_path")); final boolean over = "true".equals(p.get("overwrite")), move = "true".equals(p.get("remove_src")); return start(new Doing() { public void run(Job j) throws Exception { carry(l, to, over, move, j); } }); }
            if (api.equals("SYNO.FileStation.Compress")) { final String to = one(p.get("dest_file_path")), box = real(dir(to)), dst = sh(real(to)), f = one(p.get("format")); StringBuilder b = new StringBuilder(); for (String x : all(p.get("path"))) { if (!dir(x).equals(dir(to))) throw bad(); real(x); b.append(' ').append(sh("./" + base(x))); }
                final String cmd = beside(box, f.equals("zip") ? ".zip" : ".tar.gz") + (f.equals("zip") ? "command -v zip >/dev/null || exit 91; " : "") + "cd " + sh(box) + " && " + (f.equals("zip") ? "zip -q -r -y \"$t\"" + b : "tar -czf \"$t\" --" + b) + " && { [ ! -e " + dst + " ] || exit 17; } && mv -- \"$t\" " + dst; return start(new Doing() { public void run(Job j) throws Exception { exec(cmd, j, false); } }); }
            if (api.equals("SYNO.FileStation.Extract")) { final String path = one(p.get("file_path")), from = real(path), a = sh(from), z = "/proc/self/fd/3 3< " + sh(from); /* unzip takes a name for a pattern, a number has nothing in it to take */ final boolean zip = path.toLowerCase(Locale.ROOT).endsWith(".zip");
                if (method.equals("list")) { String[] l = exec("[ -r " + a + " ] || exit 96; " + (zip ? "command -v unzip >/dev/null || exit 92; unzip -Z1 " + z : "tar -tf " + a) + " > /dev/null || exit 93; " + (zip ? "unzip -Z1 " + z : "tar -tf " + a) + " | head -n 1000", null, false).split("\n"); JSONArray r = new JSONArray(); for (String n : l) if (n.length() > 0 && !n.equals("./")) r.put(new JSONObject().put("name", n.replaceAll("^\\./|/$", "")).put("is_dir", n.endsWith("/"))); return new JSONObject().put("items", r).put("total", r.length()); }
                String box = real(one(p.get("dest_folder_path"))); /* into an empty folder first: names that are taken stay as they are */ final String cmd = beside(box, "") + (zip ? "command -v unzip >/dev/null || exit 92; " : "") + "mkdir -- \"$t\" && " + (zip ? "unzip -q -o -d \"$t\" " + z : "tar -xof " + a + " -C \"$t\"") + " || exit 93; [ \"$(id -u)\" != 0 ] || chown -R \"$(stat -c %u:%g " + sh(box) + ")\" \"$t\"; n=0; for x in \"$t\"/* \"$t\"/.[!.]*; do [ -e \"$x\" ] || [ -L \"$x\" ] || continue; y=" + sh(box) + "/${x##*/}; if [ -e \"$y\" ] || [ -L \"$y\" ]; then n=1; else mv -- \"$x\" \"$y\" || exit 1; fi; done; [ $n = 0 ] || exit 94"; return start(new Doing() { public void run(Job j) throws Exception { exec(cmd, j, false); } }); }
            if (api.equals("SYNO.FileStation.DirSize")) { final List<String> l = all(p.get("path")); return start(new Doing() { public void run(final Job j) throws Exception { for (String f : l) walk(f, j, new Met() { public void at(String x, SftpATTRS a) { if (a.isDir()) j.dirs++; else { j.files++; j.bytes += a.getSize(); } } }); } }); }
            if (api.equals("SYNO.FileStation.Search")) { final List<String> l = all(p.get("folder_path")); final java.util.regex.Pattern q = like(one(p.get("pattern"))); final boolean only = "file".equals(one(p.get("filetype"))), deep = !"false".equals(p.get("recursive")); return start(new Doing() { public void run(final Job j) throws Exception { for (final String f : l) walk(f, j, new Met() { public void at(String x, SftpATTRS a) throws IOException { if (!deep && !dir(x).equals(f)) throw new Halt(); if (only && a.isDir() || !q.matcher(base(x)).matches()) return; synchronized (j.found) { try { j.found.put(item(x, a)); } catch (JSONException e) { } if (j.found.length() >= 1000) throw new Halt(); } } }); } }); }
            if (api.equals("SYNO.FileStation.MD5") && method.equals("start")) throw new ApiError(102, api);
            if (api.equals("SYNO.Core.System.Utilization")) return load(); if (api.equals("SYNO.Core.System")) return system();
        } catch (JSONException e) { throw bad(); }
        throw new ApiError(102, api); // there is no such thing on this NAS
    }
    private void mkdir(final String real, final boolean parents) throws IOException { new Work<Void>() { Void run(ChannelSftp c) throws SftpException, IOException { SftpATTRS a = or(c, real); if (a != null) { if (parents && seen(c, real).isDir()) return null; throw new ApiError(414, "SFTP"); } if (parents) deep(c, dir(real)); c.mkdir(real); own(c, real); return null; } }.go(1100); }
    /** Folders on the way, but never one at the top: a pool that is not mounted would get a folder of its name on the system disk. */
    private void deep(ChannelSftp c, String real) throws SftpException { if (or(c, real) != null) return; if (dir(real).length() <= above().length()) throw new SftpException(ChannelSftp.SSH_FX_NO_SUCH_FILE, real); deep(c, dir(real)); c.mkdir(real); own(c, real); }
    /** What root makes would be closed to the others: it gets the owner and the rights of the folder it lies in, as Unraid itself does. */
    private static void own(ChannelSftp c, String real) { try { SftpATTRS a = c.lstat(esc(real)), b = seen(c, dir(real)); if (a.getUId() != 0 || a.isLink() || b.getUId() == 0 && b.getGId() == a.getGId()) return; c.chgrp(b.getGId(), esc(real)); c.chown(b.getUId(), esc(real)); c.chmod(b.getPermissions() & (a.isDir() ? 0777 : 0666), esc(real)); } catch (SftpException e) { /* the file itself is there */ } }

    // ---- how it is doing: a Linux tells that in files

    private String text(final String real) throws IOException { return new Work<String>() { String run(ChannelSftp c) throws SftpException, IOException { InputStream in = c.get(real); try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0 && o.size() < 1 << 18) o.write(b, 0, n); return o.toString("UTF-8"); } finally { in.close(); } } }.go(102); }
    private long[] cpu, net; private long netAt;
    private synchronized JSONObject load() throws IOException, JSONException {
        String[] c = text("/proc/stat").split("\n")[0].trim().split("\\s+"); long all = 0, idle = 0; for (int i = 1; i < c.length && i < 9; i++) { long v = Long.parseLong(c[i]); all += v; if (i == 4 || i == 5) idle += v; } long[] was = cpu; cpu = new long[] { all, idle }; int busy = was == null || all <= was[0] ? 0 : (int) Math.round(100.0 * (all - was[0] - idle + was[1]) / (all - was[0]));
        long total = 0, free = -1; for (String l : text("/proc/meminfo").split("\n")) { String[] w = l.split("\\s+"); if (w[0].equals("MemTotal:")) total = Long.parseLong(w[1]); else if (w[0].equals("MemAvailable:")) free = Long.parseLong(w[1]); }
        long rx = 0, tx = 0, now = System.nanoTime(); for (String l : text("/proc/net/dev").split("\n")) { int k = l.indexOf(':'); if (k < 0 || !l.substring(0, k).trim().matches("(e(th|n|m)|wl|ib)\\w*")) continue; String[] w = l.substring(k + 1).trim().split("\\s+"); rx += Long.parseLong(w[0]); tx += Long.parseLong(w[8]); } double s = net == null ? 0 : (now - netAt) / 1e9; long[] n = net; net = new long[] { rx, tx }; netAt = now;
        return new JSONObject().put("cpu", new JSONObject().put("user_load", busy).put("system_load", 0).put("other_load", 0)).put("memory", new JSONObject().put("real_usage", total > 0 && free >= 0 ? Math.round(100.0 * (total - free) / total) : 0).put("total_real", total)).put("network", new JSONArray().put(new JSONObject().put("device", "total").put("rx", s > 0 ? Math.max(0, Math.round((rx - n[0]) / s)) : 0).put("tx", s > 0 ? Math.max(0, Math.round((tx - n[1]) / s)) : 0)));
    }
    private JSONObject system() throws IOException, JSONException { if (at == null || !looked) hello(); JSONObject o = new JSONObject().put("model", kind).put("at", at); try { long s = (long) Double.parseDouble(text("/proc/uptime").split(" ")[0]); o.put("up_time", s / 3600 + ":" + s / 60 % 60 + ":" + s % 60); } catch (IOException e) { if (!(e instanceof ApiError)) throw e; } catch (NumberFormatException e) { } return o; }
    private volatile String kind = "", asked = ""; private volatile boolean looked;
    /** The person has said what system this is. */
    Any as(String k) { asked = k == null ? "" : k; if (asked.length() > 0) kind = asked; return this; }
    String kind() { return kind; }
    /** Looks where the files are and what kind of system it is. */
    @Override void hello() throws IOException { new Work<Void>() {
        boolean has(ChannelSftp c, String p) throws SftpException { try { c.stat(p); return true; } catch (SftpException e) { if (!c.isConnected()) throw e; return false; } }
        boolean any(ChannelSftp c, String p, String like) throws SftpException { try { for (Object[] e : ls(c, p)) if (((SftpATTRS) e[1]).isDir() && ((String) e[0]).matches(like)) return true; } catch (SftpException e) { if (!c.isConnected()) throw e; } return false; }
        Void run(ChannelSftp c) throws SftpException, IOException {
            String h = tidy(c.getHome()); boolean un = has(c, "/mnt/user"), tos = has(c, "/Volume1"), omv = has(c, "/etc/openmediavault"), tn = has(c, "/usr/bin/midclt") || has(c, "/data/freenas-v1.db"); if (asked.length() > 0) { un = asked.equals("Unraid"); tn = asked.equals("TrueNAS"); tos = asked.equals("TerraMaster"); omv = asked.equals("OpenMediaVault"); } else kind = un ? "Unraid" : tn ? "TrueNAS" : tos ? "TerraMaster" : omv ? "OpenMediaVault" : has(c, "/etc/pve") ? "Proxmox (SSH)" : "";
            String a = un && has(c, "/mnt/user") ? "/mnt/user/*" : tos && has(c, "/Volume1") ? "/Volume1/*" : tn && any(c, "/mnt", "[^.].*") ? "/mnt/*" : omv && any(c, "/srv", "(dev-disk-|mergerfs|remotemount).*") ? "/srv/*" : h; if (at != null) { a = at; if (!seen(c, many() ? above().length() == 0 ? "/" : above() : at).isDir()) throw new ApiError(408, "SFTP"); } at = a; looked = true; return null; } }.go(408); }

    // ---- the content of files

    private static String quote(String v) { return "\"" + v + "\""; }
    @Override public HttpURLConnection open(String api, int ver, String method, Map<String, String> p, String range) throws IOException {
        if (api.startsWith("IMMICH.")) return super.open(api, ver, method, p, range); final String path; try { path = one(p.get("path")); } catch (JSONException e) { throw bad(); }
        if (api.equals("SYNO.FileStation.Thumb")) return new Reply(small(path)); if (!api.equals("SYNO.FileStation.Download")) throw new ApiError(102, api);
        String real = real(path); ChannelSftp c = take(); boolean ok = false;
        try { SftpATTRS a = seen(c, real); if (a.isDir() && range == null) { give(c, true); ok = true; return new Reply(zip(path)); } if (!a.isReg()) throw new ApiError(408, "SFTP"); long size = a.getSize(), from = 0, to = size - 1; boolean part = false;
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
    }
    /** An answer that looks like one of a web server to those who read files. */
    private static final class Reply extends HttpURLConnection {
        private final InputStream in; private final Map<String, String> h = new HashMap<String, String>(); private final boolean part;
        Reply(byte[] b) throws IOException { super(null); in = new ByteArrayInputStream(b); part = false; h.put("content-length", String.valueOf(b.length)); h.put("content-type", "image/jpeg"); }
        Reply(InputStream in) { super(null); this.in = in; part = false; h.put("content-type", "application/zip"); h.put("content-disposition", "attachment"); }
        Reply(InputStream in, long n, SftpATTRS a, String range, String name) { super(null); this.in = in; part = range != null; if (part) h.put("content-range", range); h.put("content-length", String.valueOf(n)); h.put("accept-ranges", "bytes"); h.put("etag", quote(Long.toHexString(a.getMTime() & 0xffffffffL) + "-" + Long.toHexString(a.getSize()))); String t = URLConnection.guessContentTypeFromName(name); h.put("content-type", t == null ? "application/octet-stream" : t); }
        @Override public int getResponseCode() { return part ? 206 : 200; } @Override public InputStream getInputStream() { return in; } @Override public String getHeaderField(String k) { return h.get(String.valueOf(k).toLowerCase(Locale.ROOT)); }
        @Override public String getContentType() { return h.get("content-type"); } @Override public int getContentLength() { try { return Integer.parseInt(h.get("content-length")); } catch (NumberFormatException e) { return -1; } } @Override public String getContentEncoding() { return null; }
        @Override public void disconnect() { try { in.close(); } catch (IOException e) { } } @Override public boolean usingProxy() { return false; } @Override public void connect() { }
    }
    /** A folder as one archive, packed on the way. Where it breaks off the reader is told: half an archive must not pass for a whole one. */
    private InputStream zip(final String path) throws IOException {
        final PipedOutputStream to = new PipedOutputStream(); final Throwable[] bad = { null }; final Job j = new Job();
        final PipedInputStream in = new PipedInputStream(to, 1 << 17) { @Override public int read(byte[] b, int o, int n) throws IOException { int r = super.read(b, o, n); if (r < 0 && bad[0] != null) { if (bad[0] instanceof IOException) throw (IOException) bad[0]; throw new IOException(bad[0]); } return r; } @Override public void close() throws IOException { j.stop = true; super.close(); } };
        final String root = base(path); Thread t = new Thread("any zip") { public void run() { java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(to); z.setLevel(1); try {
            z.putNextEntry(new java.util.zip.ZipEntry(root + "/")); z.closeEntry(); pack(path, root, j, z); z.close(); } catch (Throwable e) { bad[0] = e; try { to.close(); } catch (IOException x) { } } } }; t.setDaemon(true); t.start(); return in;
    }
    private void pack(String p, String as, Job j, java.util.zip.ZipOutputStream z) throws IOException, JSONException {
        JSONArray l = folder(p).getJSONArray("files"); byte[] b = new byte[65536];
        for (int i = 0; i < l.length(); i++) { on(j); JSONObject f = l.getJSONObject(i); String n = f.getString("name"), at = f.getString("path"); if (DULL.contains(n) || n.startsWith(".polka-") || link(at)) continue; java.util.zip.ZipEntry e = new java.util.zip.ZipEntry(as + "/" + n + (f.getBoolean("isdir") ? "/" : "")); e.setTime(f.getJSONObject("additional").getJSONObject("time").getLong("mtime") * 1000); z.putNextEntry(e);
            if (f.getBoolean("isdir")) { z.closeEntry(); pack(at, as + "/" + n, j, z); continue; } HttpURLConnection c = open("SYNO.FileStation.Download", 2, "download", fileParams(at), null); try { long want = Long.parseLong(c.getHeaderField("content-length")), got = 0; InputStream in = c.getInputStream(); int k; while ((k = in.read(b)) > 0) { on(j); z.write(b, 0, k); got += k; } if (got != want) throw new EOFException("short"); } finally { c.disconnect(); } z.closeEntry(); }
    }
    private boolean link(String p) throws IOException { final String r = real(p); return new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException { return c.lstat(esc(r)).isLink(); } }.go(408); }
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
        sane(name); final String box = real(folder), to0 = box + "/" + name; return new Work<Boolean>() { Boolean run(ChannelSftp c) throws SftpException, IOException {
            SftpATTRS old = or(c, to0); if (old != null && !overwrite) return false; String to = to0; if (old != null && old.isLink()) { to = c.realpath(esc(to0)); old = or(c, to); if (old == null) throw new ApiError(408, "SFTP"); } /* what a link leads to is changed, the link stays */ String part = dir(to) + "/.polka-" + UUID.randomUUID().toString().substring(0, 8) + ".part";
            if (old != null && seen(c, to).isDir()) throw new ApiError(414, "SFTP"); deep(c, box); boolean ok = false; InputStream in = src.open();
            try { long d = 0; OutputStream o = c.put(esc(part), (SftpProgressMonitor) null, ChannelSftp.OVERWRITE); try { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) { o.write(b, 0, n); d += n; pr.at(d); } } finally { shut(o); } if (d != size || c.stat(esc(part)).getSize() != size) throw new SizeError();
                if (mtime > 0) c.setMtime(esc(part), (int) (mtime / 1000)); if (old != null && !old.isLink()) try { c.chmod(old.getPermissions() & 07777, esc(part)); } catch (SftpException e) { } else if (old == null) own(c, part);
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
            try { for (int i = 0; i < n; i += 65536) { o.write(b, i, Math.min(65536, n - i)); pr.at(Math.min(n, i + 65536)); } } finally { shut(o); } if (last) { own(c, part); if (mtime > 0) c.setMtime(esc(part), (int) (mtime / 1000)); } return "at" + (at + n);
        } }.go(1800);
    }
    /** By the NAS itself; where it does not run commands the file is read through. */
    @Override public String md5(String path) throws IOException {
        String f = sh(real(path)); if (!mute) try { String r = exec("md5sum -- " + f + " || md5 -q " + f, null, false).trim().replaceFirst("^\\\\", ""); if (r.matches("(?s)[0-9a-f]{32}.*")) return r.substring(0, 32); } catch (ApiError e) { if (e.code == 407 || e.code == 400) throw e; mute = e.code == 9010; }
        try { final java.security.MessageDigest d = java.security.MessageDigest.getInstance("MD5"); download(path, new OutputStream() { @Override public void write(int b) { d.update((byte) b); } @Override public void write(byte[] b, int o, int n) { d.update(b, o, n); } }, new Progress() { public void at(long n) { } }); StringBuilder b = new StringBuilder(); for (byte x : d.digest()) b.append(String.format("%02x", x)); return b.toString(); } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }
    private volatile boolean mute;

    // ---- what the rest of the app asks about the way to the NAS

    @Override public void logout() { over = true; Session s; synchronized (this) { s = link; link = null; idle.clear(); } for (Job j : jobs.values()) j.stop = true; if (s != null) s.disconnect(); }
    @Override public boolean alive() { Socket s = new Socket(); try { s.connect(new InetSocketAddress(host, port), 4000); return true; } catch (IOException e) { return false; } finally { try { s.close(); } catch (IOException e) { } } }
    /** After a change of network the old session would hang until its time runs out. */
    @Override public void fresh() { Session s; synchronized (this) { s = link; link = null; idle.clear(); } if (s != null) s.disconnect(); }
    @Override public String host() { return host; } @Override public List<String> hosts() { return new ArrayList<String>(Collections.singletonList(host)); }
    @Override public String story() { return "SFTP" + (kind.length() > 0 ? ", " + kind : ""); }

    // ---- what is wrong, for the look in the background
    /** The person has allowed the rights of an administrator for this NAS, also for the look in the background. */
    volatile boolean sudo;
    @Override boolean files() { return true; }
    @Override void ills(Look w) throws IOException {
        Ills.space(call("SYNO.FileStation.List", 2, "list_share", new HashMap<String, String>()).optJSONArray("shares"), w.now);
        try { Ills.disks(exec(AnyOps.DISKS, null, sudo), 55, w); } catch (IOException e) { w.missed("disk", e); w.stay("disk:", "smart:", "hot:", "vol:"); if (!(e instanceof ApiError)) throw e; }
        if (w.want("conts")) try { Ills.conts(exec(AnyOps.CONTS, null, sudo), w); } catch (ApiError e) { w.stay("cont:"); if (e.code != 102 && e.code != 407 && e.code != 9010) w.missed("cont", e); } // no Docker, or not for this user
    }
}
