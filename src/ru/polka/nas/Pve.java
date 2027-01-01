// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/** ANY: Proxmox VE by its own API, always over https. The account is "name@realm" with a password, or "name@realm!token" with the secret of the token. Pure Java. */
final class Pve extends Other {
    static final String MARK = "pve://"; private final String base, host, user, pass; private final int port; private final Syno net;
    private volatile String ticket, csrf; private volatile long since; private volatile boolean refused;
    Pve(String url, String user, String pass, String pin) throws IOException {
        super("https://" + (url.startsWith(MARK) ? url.substring(MARK.length()).replaceFirst(":\\d+$", "") : "x") + ":1", user, pass); if (!url.matches("pve://[^/\\s@?#\\\\]+:\\d{1,5}")) throw new UnknownHostException(url);
        if (!user.matches("[^\\s:/=]{1,64}@[A-Za-z][A-Za-z0-9._-]*(![A-Za-z][A-Za-z0-9._-]*)?") || token(user) && !pass.matches("[\\x21-\\x7e]{1,200}")) throw new ApiError(400, "SYNO.API.Auth");
        int c = url.lastIndexOf(':'); host = url.substring(MARK.length(), c).replaceAll("^\\[|\\]$", ""); port = Integer.parseInt(url.substring(c + 1)); base = "https://" + url.substring(MARK.length()); this.user = user; this.pass = pass; net = new Syno(base, "", "", null, pin);
    }
    static boolean is(String url) { return url != null && url.startsWith(MARK); }
    private static boolean token(String user) { return user.indexOf('!') > 0; }

    // ---- the wire
    private static byte[] all(HttpURLConnection c) throws IOException { InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream(); if (in == null) return new byte[0]; ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; try { while ((n = in.read(b)) > 0) { if (o.size() + n > 16 << 20) throw new IOException("big"); o.write(b, 0, n); } } finally { in.close(); } return o.toByteArray(); }
    private static String form(Map<String, String> p) throws IOException { StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : p.entrySet()) b.append(b.length() > 0 ? "&" : "").append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=').append(URLEncoder.encode(e.getValue(), "UTF-8")); return b.toString(); }
    /** The ticket lives for two hours. A wrong password is never sent twice. */
    private synchronized void sign(String stale) throws IOException, JSONException {
        if (refused) throw new ApiError(400, "SYNO.API.Auth"); if (ticket != null && !ticket.equals(stale) && System.currentTimeMillis() - since < 90 * 60000L) return;
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("username", user); p.put("password", pass); JSONObject d; try { d = new JSONObject(ask("POST", "access/ticket", form(p), false)).optJSONObject("data"); } catch (ApiError e) { if (e.code == 401) { refused = true; throw new ApiError(400, "SYNO.API.Auth"); } throw e; }
        if (d == null || d.optString("ticket").length() == 0) throw new IOException("PVE none"); if (d.optInt("NeedTFA") == 1 || d.optBoolean("NeedTFA")) throw new IOException("PVE tfa"); ticket = d.optString("ticket"); csrf = d.optString("CSRFPreventionToken"); since = System.currentTimeMillis();
    }
    private String ask(String m, String path, String body, boolean signed) throws IOException {
        HttpURLConnection c = net.conn(base, "/api2/json/" + path, false); c.setConnectTimeout(8000); c.setReadTimeout(30000); c.setRequestMethod(m); c.setRequestProperty("Accept", "application/json");
        if (signed) { if (token(user)) c.setRequestProperty("Authorization", "PVEAPIToken=" + user + "=" + pass); else { String k = ticket; if (k == null) throw new ApiError(401, "PVE"); c.setRequestProperty("Cookie", "PVEAuthCookie=" + URLEncoder.encode(k, "UTF-8")); if (!m.equals("GET")) c.setRequestProperty("CSRFPreventionToken", csrf); } }
        try {
            if (body != null) { byte[] b = body.getBytes("UTF-8"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); c.setFixedLengthStreamingMode(b.length); OutputStream o = c.getOutputStream(); try { o.write(b); } finally { o.close(); } }
            int r = c.getResponseCode(); if (r / 100 == 2) return new String(all(c), "UTF-8"); if (r / 100 == 3) throw new IOException("REDIRECT " + c.getHeaderField("Location")); if (r == 401) throw new ApiError(401, "PVE"); if (r == 403) throw new ApiError(105, "PVE"); if (r == 595 || r == 596) throw new IOException("PVE node"); // the server could not reach the other node
            if (r == 502 || r == 503 || r == 504) throw new IOException("HTTP " + r); String w = word(all(c), c.getResponseMessage()); if (r == 404 || !signed && r != 500) throw new IOException("PVE none"); throw new IOException("PVE say " + w);
        } catch (IOException e) { throw net.map(e); } finally { c.disconnect(); }
    }
    /** What Proxmox says about a refusal stands in the line of the answer, newer versions put it into the body too. */
    static String word(byte[] b, String line) { String t = ""; try { JSONObject o = new JSONObject(new String(b, "UTF-8")); t = o.optString("message"); JSONObject e = o.optJSONObject("errors"); if (e != null && e.length() > 0) t += " " + e.optString(String.valueOf(e.keys().next())); } catch (Exception e) { } t = (t.trim().length() > 0 ? t : String.valueOf(line)).replaceAll("[\\p{Cntrl}]+", " ").trim(); return t.length() > 300 ? t.substring(0, 300) : t; }
    Object get(String path) throws IOException, JSONException { return go("GET", path, null); }
    private Object go(String m, String path, Map<String, String> p) throws IOException, JSONException {
        if (refused) throw new ApiError(400, "SYNO.API.Auth"); if (!token(user)) sign(null); String was = ticket; String t;
        try { t = ask(m, path, p == null ? null : form(p), true); } catch (ApiError e) { if (e.code != 401) throw e; if (token(user)) { refused = true; throw new ApiError(400, "SYNO.API.Auth"); } sign(was); t = ask(m, path, p == null ? null : form(p), true); }
        Object d = new JSONObject(t).opt("data"); return d == null ? JSONObject.NULL : d;
    }
    private static JSONArray list(Object o) { return o instanceof JSONArray ? (JSONArray) o : new JSONArray(); }
    private interface Get { Object run() throws Exception; }
    /** What this account may not see is left out. A connection that is gone is another thing. */
    private static Object soft(Get g) throws IOException { try { return g.run(); } catch (ApiError e) { if (e.code != 105) throw e; return JSONObject.NULL; } catch (JSONException e) { return JSONObject.NULL; } catch (IOException e) { if (String.valueOf(e.getMessage()).startsWith("PVE ")) return JSONObject.NULL; throw e; } catch (Exception e) { throw new IOException(e); } }

