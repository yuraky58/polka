// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import ru.polka.jsch.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;

/** Terminal session on the NAS. No Android classes here, so it is tested against a real sshd on a plain JVM. */
final class Ssh {
    interface Out { void text(String s) throws InterruptedException; void closed(String why); }
    /** The server key is new (known is null) or not the one seen before. Thrown before the password is sent. */
    static final class KeyError extends IOException {
        final String fp, type; final boolean changed;
        KeyError(String fp, String type, boolean changed) { super("host key"); this.fp = fp; this.type = type; this.changed = changed; }
    }
    static final class AuthError extends IOException { }

    private final Session session; private final ChannelShell shell; private final OutputStream in; private volatile boolean closing;

    private static final String[] KEYS = { "ecdsa-sha2-nistp256,ecdsa-sha2-nistp384,ecdsa-sha2-nistp521", "rsa-sha2-512,rsa-sha2-256", "ssh-ed25519", "ssh-rsa" }; // the last one signs with SHA-1: only for a server that has nothing else
    static { JSch.setConfig("xdh", Curve.X.class.getName()); JSch.setConfig("ssh-ed25519", Curve.Ed.class.getName()); }
    /** A NAS has several keys, and the one accepted earlier may be of another kind than the one offered first: ask for the others before calling it changed. */
    private static Session link(String host, int port, String user, String pass, Own key, String known) throws IOException {
        KeyError odd = null; IOException bad = null; String all = KEYS[0] + "," + KEYS[1] + "," + KEYS[2];
        for (int i = -1; i < KEYS.length; i++) try { return link(host, port, user, pass, key, known, i < 0 ? all : KEYS[i]); } catch (KeyError e) { if (odd == null) odd = e; if (known == null) break; } catch (IOException e) { String m = String.valueOf(e.getMessage()); if (i < 0 && m.startsWith("SSHALG server_host_key ")) { bad = e; i = KEYS.length - 2; } else if (m.startsWith("SSHBAD")) { if (bad == null) bad = e; } else if (odd == null && bad == null || !m.startsWith("SSHALG")) throw e; } // a kind of key this phone cannot check: another kind may do
        if (odd != null) throw odd; throw bad;
    }
    /** Signs in; the server key is checked before the password is sent. */
    private static Session link(String host, int port, String user, final String pass, Own key, final String known, String keys) throws IOException {
        final String[] seen = { null, "" }; JSch j = new JSch(); Session s = null; final boolean[] late = { false }; Thread dog = null;
        j.setHostKeyRepository(new HostKeyRepository() {
            public int check(String h, byte[] key) { seen[0] = fingerprint(key); seen[1] = kind(key); return seen[0].equals(known) ? OK : known == null ? NOT_INCLUDED : CHANGED; }
            public void add(HostKey k, UserInfo u) { }
            public void remove(String h, String t) { }
            public void remove(String h, String t, byte[] k) { }
            public String getKnownHostsRepositoryID() { return "polka"; }
            public HostKey[] getHostKey() { return new HostKey[0]; }
            public HostKey[] getHostKey(String h, String t) { return new HostKey[0]; }
        });
        try {
            s = j.getSession(user, host, port); Properties p = new Properties();
            p.put("StrictHostKeyChecking", "yes"); p.put("prefer_known_host_key_types", "no"); p.put("server_host_key", keys);
            p.put("PreferredAuthentications", key == null ? "password,keyboard-interactive" : pass == null ? "publickey" : "publickey,password,keyboard-interactive"); if (key != null) { j.addIdentity(key, null); p.put("PubkeyAcceptedAlgorithms", Own.KIND); }
            p.put("kex", "curve25519-sha256,curve25519-sha256@libssh.org,ecdh-sha2-nistp256,ecdh-sha2-nistp384,ecdh-sha2-nistp521,diffie-hellman-group-exchange-sha256,diffie-hellman-group16-sha512,diffie-hellman-group18-sha512,diffie-hellman-group14-sha256"); p.put("CheckKexes", ""); p.put("CheckSignatures", ""); p.put("CheckCiphers", "");
            String c = "aes256-ctr,aes192-ctr,aes128-ctr,aes256-gcm@openssh.com,aes128-gcm@openssh.com", m = "hmac-sha2-256-etm@openssh.com,hmac-sha2-512-etm@openssh.com,hmac-sha2-256,hmac-sha2-512";
            p.put("cipher.s2c", c); p.put("cipher.c2s", c); p.put("mac.s2c", m); p.put("mac.c2s", m);
            s.setConfig(p); if (pass != null) s.setPassword(pass); s.setUserInfo(new Answer(pass)); s.setServerAliveInterval(30000); dog = guard(s, late); s.connect(10000); if (late[0]) throw new SocketTimeoutException(); return s;
        } catch (JSchException e) { if (s != null) s.disconnect(); if (late[0]) throw new SocketTimeoutException(); throw why(e, known, seen); }
        catch (RuntimeException e) { if (s != null) s.disconnect(); throw odd(e, null); } catch (LinkageError e) { if (s != null) s.disconnect(); throw odd(e, null); } finally { if (dog != null) dog.interrupt(); }
    }
    static long LONGEST = 20000;
    /** The time limit of the library is for each read, so a server that keeps talking without ever coming to the point would hold it for ever. */
    private static Thread guard(final Session s, final boolean[] late) { Thread t = new Thread("ssh dog") { public void run() { try { Thread.sleep(LONGEST); } catch (InterruptedException e) { return; } late[0] = true; s.disconnect(); } }; t.setDaemon(true); t.start(); return t; }
    private static String kind(byte[] key) { String t = new String(key, 4, Math.min(32, key.length - 4)); return t.startsWith("ecdsa") ? "ecdsa" : t.startsWith("ssh-ed25519") ? "ed25519" : "rsa"; }
    /** A fault of our own: names the exception and the place, or the next one would have to be guessed again. */
    private static IOException odd(Throwable e, String m) { StackTraceElement[] t = e.getStackTrace(); return new IOException("SSHBAD " + ((m == null ? "" : m + " ") + e.getClass().getSimpleName() + (e.getMessage() == null || e.getMessage().equals(m) ? "" : ": " + e.getMessage()) + (t.length > 0 ? " @ " + t[0].getClassName().replaceAll(".*\\.", "") + "." + t[0].getMethodName() + (t.length > 1 ? " < " + t[1].getClassName().replaceAll(".*\\.", "") + "." + t[1].getMethodName() : "") : "")).replaceAll("\\s+", " ")); }
    /** What went wrong, told apart: a closed port, a NAS that hangs up at once and a lack of common ciphers need different cures. */
    private static IOException why(JSchException e, String known, String[] seen) {
        String m = String.valueOf(e.getMessage()); Throwable c = e.getCause();
        if (seen[0] != null && !seen[0].equals(known)) return new KeyError(seen[0], seen[1], known != null);
        if (e instanceof JSchAlgoNegoFailException) { JSchAlgoNegoFailException a = (JSchAlgoNegoFailException) e; return new IOException("SSHALG " + a.getAlgorithmName() + " " + a.getServerProposal()); }
        if (m.contains("Auth ") || m.contains("oo many auth")) return new AuthError();
        if (c instanceof ConnectException || c instanceof NoRouteToHostException || c instanceof UnknownHostException || c instanceof SocketTimeoutException) return (IOException) c;
        if (m.contains("socket is not established") || m.toLowerCase(Locale.ROOT).contains("timeout")) return new SocketTimeoutException(m);
        if (m.contains("closed by foreign host") || m.contains("invalid server's version") || c instanceof SocketException || c instanceof EOFException) return new IOException("SSHDROP");
        if (c instanceof IOException) return (IOException) c;
        return odd(c == null ? e : c, m);
    }
    /** The first of the addresses with an open port: at home that is not always the one the web API uses. */
    static String reach(List<String> hosts, final int port) throws IOException { return open(hosts, port, true).get(0); }
    private static volatile String good = "";
    /** The address behind which the known NAS is. From home the outside name often leads to the router, which may have an SSH of its own: a key it does not share with the NAS. No name or password is sent. */
    static String pick(List<String> hosts, int port, String known) throws IOException {
        if (known == null || known.length() == 0 || hosts.size() < 2) return reach(hosts, port); String g = good; if (g.startsWith(known + " ") && hosts.contains(g.substring(known.length() + 1))) { List<String> l = new ArrayList<String>(hosts); l.remove(g.substring(known.length() + 1)); l.add(0, g.substring(known.length() + 1)); hosts = l; }
        List<String> l = open(hosts, port, false); if (l.size() > 1) for (String h : l) for (String k : KEYS) try { link(h, port, "polka", "", null, null, k).disconnect(); } catch (KeyError e) { if (e.fp.equals(known)) { good = known + " " + h; return h; } } catch (IOException e) { /* this kind of key is not there */ }
        return l.get(0);
    }
    private static List<String> open(List<String> hosts, final int port, boolean first) throws IOException { List<String> r = new ArrayList<String>();
        final IOException[] bad = new IOException[hosts.size()]; Thread[] all = new Thread[hosts.size()]; long end = System.currentTimeMillis() + 7000; // all are tried at once, the order says only which one is preferred
        for (int i = 0; i < all.length; i++) { final int n = i; final String h = hosts.get(i); all[i] = new Thread("reach") { public void run() { Socket s = new Socket(); try { s.connect(new InetSocketAddress(h, port), 5000); } catch (IOException e) { bad[n] = e; } catch (RuntimeException e) { bad[n] = new IOException(e); } finally { try { s.close(); } catch (IOException e) { } } } }; all[i].setDaemon(true); all[i].start(); }
        for (int i = 0; i < all.length; i++) { try { all[i].join(Math.max(1, end - System.currentTimeMillis())); } catch (InterruptedException e) { throw new InterruptedIOException(); } if (!all[i].isAlive() && bad[i] == null) { r.add(hosts.get(i)); if (first) return r; } } // looking up a name has no limit of its own
        if (!r.isEmpty()) return r; throw bad[0] == null ? new SocketTimeoutException() : bad[0];
    }
    /** Goes as far as the key of the server, without a name or a password: enough to tell whether the terminal can work. */
    static String probe(String host, int port) throws IOException {
        try { link(host, port, "polka", "", null, null).disconnect(); return ""; } catch (KeyError e) { return e.type; }
    }
    static final class Result { int code = -1; String out = ""; boolean cut; }
    /** Commands saved before there was a switch for it, and those of Polka itself: the word sudo where a command may stand. */
    static boolean asks(String cmd) { return cmd.matches("(?s).*(^|[\\s;&|(])sudo\\s.*"); }
    /** One command without a terminal. With root, all of it runs as root: sudo takes the password from its input, and the command itself gets an empty input, so the password can never end up in a file. */
    static Result run(String host, int port, String user, String pass, Own key, String known, String cmd, boolean root, int seconds) throws IOException {
        if (root && pass == null) throw new AuthError(); Session s = link(host, port, user, pass, key, known);
        try {
            ChannelExec c = (ChannelExec) s.openChannel("exec");
            c.setCommand((root ? "sudo -S -p '' -- /bin/sh -c " + quote("exec </dev/null\n" + cmd) : cmd + "\n") + " 2>&1"); InputStream in = c.getInputStream(); OutputStream o = c.getOutputStream(); c.connect(10000);
            if (root) o.write((pass + "\n").getBytes("UTF-8")); o.close(); Result r = new Result(); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[8192]; long end = System.currentTimeMillis() + seconds * 1000L;
            for (;;) { while (in.available() > 0) { int n = in.read(x); if (n <= 0) break; if (b.size() < 200000) b.write(x, 0, n); else r.cut = true; } if (c.isClosed() && in.available() == 0) break; if (System.currentTimeMillis() > end) { r.code = -2; break; } try { Thread.sleep(60); } catch (InterruptedException e) { throw new InterruptedIOException(); } }
            if (r.code != -2) r.code = c.getExitStatus(); r.out = new String(b.toByteArray(), "UTF-8").replaceAll("\u001b\\[[0-9;?]*[A-Za-z]", ""); return r;
        } catch (JSchException e) { throw why(e, known, new String[] { known, "" }); } finally { s.disconnect(); }
    }
    static String quote(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    Ssh(String host, int port, String user, final String pass, Own key, final String known, int cols, int rows, final Out out) throws IOException {
        Session s = link(host, port, user, pass, key, known); ChannelShell c; InputStream from; OutputStream to;
        try {
            c = (ChannelShell) s.openChannel("shell");
            c.setPtyType("xterm-256color", cols, rows, 0, 0); c.setEnv("LANG", "en_US.UTF-8");
            from = c.getInputStream(); to = c.getOutputStream(); c.connect(10000);
        } catch (JSchException e) {
            s.disconnect();
            throw why(e, known, new String[] { known, "" });
        }
        session = s; shell = c; in = to;
        final Reader r = new InputStreamReader(from, "UTF-8");
        new Thread("ssh") { public void run() {
            String why = "";
            try { char[] b = new char[16384]; int n; while ((n = r.read(b)) > 0) out.text(new String(b, 0, n)); }
            catch (IOException e) { why = closing ? "" : "net"; }
            catch (InterruptedException e) { }
            session.disconnect(); out.closed(why);
        } }.start();
    }
    void write(String s) throws IOException { in.write(s.getBytes("UTF-8")); in.flush(); }
    void size(int cols, int rows) { shell.setPtySize(cols, rows, 0, 0); }
    void close() { closing = true; session.disconnect(); }

    /** The form that ssh-keygen prints: SHA256:... */
    static String fingerprint(byte[] key) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(key);
            String abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder b = new StringBuilder("SHA256:");
            for (int i = 0; i < d.length; i += 3) {
                int v = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
                b.append(abc.charAt(v >> 18)).append(abc.charAt(v >> 12 & 63)); if (i + 1 < d.length) b.append(abc.charAt(v >> 6 & 63)); if (i + 2 < d.length) b.append(abc.charAt(v & 63));
            }
            return b.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    private static final class Answer implements UserInfo, UIKeyboardInteractive {
        private final String pass; private int asked;
        Answer(String p) { pass = p; }
        public String getPassphrase() { return null; }
        public String getPassword() { return asked++ == 0 ? pass : null; }
        public boolean promptPassword(String m) { return pass != null && asked == 0; }
        public boolean promptPassphrase(String m) { return false; }
        public boolean promptYesNo(String m) { return false; }
        public void showMessage(String m) { }
        public String[] promptKeyboardInteractive(String d, String n, String i, String[] prompt, boolean[] echo) { return prompt.length == 0 ? new String[0] : pass != null && prompt.length == 1 && !echo[0] && asked++ < 2 ? new String[] { pass } : null; }
    }
}