    // ---- the works, each by its name
    private static String name(JSONObject a, String k, String like) throws IOException { String n = a.optString(k); if (!n.matches(like)) throw new ApiError(418, "PVE"); return n; }
    private static final String NODE = "[A-Za-z0-9][A-Za-z0-9-]{0,62}", KIND = "qemu|lxc", ID = "[1-9]\\d{2,8}", UPID = "UPID:[^\\s/?#%]{10,300}:";
    private static final String STORE = "[A-Za-z][A-Za-z0-9._-]{0,99}", VOL = "[A-Za-z][A-Za-z0-9._-]{0,99}:[^\\s,?#%\\\\]{1,250}", HOSTN = "[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?){0,8}", BRIDGE = "[A-Za-z][A-Za-z0-9._-]{0,14}", SNAP = "(?!current$)[A-Za-z][A-Za-z0-9_-]{1,39}", IP4 = "\\d{1,3}(\\.\\d{1,3}){3}", DISK = "rootfs|mp\\d{1,3}|(scsi|virtio|sata|ide)\\d{1,2}";
    private static String num(JSONObject a, String k, int min, int max) throws IOException { int n = a.optInt(k, -1); if (n < min || n > max) throw new ApiError(418, "PVE"); return String.valueOf(n); }
    private static String part(String s) throws IOException { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }
    private static String flag(JSONObject a, String k) { return a.optBoolean(k) ? "1" : "0"; }
    private static Object up(Object o) { return o instanceof String ? o : JSONObject.NULL; }
    /** Making and changing. Every value is checked against what it may be: here it becomes a part of a line with commas, and one of them too many would mean another setting. */
    private JSONObject make(String op, JSONObject a, final String n, JSONObject r) throws IOException, JSONException {
        final String nd = "nodes/" + n + "/"; Map<String, String> p = new LinkedHashMap<String, String>();
        if (op.equals("stuff")) return r.put("stores", get(nd + "storage?enabled=1")).put("nets", soft(new Get() { public Object run() throws Exception { return get(nd + "network?type=any_bridge"); } })).put("next", get("cluster/nextid")).put("about", soft(new Get() { public Object run() throws Exception { return get("nodes/" + n + "/status"); } }));
        if (op.equals("files")) return r.put("files", get(nd + "storage/" + name(a, "store", STORE) + "/content?content=" + name(a, "content", "iso|vztmpl|backup") + (a.has("vmid") ? "&vmid=" + name(a, "vmid", ID) : "")));
        if (op.equals("catalog")) return r.put("list", get(nd + "aplinfo"));
        if (op.equals("fetch")) { p.put("storage", name(a, "store", STORE)); p.put("template", name(a, "template", "[A-Za-z0-9._+~-]{1,250}")); return r.put("upid", up(go("POST", nd + "aplinfo", p))); }
        if (op.equals("link")) { p.put("url", name(a, "url", "https?://[\\x21-\\x7e]{3,2000}")); p.put("filename", name(a, "file", "[A-Za-z0-9][A-Za-z0-9._+-]{0,200}\\.(iso|img)")); p.put("content", "iso"); return r.put("upid", up(go("POST", nd + "storage/" + name(a, "store", STORE) + "/download-url", p))); }
        if (op.equals("drop")) { String v = name(a, "vol", VOL); if (!v.matches("[^:]+:(iso|vztmpl)/.+")) throw new ApiError(418, "PVE"); return r.put("upid", up(go("DELETE", nd + "storage/" + v.substring(0, v.indexOf(':')) + "/content/" + part(v), null))); }
        if (op.equals("create")) { boolean ct = name(a, "kind", KIND).equals("lxc"); Object next = get("cluster/nextid"); String id = String.valueOf(next); if (!id.matches(ID)) throw new IOException("PVE none"); String st = name(a, "store", STORE), br = a.optString("bridge").length() == 0 ? "" : name(a, "bridge", BRIDGE);
            p.put("vmid", id); p.put(ct ? "hostname" : "name", name(a, "name", HOSTN)); p.put("cores", num(a, "cores", 1, 512)); p.put("memory", num(a, "memory", 16, 4194304)); p.put("onboot", flag(a, "onboot")); p.put("start", flag(a, "start"));
            if (ct) { String w = a.optString("pass"); if (w.length() < 5 || w.length() > 200) throw new ApiError(418, "PVE"); p.put("password", w); p.put("ostemplate", name(a, "image", VOL)); p.put("swap", num(a, "swap", 0, 1048576)); p.put("rootfs", st + ":" + num(a, "disk", 1, 131072)); p.put("unprivileged", "1"); p.put("features", "nesting=1");
                if (br.length() > 0) { String ip = a.optString("ip"); p.put("net0", "name=eth0,bridge=" + br + ",firewall=1,ip=" + (ip.length() == 0 ? "dhcp" : name(a, "ip", IP4 + "/\\d{1,2}") + (a.optString("gw").length() == 0 ? "" : ",gw=" + name(a, "gw", IP4)))); } }
            else { String os = name(a, "os", "l26|win11|win10|other"), iso = a.optString("image"); boolean win = os.startsWith("win"); int gb = Integer.parseInt(num(a, "disk", 1, 131072)); p.put("ostype", os); p.put("sockets", "1"); p.put("cpu", name(a, "cpu", "x86-64-v2-AES|kvm64")); p.put("scsihw", "virtio-scsi-single"); String dk = win ? "sata0" : os.equals("other") ? "ide0" : "scsi0";
                p.put(dk, st + ":" + gb + (dk.equals("scsi0") ? ",iothread=on" : "")); p.put("ide2", (iso.length() == 0 ? "none" : name(a, "image", VOL)) + ",media=cdrom"); if (br.length() > 0) p.put("net0", (os.equals("l26") ? "virtio" : "e1000") + ",bridge=" + br + ",firewall=1"); p.put("boot", "order=" + dk + ";ide2" + (br.length() > 0 ? ";net0" : "")); if (os.equals("l26")) p.put("agent", "1"); if (a.has("kvm") && !a.optBoolean("kvm")) p.put("kvm", "0");
                if (os.equals("win11")) { p.put("bios", "ovmf"); p.put("machine", "q35"); p.put("efidisk0", st + ":1,efitype=4m,pre-enrolled-keys=1"); p.put("tpmstate0", st + ":1,version=v2.0"); } }
            return r.put("id", id).put("upid", up(go("POST", nd + (ct ? "lxc" : "qemu"), p))); }
        if (op.equals("restore")) { boolean ct = name(a, "kind", KIND).equals("lxc"); String id = String.valueOf(get("cluster/nextid")), v = name(a, "vol", VOL); if (!id.matches(ID) || !v.matches("[^:]+:backup/.+")) throw new ApiError(418, "PVE"); p.put("vmid", id); p.put(ct ? "ostemplate" : "archive", v); if (ct) p.put("restore", "1"); p.put("unique", "1"); p.put("storage", name(a, "store", STORE)); return r.put("id", id).put("upid", up(go("POST", nd + (ct ? "lxc" : "qemu"), p))); }
        String k = name(a, "kind", KIND), id = name(a, "id", ID), at = nd + k + "/" + id;
        if (op.equals("edit")) { String dg = a.optString("digest"); if (dg.length() > 0) p.put("digest", name(a, "digest", "[0-9a-f]{40}")); if (a.has("cores")) p.put("cores", num(a, "cores", 1, 512)); if (a.has("memory")) p.put("memory", num(a, "memory", 16, 4194304)); if (a.has("onboot")) p.put("onboot", flag(a, "onboot")); if (a.has("kvm") && k.equals("qemu")) p.put("kvm", flag(a, "kvm")); if (a.has("name")) p.put(k.equals("lxc") ? "hostname" : "name", name(a, "name", HOSTN));
            if (a.has("cd") && k.equals("qemu")) p.put(name(a, "cdslot", "(ide|sata|scsi)\\d{1,2}"), (a.optString("cd").length() == 0 ? "none" : name(a, "cd", VOL)) + ",media=cdrom"); if (a.has("boot") && k.equals("qemu")) p.put("boot", "order=" + name(a, "boot", "[a-z]+\\d{1,2}(;[a-z]+\\d{1,2}){0,9}")); go("PUT", at + "/config", p); return r; }
        if (op.equals("net")) { JSONObject c = (JSONObject) get(at + "/config"); String slot = name(a, "slot", "net\\d{1,2}"), br = a.optString("bridge"); if (c.optString("digest").matches("[0-9a-f]{40}")) p.put("digest", c.optString("digest")); if (br.length() == 0) p.put("delete", slot); else p.put(slot, net(c.optString(slot), k.equals("lxc"), c.optString("ostype"), slot, name(a, "bridge", BRIDGE), !a.has("ip") ? null : a.optString("ip").length() == 0 ? "dhcp" : name(a, "ip", IP4 + "/\\d{1,2}"), !a.has("gw") ? null : a.optString("gw").length() == 0 ? "" : name(a, "gw", IP4))); go("PUT", at + "/config", p); return r; }
        if (op.equals("grow")) { p.put("disk", name(a, "disk", DISK)); p.put("size", "+" + num(a, "add", 1, 131072) + "G"); return r.put("upid", up(go("PUT", at + "/resize", p))); }
        if (op.equals("snaps")) return r.put("list", get(at + "/snapshot")).put("can", soft(new Get() { public Object run() throws Exception { return get(at + "/feature?feature=snapshot"); } }));
        if (op.equals("snap")) { p.put("snapname", name(a, "snap", SNAP)); String d = a.optString("text").replaceAll("[\\p{Cntrl}]+", " "); if (d.length() > 0) p.put("description", d.length() > 500 ? d.substring(0, 500) : d); if (k.equals("qemu")) p.put("vmstate", flag(a, "ram")); return r.put("upid", up(go("POST", at + "/snapshot", p))); }
        if (op.equals("unsnap")) return r.put("upid", up(go("DELETE", at + "/snapshot/" + name(a, "snap", SNAP), null)));
        if (op.equals("back")) { p.put("start", flag(a, "start")); return r.put("upid", up(go("POST", at + "/snapshot/" + name(a, "snap", SNAP) + "/rollback", p))); }
        if (op.equals("backup")) { p.put("vmid", id); p.put("storage", name(a, "store", STORE)); p.put("mode", "snapshot"); p.put("compress", "zstd"); p.put("remove", "0"); return r.put("upid", up(go("POST", nd + "vzdump", p))); } // remove: older copies are left alone
        if (op.equals("destroy")) return r.put("upid", up(go("DELETE", at + "?purge=1", null)));
        throw new ApiError(102, "PVE");
    }
    /** The line of a network card with the bridge and the address changed; whatever else stands in it (the address of the card, VLAN, a limit) stays. null: as it was. */
    static String net(String was, boolean ct, String os, String slot, String bridge, String ip, String gw) {
        Map<String, String> m = new LinkedHashMap<String, String>(); for (String s : was.split(",")) { int i = s.indexOf('='); if (i > 0) m.put(s.substring(0, i).trim(), s.substring(i + 1)); else if (s.trim().length() > 0) m.put(s.trim(), null); }
        if (m.isEmpty()) { if (ct) m.put("name", "eth" + slot.substring(3)); else m.put(os.matches("l2[46]") ? "virtio" : "e1000", null); m.put("bridge", bridge); m.put("firewall", "1"); if (ct && ip == null) ip = "dhcp"; }
        m.put("bridge", bridge); if (ct) { if (ip != null) m.put("ip", ip); if (gw != null) m.put("gw", gw); if ("".equals(m.get("gw")) || !String.valueOf(m.get("ip")).contains("/")) m.remove("gw"); }
        StringBuilder b = new StringBuilder(); for (Map.Entry<String, String> e : m.entrySet()) b.append(b.length() > 0 ? "," : "").append(e.getKey()).append(e.getValue() == null ? "" : "=" + e.getValue()); return b.toString();
    }
    private static final Set<String> MAKE = new HashSet<String>(Arrays.asList("stuff", "files", "catalog", "fetch", "link", "drop", "create", "restore", "edit", "net", "grow", "snaps", "snap", "unsnap", "back", "backup", "destroy"));
    JSONObject run(JSONObject a) throws IOException, JSONException {
        String op = a.getString("op"); final JSONObject r = new JSONObject();
        if (op.equals("state")) return r.put("all", get("cluster/resources")).put("version", soft(new Get() { public Object run() throws Exception { return get("version"); } })).put("cluster", soft(new Get() { public Object run() throws Exception { return get("cluster/status"); } }));
        final String n = name(a, "node", NODE);
        if (MAKE.contains(op)) return make(op, a, n, r);
        if (op.equals("node")) return r.put("status", get("nodes/" + n + "/status"));
        if (op.equals("power")) { Map<String, String> p = new HashMap<String, String>(); p.put("command", name(a, "cmd", "reboot|shutdown")); go("POST", "nodes/" + n + "/status", p); return r; }
        if (op.equals("disks")) return r.put("disks", get("nodes/" + n + "/disks/list"));
        if (op.equals("copies")) return r.put("tasks", get("nodes/" + n + "/tasks?typefilter=vzdump&source=all&limit=100"));
        if (op.equals("task")) return r.put("task", get("nodes/" + n + "/tasks/" + URLEncoder.encode(name(a, "upid", UPID), "UTF-8") + "/status"));
        if (op.equals("tasklog")) return r.put("log", get("nodes/" + n + "/tasks/" + URLEncoder.encode(name(a, "upid", UPID), "UTF-8") + "/log?limit=1000"));
        final String k = name(a, "kind", KIND), at = "nodes/" + n + "/" + k + "/" + name(a, "id", ID);
        if (op.equals("macs")) { JSONObject c = (JSONObject) get(at + "/config"); JSONArray m = new JSONArray(); for (Iterator<String> i = c.keys(); i.hasNext(); ) { String x = i.next(); if (!x.matches("net\\d+")) continue; java.util.regex.Matcher q = java.util.regex.Pattern.compile("(?i)([0-9a-f]{2}(?::[0-9a-f]{2}){5})").matcher(c.optString(x)); if (q.find()) m.put(q.group(1)); } return r.put("macs", m); } // only the cards, the rest of the settings is not needed for it
        if (op.equals("guest")) { JSONObject now = (JSONObject) get(at + "/status/current"); final boolean on = now.optString("status").equals("running");
            return r.put("now", now).put("config", soft(new Get() { public Object run() throws Exception { return get(at + "/config"); } })).put("net", !on ? JSONObject.NULL : soft(new Get() { public Object run() throws Exception { try { return get(at + (k.equals("lxc") ? "/interfaces" : "/agent/network-get-interfaces")); } catch (ApiError e) { throw e; } catch (IOException e) { return JSONObject.NULL; } } })); /* an agent that hangs must not take the whole page with it */ }
        if (op.equals("start") || op.equals("shutdown") || op.equals("reboot") || op.equals("stop") || op.equals("resume") && k.equals("qemu")) { Map<String, String> p = new HashMap<String, String>();
            // Proxmox waits a minute by itself, and a NAS needs more to stop: then it would call the work failed, and a machine told to restart would stay off. A time set by the person in Proxmox is left as it is.
            if (op.equals("shutdown") || op.equals("reboot")) { Object c = soft(new Get() { public Object run() throws Exception { return get(at + "/config"); } }); if (!(c instanceof JSONObject) || !((JSONObject) c).optString("startup").matches("(.*,)?\\s*down=.*")) p.put("timeout", op.equals("reboot") ? "180" : "300"); }
            if (op.equals("stop")) { p.put("overrule-shutdown", "1"); try { return r.put("upid", go("POST", at + "/status/stop", p)); } catch (IOException e) { if (!String.valueOf(e.getMessage()).startsWith("PVE say Parameter verification failed")) throw e; p.clear(); } } // a shutdown that hangs would hold the machine; Proxmox before 8.2 and one under HA do not know this word, and then nothing has been done yet
            return r.put("upid", go("POST", at + "/status/" + op, p)); }
        throw new ApiError(102, "PVE");
    }

    // ---- the screen of a machine, in a window of its own
    /** An account with a token has no ticket, and that page wants one. */
    boolean shows() { return !token(user); }
    String door() { return base; }
    /** Opens or renews the ticket; called away from the main thread before the window. */
    void fit() throws IOException, JSONException { sign(ticket); }
    String cookie() throws IOException { return "PVEAuthCookie=" + URLEncoder.encode(String.valueOf(ticket), "UTF-8") + "; path=/; Secure; HttpOnly"; }
    /** The console of a container in the terminal of Polka. */
    PveTty console(JSONObject a, int cols, int rows, Ssh.Out out) throws IOException, JSONException {
        String n = name(a, "node", NODE), id = name(a, "id", ID), at = "nodes/" + n + "/lxc/" + id; JSONObject o = (JSONObject) go("POST", at + "/termproxy", new HashMap<String, String>()); String tk = o.getString("ticket"); int p = o.getInt("port"); if (!tk.matches("[\\x21-\\x7e]{1,500}")) throw new IOException("PVE none");
        Syno.Line l = net.dial(base); l.secrets = token(user) ? "Authorization: PVEAPIToken=" + user + "=" + pass + "\r\n" : "Cookie: PVEAuthCookie=" + URLEncoder.encode(ticket, "UTF-8") + "\r\n"; if (!pass.matches("[\\x21-\\x7e]*") && token(user)) throw new ApiError(400, "SYNO.API.Auth");
        return new PveTty(l, base, "/api2/json/" + at + "/vncwebsocket?port=" + p + "&vncticket=" + URLEncoder.encode(tk, "UTF-8"), o.optString("user", user) + ":" + tk, cols, rows, out);
    }
    boolean trusts(java.security.cert.X509Certificate k, boolean name) { return net.known(k, name); }
    // ---- as a source among others
    @Override void hello() throws IOException { try { if (token(user)) get("version"); else sign(null); } catch (JSONException e) { throw new IOException("PVE none"); } }
    @Override boolean files() { return false; }
    @Override public void logout() { ticket = null; }
    @Override public void fresh() { } @Override public boolean alive() { Socket s = new Socket(); try { s.connect(new InetSocketAddress(host, port), 4000); return true; } catch (IOException e) { return false; } finally { try { s.close(); } catch (IOException e) { } } }
    @Override public String host() { return host; } @Override public List<String> hosts() { return new ArrayList<String>(Collections.singletonList(host)); } @Override public String story() { return "Proxmox"; }

    @Override void ills(Look w) throws IOException {
        try {
            JSONArray l = list(get("cluster/resources")); List<String> on = new ArrayList<String>(); Set<String> shared = new HashSet<String>(); Map<String, String> names = new HashMap<String, String>(); int nodes = 0;
            for (int i = 0; i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (o == null) continue; String t = o.optString("type"), n = o.optString("node");
                if (t.equals("node")) { nodes++; if (o.optString("status").equals("online")) on.add(n); else if (o.optString("status").equals("offline")) w.now.put("node:" + n, Say.t("Узел {0} не отвечает", n)); }
                else if (t.equals("storage")) { String s = o.optString("storage"); double max = o.optDouble("maxdisk", 0), u = o.optDouble("disk", 0); if (max > 0 && u / max > 0.95 && (o.optInt("shared") != 1 || shared.add(s))) w.now.put("full:" + (o.optInt("shared") == 1 ? "" : n + "/") + s, Say.t("{0} заполнен на {1} %", s, Math.round(u / max * 100))); }
                else if (t.equals("qemu") || t.equals("lxc")) { names.put(o.optString("vmid"), o.optString("name", o.optString("vmid"))); if (o.optString("status").equals("io-error")) w.now.put("io:" + o.optString("vmid"), Say.t("Машина «{0}» встала: ошибка диска или кончилось место", o.optString("name", o.optString("vmid")))); } }
            if (w.want("copies")) { JSONArray tasks = new JSONArray(); boolean all = true; for (String n : on) try { JSONArray t = list(get("nodes/" + n + "/tasks?typefilter=vzdump&source=archive&limit=100")); for (int i = 0; i < t.length(); i++) tasks.put(t.get(i)); } catch (IOException e) { if (!(e instanceof ApiError) && !String.valueOf(e.getMessage()).startsWith("PVE ")) throw e; all = false; w.missed("copy", e); } if (all) copies(tasks, names, w.now, System.currentTimeMillis() / 1000); else w.stay("copy:"); } // a machine may have moved from node to node
            long t = System.currentTimeMillis(), last = w.get("disksAt").length() == 0 ? 0 : Long.parseLong(w.get("disksAt")); boolean due = Math.abs(t - last) > 6 * 3600000L, whole = true; // asking for health may wake a disk that sleeps
            if (!due) w.stay("smart:"); else { for (String n : on) try { disks(list(get("nodes/" + n + "/disks/list")), nodes > 1 ? n + ", " : "", w.now); } catch (IOException e) { if (!(e instanceof ApiError) && !String.valueOf(e.getMessage()).startsWith("PVE ")) throw e; whole = false; w.missed("disk", e); w.stay("smart:" + (nodes > 1 ? n + ", " : "")); } if (whole) w.put("disksAt", String.valueOf(t)); }
        } catch (JSONException e) { throw new IOException("PVE none"); }
    }
    /** A failure counts while nothing newer has made up for it: a good copy of the same machine, or of all of them. One of a machine that is no more, or older than two weeks, is history. */
    static void copies(JSONArray l, Map<String, String> names, Map<String, String> now, long at) {
        List<JSONObject> a = new ArrayList<JSONObject>(); for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null && l.optJSONObject(i).has("endtime")) a.add(l.optJSONObject(i)); Collections.sort(a, new Comparator<JSONObject>() { public int compare(JSONObject x, JSONObject y) { return Long.valueOf(y.optLong("starttime")).compareTo(x.optLong("starttime")); } });
        Set<String> seen = new HashSet<String>(); for (JSONObject o : a) { String id = o.optString("id"), s = o.optString("status"); if (!seen.add(id)) continue; if (s.equals("OK") || s.startsWith("WARNINGS") || s.length() == 0) { if (id.length() == 0) return; continue; } if (at - o.optLong("starttime") > 14 * 86400L || id.length() > 0 && !names.containsKey(id)) continue;
            now.put("copy:" + id + ":" + o.optLong("starttime"), Say.t("Резервная копия «{0}» не удалась: {1}", id.length() == 0 ? Say.t("По расписанию") : names.get(id), s.length() > 160 ? s.substring(0, 160) : s)); }
    }
    static void disks(JSONArray l, String pre, Map<String, String> now) { for (int i = 0; i < l.length(); i++) { JSONObject d = l.optJSONObject(i); if (d == null) continue; String h = d.optString("health"), n = d.optString("devpath").replace("/dev/", ""); if (h.length() > 0 && !h.matches("(?i)PASSED|OK|UNKNOWN|SMART Disabled")) now.put("smart:" + pre + n, Say.t("{0}: SMART сообщает {1}", pre + n, h)); } }
}
