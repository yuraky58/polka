// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;
import org.json.*;

/** DSM Web API client. No Android classes here, so it can be tested on a plain JVM. */
public class Syno {
    public static class ApiError extends IOException {
        public final int code; public final String api;
        public ApiError(int code, String api) { super("DSM error " + code + " in " + api); this.code = code; this.api = api; }
    }
    /** Server certificate is not trusted by the system and is not the pinned one. */
    public static class CertError extends IOException {
        public final String fp;
        public CertError(String fp) { super("untrusted certificate"); this.fp = fp; }
    }
    /** Our own side has called it off: says nothing about the network. */
    public static class Halt extends IOException { }
    public interface Progress { void at(long done) throws IOException; }
    public interface Source { InputStream open() throws IOException; }

    public final String base;
    private final String user, pass;
    private volatile String device;
    private final String pin;
    private volatile String seenFp;
    private final SSLSocketFactory ssl;
    private final HostnameVerifier verifier, homeVerifier;
    /** The certificate that was last accepted at home. */
    private volatile String homeFp;
    /** The same NAS by its home address; null when not set. route is the address in use now: base or home. */
    private volatile String home, homePin, route;
    /** QuickConnect: the ID (null when not used), whether there is no other address at all, and what was found for it. */
    private volatile String qc, tld = "to", quick; private volatile boolean relay; private final boolean only; private volatile long quickAt, quickBad, strayed;
    private final Object seeking = new Object();
    /** Immich of this NAS, when the person has connected one: photos of the space IMMICH come from there. */
    volatile Immich im; Immich im() throws IOException { Immich i = im; if (i == null) throw new IOException("IM unset"); return i; }
    private JSONObject info;
    private long infoAt;

    public Syno(String base, String user, String pass, String device, String pin) throws IOException {
        this.base = base; this.route = base; this.user = user; this.pass = pass; this.device = device; this.pin = pin;
        String q = base.matches("(?i)https://[a-z0-9-]+\\.quickconnect\\.(to|cn)") ? Quick.id(base) : null; only = q != null; if (only) { qc = q; tld = base.substring(base.length() - 2); }
        try {
            TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            f.init((KeyStore) null);
            X509TrustManager found = null;
            for (TrustManager t : f.getTrustManagers()) if (t instanceof X509TrustManager) { found = (X509TrustManager) t; break; }
            final X509TrustManager sys = found;
            X509TrustManager tm = new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] c, String a) throws CertificateException { throw new CertificateException(); }
                public void checkServerTrusted(X509Certificate[] c, String a) throws CertificateException {
                    String fp = fingerprint(c[0]);
                    if (fp.equals(Syno.this.pin) || fp.equals(homePin)) return;
                    try { sys.checkServerTrusted(c, a); }
                    catch (CertificateException e) { seenFp = fp; bad.set("trust " + issued(c[0])); throw e; }
                }
                public X509Certificate[] getAcceptedIssuers() { return sys.getAcceptedIssuers(); }
            };
            SSLContext c = SSLContext.getInstance("TLS");
            c.init(null, new TrustManager[] { tm }, null);
            ssl = c.getSocketFactory();
        } catch (GeneralSecurityException e) { throw new IOException(e); }
        final String host = new URL(base).getHost();
        homeVerifier = new HostnameVerifier() { // at home the address is an IP, so the certificate must be ours or be issued for our outside name
            public boolean verify(String ip, SSLSession s) {
                try {
                    X509Certificate c = (X509Certificate) s.getPeerCertificates()[0]; String fp = fingerprint(c);
                    if (fp.equals(Syno.this.pin) || fp.equals(homePin) || issuedFor(c, host)) { homeFp = fp; return true; }
                    seenFp = fp; bad.set("name " + issued(c));
                } catch (Exception e) { }
                return false;
            }
        };
        final HostnameVerifier def = HttpsURLConnection.getDefaultHostnameVerifier();
        verifier = new HostnameVerifier() {
            public boolean verify(String host, SSLSession s) {
                try {
                    String fp = fingerprint((X509Certificate) s.getPeerCertificates()[0]);
                    if (fp.equals(Syno.this.pin)) return true;
                    if (def.verify(host, s)) return true;
                    seenFp = fp; bad.set("name " + issued((X509Certificate) s.getPeerCertificates()[0]));
                } catch (Exception e) { return false; }
                return false;
            }
        };
    }

    /** What this very thread did not like about a certificate: "trust" or "name", and for whom it was issued. */
    private final ThreadLocal<String> bad = new ThreadLocal<String>();
    private static String issued(X509Certificate c) { try { Collection<List<?>> l = c.getSubjectAlternativeNames(); if (l != null) for (List<?> n : l) if (Integer.valueOf(2).equals(n.get(0))) return String.valueOf(n.get(1)); } catch (Exception e) { } return "?"; }
    static boolean issuedFor(X509Certificate c, String host) throws CertificateException {
        if (c.getSubjectAlternativeNames() == null || host.matches("[0-9.:]+")) return false;
        for (List<?> n : c.getSubjectAlternativeNames()) if (Integer.valueOf(2).equals(n.get(0))) {
            String s = String.valueOf(n.get(1)).toLowerCase(Locale.ROOT), h = host.toLowerCase(Locale.ROOT); int dot = h.indexOf('.');
            if (s.equals(h) || (s.startsWith("*.") && dot > 0 && s.substring(1).equals(h.substring(dot)))) return true;
        }
        return false;
    }
    /** Sets the QuickConnect ID as a reserve for the main address. */
    public void quick(String id) { if (only) return; if (route.equals(quick)) route = base; qc = id; quick = null; quickBad = 0; }
    /** Looks the NAS up through QuickConnect now. Returns whether the way goes through a relay of Synology. */
    public boolean seekNow() throws IOException { quickBad = 0; synchronized (seeking) { quick = null; } seek(); return relay; }
    private void seek() throws IOException {
        synchronized (seeking) {
            if (quick != null) return; if (System.currentTimeMillis() - quickBad < 20000) throw new ConnectException("QuickConnect");
            try {
                Quick.Found f = look();
                relay = f.relay; quick = f.url; quickAt = System.currentTimeMillis();
            } catch (IOException e) { quickBad = System.currentTimeMillis(); throw e; }
        }
    }
    /** Asks the directory of Synology and tries what it names; changes nothing. */
    private Quick.Found look() throws IOException {
        return new Quick(qc, tld).find(new Quick.Probe() { public boolean is(String url, boolean r, String ezid) throws IOException {
                    HttpURLConnection c = conn(url, "/webman/pingpong.cgi?action=cors&quickconnect=true", false); if (r) c.setRequestProperty("Cookie", "type=tunnel");
                    try { c.setConnectTimeout(r ? 6000 : 2500); c.setReadTimeout(r ? 12000 : 3500); okHttp(c); JSONObject o = new JSONObject(new String(all(c.getInputStream()), "UTF-8")); return o.optBoolean("success") && ezid.equalsIgnoreCase(o.optString("ezid")); }
                    catch (JSONException e) { return false; } catch (IOException e) { throw map(e); } finally { c.disconnect(); }
                } }, pin != null);
    }
    /** Going through a server of Synology, though a straight way may have opened since: right after a change of network the NAS is often not in reach yet. The way in use stays until a better one has answered. */
    public boolean better() throws IOException {
        String old = quick; if (qc == null || !relayed() || old == null) return false; Quick.Found f = look(); if (f.relay) return false;
        synchronized (seeking) { if (!old.equals(quick)) return !relayed(); quick = f.url; relay = false; quickAt = System.currentTimeMillis(); if (route.equals(old)) route = quick; } return true;
    }
    /** The address for the next request. With nothing but an ID it has to be found first. */
    private String way() throws IOException {
        if (Boolean.TRUE.equals(safe.get()) && !route.startsWith("https:")) { String t = tls; if (t == null) t = homeTls(); return t != null ? t : only ? seekFor() : base; }
        if (only && route.equals(base)) route = seekFor(); return route;
    }
    /** The home NAS by https. Its certificate must be ours, so this also proves whose address that is; plain http proves nothing. */
    private volatile String tls; private volatile long tlsBad; private volatile boolean proved; private volatile String tlsWhy = "";
    /** Set once the home address has been proved: from then on it is used only with a proof. In a strange network the same numbers may belong to anybody. */
    boolean proved() { return proved; } void demand(boolean on) { proved = on; }
    private String homeTls() { return homeTls(1500); }
    private String homeTls(int wait) {
        String h = home; if (h == null || h.startsWith("https:") || System.currentTimeMillis() - tlsBad < 30000) return null;
        try { URL b = new URL(base); String host = new URL(h).getHost(); Set<Integer> ports = new LinkedHashSet<Integer>(); ports.add(5001); if (b.getProtocol().equals("https")) ports.add(b.getPort() < 0 ? 443 : b.getPort());
            for (int p : ports) { String u = "https://" + host + ":" + p; HttpURLConnection c = conn(u, HELLO, false);
                try { c.setConnectTimeout(wait); c.setReadTimeout(Math.max(4000, wait * 2)); if (parse(c, "SYNO.API.Info").has("SYNO.API.Auth")) { tls = u; proved = true; return u; } } catch (IOException e) { tlsWhy = p + " " + (seenFp != null ? "cert" : e.getClass().getSimpleName()); seenFp = null; } finally { c.disconnect(); } }
        } catch (IOException e) { }
        tlsBad = System.currentTimeMillis(); return null;
    }
    private static final String HELLO = "/webapi/query.cgi?api=SYNO.API.Info&version=1&method=query&query=SYNO.API.Auth";
    /** Asks this very address whether it is DSM. Neither login nor password is sent. */
    void hello() throws IOException {
        HttpURLConnection c = conn(base, HELLO, false);
        try { c.setConnectTimeout(5000); c.setReadTimeout(8000); if (!parse(c, "SYNO.API.Info").has("SYNO.API.Auth")) throw new IOException("NOT_DSM"); } catch (IOException e) { throw map(e); } finally { c.disconnect(); }
    }
    private boolean homeHost(String at) { try { return home != null && !at.equals(base) && new URL(at).getHost().equals(new URL(home).getHost()); } catch (MalformedURLException e) { return false; } }
    /** Whether the NAS answers at any of its addresses. Short waits: this is asked again and again while the connection is gone. */
    public boolean alive() {
        for (int i = 0; i < 3; i++) {
            if (home != null && !atHome()) try { checkHome(); if (atHome()) return true; } catch (IOException e) { }
            String at; HttpURLConnection c; try { at = way(); c = conn(at, HELLO, false); } catch (IOException e) { return false; }
            try { c.setConnectTimeout(4000); c.setReadTimeout(6000); return parse(c, "SYNO.API.Info").has("SYNO.API.Auth"); }
            catch (IOException e) { String was = route; homeSaid = 0; if (!left(e, at) && was.equals(route)) return homeSaid > 0; } finally { c.disconnect(); }
        }
        return false;
    }
    /** Where to open the pages of DSM itself: people type passwords there, so https if there is any way to it. */
    public String desk() {
        String r = route; if (r.startsWith("https:")) return r; String t = tls; if (t == null) t = homeTls(); if (t != null) return t; if (!base.startsWith("https:") || only) return r;
        HttpURLConnection c = null; try { c = conn(base, HELLO, false); c.setConnectTimeout(3000); c.setReadTimeout(5000); if (parse(c, "SYNO.API.Info").has("SYNO.API.Auth")) return base; } catch (IOException e) { seenFp = null; } finally { if (c != null) c.disconnect(); } return r;
    }
    private String seekFor() throws IOException { seek(); String q = quick; if (q == null) throw new ConnectException("QuickConnect"); return q; }
    /** Where to go when the home address is of no use. */
    private String rest() { String q = quick; return q != null && System.currentTimeMillis() - quickAt < 300000 ? q : base; }
    /** The phone is on another network: what was found before may not hold there. */
    /** Counts the changes of the network: what was proved in one of them says nothing about another. */
    volatile int nets;
    public void fresh() { homeSaid = spareAt = 0; nets++; barred = 0; tls = null; tlsBad = 0; if (route.equals(quick)) route = base; quick = null; quickBad = 0; }
    public boolean relayed() { return relay && route.equals(quick); }
    /** home, main, quick (QuickConnect, straight to the NAS) or relay (through a server of Synology). */
    public String via() { return atHome() ? "home" : route.equals(quick) ? relay ? "relay" : "quick" : "main"; }
    /** After a fault the app went over to a reserve address: time to see whether the better one is back. */
    public boolean due() { return strayed > 0 && System.currentTimeMillis() - strayed > 90000; }
    /** Set while passwords and keys are being sent: then only https will do. */
    private final ThreadLocal<Boolean> safe = new ThreadLocal<Boolean>();

    public void home(String url, String pin) { homeSaid = spareAt = 0; nets++; barred = 0; tls = null; tlsBad = 0; proved = false; route = rest(); home = url; homePin = pin; }
    /** Whether what is said now is encrypted on its way. */
    boolean secure() { return route.startsWith("https:"); }
    boolean hasHome() { return home != null; }
    /** The host in use now, for connections other than the web API. */
    public String host() throws IOException { return new URL(way()).getHost(); }
    /** All addresses the NAS may answer at besides the web API, the one in use first. */
    public List<String> hosts() throws IOException { Set<String> l = new LinkedHashSet<String>(); if (home != null && (tls != null || atHome())) l.add(new URL(home).getHost()); l.add(host()); if (home != null) l.add(new URL(home).getHost()); if (!only) l.add(new URL(base).getHost()); return new ArrayList<String>(l); }
    public String at() { return route; }
    public String session() { return sid(route); }
    public String session(String at) { return sid(at); }
    /** Whether a certificate shown to another client belongs to this NAS. nameOnly: its chain is fine and only the name differs. */
    public boolean known(X509Certificate c, boolean nameOnly) {
        try { String fp = fingerprint(c); return fp.equals(pin) || (atHome() && (fp.equals(homePin) || (nameOnly && issuedFor(c, new URL(base).getHost())))); } catch (Exception e) { return false; }
    }
    private volatile IOException homeBad;
    /** Why the home address was of no use the last time. */
    public IOException homeFault() { return homeBad; }
    String homeAt() { return home; }
    public boolean atHome() { return home != null && route.equals(home); }
    /** Looks whether the home address answers and is the same NAS. Nothing secret is sent before that is known. */
    public void checkHome() throws IOException {
        strayed = 0; String h = home; if (h == null) { route = rest(); if (route.equals(quick) && !only) strayed = System.currentTimeMillis(); return; }
        if (barred > System.currentTimeMillis()) { if (route.equals(h)) route = rest(); throw new ConnectException("home refuses the session"); }
        HttpURLConnection c = conn(h, HELLO, false);
        try {
            c.setConnectTimeout(1500); c.setReadTimeout(4000);
            if (!parse(c, "SYNO.API.Info").has("SYNO.API.Auth")) throw new IOException("NOT_DSM");
            if (h.startsWith("http:") && base.startsWith("https:")) { boolean must = proved; tls = null; tlsBad = 0; if (homeTls() == null && must) { tlsBad = 0; if (homeTls(3500) == null) throw new ConnectException("connect: not proved to be the NAS"); } } // one slow answer is no reason to leave
            if (h.equals(home)) route = h; homeBad = null;
        } catch (IOException e) { homeBad = e; route = rest(); if (route.equals(quick) && !only) strayed = System.currentTimeMillis(); throw map(e); }
        finally { c.disconnect(); }
    }
    private volatile long homeSaid; private long spareAt; private int spared; private final Object asking = new Object();
    /** Asks the home address once more before it is left. Three times in twenty seconds at most: a home where only this question gets an answer is of no use. */
    private boolean stands(String h) {
        synchronized (asking) {
            long now = System.currentTimeMillis(); if (!route.equals(h)) return false; if (now - homeSaid < 2000) return true; if (now - spareAt > 20000) { spareAt = now; spared = 0; } if (++spared > 3) return false;
            HttpURLConnection c = null; try { c = conn(h, HELLO, false); c.setConnectTimeout(1500); c.setReadTimeout(2500); if (!parse(c, "SYNO.API.Info").has("SYNO.API.Auth")) return false; homeSaid = System.currentTimeMillis(); return true; } catch (IOException x) { return false; } finally { if (c != null) c.disconnect(); }
        }
    }
    /** This address does not answer: go on over the next one. True if the request surely was not sent, so it may be repeated. */
    private boolean left(IOException e, String used) {
        // A cancelled transfer or a missing file on the phone is no reason to leave the home network.
        if (e instanceof ApiError || e instanceof Halt || e instanceof SizeError || e instanceof FileNotFoundException) return false;
        String m = String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT); boolean unsent = e instanceof ConnectException || e instanceof NoRouteToHostException || e instanceof UnknownHostException || (e instanceof SocketTimeoutException && m.contains("connect"));
        if (used.equals(tls)) { tls = null; tlsBad = System.currentTimeMillis(); return unsent; }
        if (used.equals(home) && !(e instanceof CertError) && !(e instanceof SSLException) && stands(used)) return unsent; // one request that broke off is no reason to leave a home that answers
        if (used.equals(home)) { if (route.equals(used)) route = rest(); strayed = System.currentTimeMillis(); return unsent; }
        if (used.equals(quick)) { quick = null; if (route.equals(used)) route = base; return unsent; }
        if (qc == null || only || !unsent) return false;
        try { seek(); route = quick; strayed = System.currentTimeMillis(); return true; } catch (IOException x) { return false; } // the main address is silent: try QuickConnect
    }

    static String fingerprint(X509Certificate c) throws CertificateException {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(c.getEncoded());
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < d.length; i++) { if (i > 0) b.append(':'); b.append(String.format(Locale.ROOT, "%02X", d[i] & 255)); }
            return b.toString();
        } catch (NoSuchAlgorithmException e) { throw new CertificateException(e); }
    }

    static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { throw new RuntimeException(e); }
    }

    private HttpURLConnection conn(String path) throws IOException { return conn(way(), path, true); }
    HttpURLConnection conn(String at, String path, boolean secrets) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(at + path).openConnection();
        if (c instanceof HttpsURLConnection) {
            ((HttpsURLConnection) c).setSSLSocketFactory(ssl);
            ((HttpsURLConnection) c).setHostnameVerifier(at.equals(home) || homeHost(at) ? homeVerifier : verifier);
        }
        c.setInstanceFollowRedirects(false); // never replay credentials to another address
        c.setConnectTimeout(at.equals(home) ? 3000 : 12000); c.setReadTimeout(60000);
        c.setUseCaches(false);
        String tunnel = relay && at.equals(quick) ? "type=tunnel" : ""; // without it the relay sends the client on to a web page
        String sid = secrets ? sid(at) : null, token = secrets ? token(at) : null; if (sid != null) c.setRequestProperty("Cookie", (tunnel.length() > 0 ? tunnel + "; " : "") + "id=" + sid); else if (tunnel.length() > 0) c.setRequestProperty("Cookie", tunnel);
        if (token != null) c.setRequestProperty("X-SYNO-TOKEN", token);
        return c;
    }

    /** An open connection to the NAS, with the certificate already checked, and the lines that let us in. */
    static final class Line { Socket s; boolean tls; String host, secrets, query = ""; }
    /** A bare connection to the address in use, for what is not a request with an answer. The certificate is checked before anything is said. safe: only encrypted. */
    Line line(boolean safe) throws IOException { return line(safe, false); }
    /** Sessions of Surveillance Station, one for each host: { sid, when, address }. Its streams may refuse the ordinary session of DSM. */
    private final Map<String, Object[]> side = new HashMap<String, Object[]>();
    private synchronized Object[] side() throws IOException {
        String at = way(); have(at); if (at.startsWith("http:") && base.startsWith("https:")) { String t = tls; if (t == null) t = homeTls(); if (t == null) throw new IOException("CAM side"); at = t; } // the password never goes in the open
        Object[] x = side.get(hostOf(at)); if (x != null && x[2].equals(at) && System.currentTimeMillis() - (Long) x[1] < 600000) return x; if (x != null) end(x);
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("api", "SYNO.API.Auth"); p.put("version", String.valueOf(Math.min(info.optJSONObject("SYNO.API.Auth").optInt("maxVersion", 3), 6))); p.put("method", "login"); p.put("account", user); p.put("passwd", pass); p.put("session", "SurveillanceStation"); p.put("format", "sid"); p.put("device_name", "Polka Android"); if (device != null) p.put("device_id", device);
        String sid = post(at, cgi("SYNO.API.Auth"), "SYNO.API.Auth", body(p)).optString("sid"); if (!sid.matches("[A-Za-z0-9._~-]+")) throw new IOException("CAM side"); note(); x = new Object[] { sid, System.currentTimeMillis(), at }; side.put(hostOf(at), x); return x;
    }
    private void end(Object[] x) { try { Map<String, String> p = new LinkedHashMap<String, String>(); p.put("api", "SYNO.API.Auth"); p.put("version", "1"); p.put("method", "logout"); p.put("session", "SurveillanceStation"); p.put("_sid", (String) x[0]); post((String) x[2], cgi("SYNO.API.Auth"), "SYNO.API.Auth", body(p)); } catch (Exception e) { /* it dies on its own */ } }
    Line line(boolean safe, boolean own) throws IOException {
        String at, sid; if (own) { Object[] x = side(); sid = (String) x[0]; at = (String) x[2]; } else { at = way(); sid = have(at); if (sid == null) { at = way(); sid = have(at); } } if (sid == null) throw new ApiError(150, "SYNO.API.Auth"); String token = own ? null : token(at); URL u = new URL(at); boolean tls = u.getProtocol().equals("https"); if (safe && !tls) throw new IOException("CAM away"); if (!sid.matches("[A-Za-z0-9._~-]+") || token != null && !token.matches("[A-Za-z0-9._~-]+")) throw new IOException("CAM side"); /* they go into a heading that is written by hand */
        Line l = dial(at); l.secrets = "Cookie: " + (relay && at.equals(quick) ? "type=tunnel; " : "") + "id=" + sid + "\r\n" + (token != null ? "X-SYNO-TOKEN: " + token + "\r\n" : ""); l.query = own ? "&_sid=" + sid : token != null ? "&SynoToken=" + token : ""; return l;
    }
    /** The connection itself, with the certificate checked; nothing has been said over it yet. */
    Line dial(String at) throws IOException {
        URL u = new URL(at); boolean tls = u.getProtocol().equals("https"); int port = u.getPort() > 0 ? u.getPort() : u.getDefaultPort();
        Socket s = reach(u.getHost(), port, at.equals(home) ? 3000 : 6000); boolean ok = false; try { s.setSoTimeout(12000);
            if (tls) { SSLSocket t = (SSLSocket) ssl.createSocket(s, u.getHost(), port, true); s = t; named(t, u.getHost()); bad.remove(); // what another connection has seen is no fault of this one
                try { t.startHandshake(); if (!(at.equals(home) || homeHost(at) ? homeVerifier : verifier).verify(u.getHost(), t.getSession())) throw new SSLPeerUnverifiedException("host"); } catch (IOException e) { String who = bad.get(); bad.remove(); if (who != null) { seenFp = null; throw new IOException("OTHERCERT " + u.getHost() + " " + who); } throw e; } }
            Line l = new Line(); l.s = s; l.host = u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : ""); l.secrets = ""; l.tls = tls; ok = true; return l;
        } finally { if (!ok) try { s.close(); } catch (IOException e) { } }
    }

    /** Begins TLS as HttpsURLConnection does: with the name of the site and the word that HTTP/1.1 follows. What stands in front of a NAS may choose by either. */
    static void named(SSLSocket t, String host) { try { SSLParameters q = t.getSSLParameters(); SSLParameters.class.getMethod("setApplicationProtocols", String[].class).invoke(q, (Object) new String[] { "http/1.1" }); t.setSSLParameters(q); } catch (Exception e) { /* older than Android 10 */ } if (host.indexOf('.') < 0 || host.matches("[0-9.]+") || host.indexOf(':') >= 0) return; try { SSLParameters p = t.getSSLParameters(); SSLParameters.class.getMethod("setServerNames", List.class).invoke(p, Collections.singletonList(Class.forName("javax.net.ssl.SNIHostName").getConstructor(String.class).newInstance(host))); t.setSSLParameters(p); } catch (Exception e) { /* a name that is not allowed there */ } }
    /** Every address of the name in turn, as a browser does. */
    private static Socket reach(String host, int port, int wait) throws IOException { IOException last = null; for (InetAddress a : InetAddress.getAllByName(host)) { Socket s = new Socket(); try { s.connect(new InetSocketAddress(a, port), wait); return s; } catch (IOException e) { last = e; try { s.close(); } catch (IOException x) { } } } throw last == null ? new UnknownHostException(host) : last; }

    /** Short requests under way. When the phone changes networks, the ones left on the old network would wait for a minute. */
    private final Set<HttpURLConnection> busy = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<HttpURLConnection, Boolean>()));
    void track(HttpURLConnection c) { busy.add(c); }
    void done(HttpURLConnection c) { busy.remove(c); }
    public List<HttpURLConnection> underWay() { synchronized (busy) { return new ArrayList<HttpURLConnection>(busy); } }
    public void drop(List<HttpURLConnection> l) { for (HttpURLConnection c : l) if (busy.contains(c)) c.disconnect(); }

    IOException map(IOException e) {
        if (e instanceof SSLException && seenFp != null) { String f = seenFp; seenFp = null; return new CertError(f); }
        return e;
    }

    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
        try { while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { in.close(); }
        return o.toByteArray();
    }

    private static void okHttp(HttpURLConnection c) throws IOException {
        int r = c.getResponseCode();
        if (r / 100 == 3) throw new IOException("REDIRECT " + c.getHeaderField("Location"));
        if (r != 200) throw new IOException("HTTP " + r);
    }

    private static JSONObject parse(HttpURLConnection c, String api) throws IOException {
        okHttp(c);
        String s = new String(all(c.getInputStream()), "UTF-8");
        JSONObject o;
        try { o = new JSONObject(s); } catch (JSONException e) { throw new IOException("NOT_DSM"); }
        if (!o.optBoolean("success")) {
            JSONObject er = o.optJSONObject("error");
            int code = er == null ? 100 : er.optInt("code", 100);
            JSONArray sub = er == null ? null : er.optJSONArray("errors");
            if (sub != null && sub.length() > 0 && sub.optJSONObject(0) != null) code = sub.optJSONObject(0).optInt("code", code);
            throw new ApiError(code, api);
        }
        JSONObject d = o.optJSONObject("data"); JSONArray l = o.optJSONArray("data"); if (l != null) try { return new JSONObject().put("list", l); } catch (JSONException e) { }
        return d == null ? new JSONObject() : d;
    }

    private static byte[] body(Map<String, String> p) throws IOException {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : p.entrySet()) {
            if (b.length() > 0) b.append('&');
            b.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        }
        return b.toString().getBytes("UTF-8");
    }
    private JSONObject post(String cgi, String api, Map<String, String> p) throws IOException {
        byte[] body = body(p);
        for (int i = 0; ; i++) { String at = way(); try { return post(at, cgi, api, body); } catch (IOException e) { if (!left(e, at) || i > 1) throw e; } }
    }
    private JSONObject post(String at, String cgi, String api, byte[] body) throws IOException {
        HttpURLConnection c = conn(at, "/webapi/" + cgi, true); track(c);
        try {
            if (api.endsWith("Package.Server")) { done(c); c.setReadTimeout(180000); } // DSM asks every source by itself first
            if (api.endsWith("LetsEncrypt")) { done(c); c.setReadTimeout(600000); } // DSM answers when the certificate is ready
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            OutputStream o = c.getOutputStream(); o.write(body); o.close();
            return parse(c, api);
        } catch (IOException e) { throw map(e); } finally { done(c); }
    }

    /** DSM and package releases differ in API versions, so the wanted one is fitted into the supported range. */
    private synchronized int fit(String api, int ver) {
        renew(api, ver, 5 * 60000L); JSONObject i = info == null ? null : info.optJSONObject(api);
        return i == null ? ver : Math.max(i.optInt("minVersion", 1), Math.min(ver, i.optInt("maxVersion", ver)));
    }
    /** A package that was updated meanwhile knows more than the list says that was read before. A list that cannot be read again stays as it was. */
    private synchronized void renew(String api, int ver, long age) {
        JSONObject old = info, i = old == null ? null : old.optJSONObject(api); long at = infoAt; if (i == null || i.optInt("maxVersion", ver) >= ver || System.currentTimeMillis() - at < age) return;
        info = null; try { cgi("SYNO.API.Auth"); } catch (IOException e) { if (info == null) info = old; } infoAt = System.currentTimeMillis();
    }
    public boolean has(String api) throws IOException { cgi("SYNO.API.Auth"); return info.has(api); }
    /** The newest version of an API that this NAS knows, 0 when it has none. want: the one that is hoped for. */
    public int max(String api, int want) throws IOException { cgi("SYNO.API.Auth"); renew(api, want, 5000); JSONObject i = info.optJSONObject(api); return i == null ? 0 : i.optInt("maxVersion", 1); }

    private synchronized String cgi(String api) throws IOException {
        // Asked again for an unknown API: a package may have been installed since
        if (info == null || (!info.has(api) && System.currentTimeMillis() - infoAt > 30000)) {
            Map<String, String> p = new LinkedHashMap<String, String>();
            p.put("api", "SYNO.API.Info"); p.put("version", "1"); p.put("method", "query"); p.put("query", "all");
            info = post("query.cgi", "SYNO.API.Info", p); infoAt = System.currentTimeMillis();
        }
        JSONObject i = info.optJSONObject(api);
        if (i == null) throw new ApiError(102, api);
        String s = i.optString("path", "entry.cgi");
        return s.matches("[A-Za-z0-9_./]+") && !s.contains("..") ? s : "entry.cgi";
    }

    /** Logs in and returns the device token, if DSM issued one (it replaces the 2FA code next time). */
    public synchronized String login(String otp) throws IOException { boolean own = safe.get() == null && (base.startsWith("https:") || route.startsWith("https:")); if (own) safe.set(true); try { for (int i = 0; ; i++) { String at = way(); try { return login(at, otp); } catch (ApiError e) { throw e; } catch (IOException e) { if (i > 1 || !left(e, at)) throw e; } } } finally { if (own) safe.remove(); } } // a new sign-in at home over http must not carry the password in the open
    private String login(String at, String otp) throws IOException {
        String cgi = cgi("SYNO.API.Auth");
        int max = info.optJSONObject("SYNO.API.Auth").optInt("maxVersion", 3);
        sess.remove(hostOf(at));
        Map<String, String> p = new LinkedHashMap<String, String>();
        p.put("api", "SYNO.API.Auth"); p.put("version", String.valueOf(Math.min(max, 6))); p.put("method", "login");
        p.put("account", user); p.put("passwd", pass); p.put("format", "sid");
        p.put("enable_syno_token", "yes");
        p.put("device_name", "Polka Android");
        if (otp != null && otp.length() > 0) { p.put("otp_code", otp); p.put("enable_device_token", "yes"); }
        else if (device != null) p.put("device_id", device);
        JSONObject d = post(at, cgi, "SYNO.API.Auth", body(p));
        String t = d.optString("synotoken", "");
        sess.put(hostOf(at), new Sess(d.optString("sid", ""), t.length() > 0 ? t : null));
        String dev = d.optString("did", d.optString("device_id", ""));
        if (otp != null && otp.length() > 0 && dev.length() > 0) device = dev;
        note(); return device;
    }
    private static void note() { synchronized (signed) { signed.add(System.currentTimeMillis()); while (signed.size() > 60) signed.remove(0); } Sink k = sink; if (k != null) k.signed(System.currentTimeMillis()); }

    /** The same account at another main address and nothing else, so that what answers is surely that address and not a reserve one. */
    Syno twin(String url, String pin) throws IOException { return new Syno(url, user, pass, device, pin); }
    /** Takes over the other ways to the NAS. What was trusted at home stays trusted: the name the certificate was checked against has changed. */
    void adopt(Syno was) { if (was.home != null) { home(was.home, was.homePin != null ? was.homePin : was.homeFp); proved = was.proved; } String q = was.qc; if (q != null) { quick(q); if (!only) tld = was.tld; } }
    String device() { return device; } String homePin() { return homePin; } String quickId() { return only ? null : qc; }
    /** What tells one NAS from another: its serial number and the moment it was started. Loaders give the same number to many, but hardly two of them were started in the same minutes. */
    private Object[] who() throws IOException, JSONException { long a = System.currentTimeMillis(); JSONObject o = call("SYNO.DSM.Info", 2, "getinfo", new LinkedHashMap<String, String>()); String n = o.optString("serial") + "|" + o.optString("model"); long up = o.optLong("uptime", -1); if (n.length() < 3 || up < 0) throw new IOException("MAINBLIND"); return new Object[] { n, (a + System.currentTimeMillis()) / 2000 - up }; }
    static boolean same(Syno a, Syno b) throws IOException, JSONException { Object[] x = a.who(), y = b.who(); return x[0].equals(y[0]) && Math.abs((Long) x[1] - (Long) y[1]) < 300; }

    /** When this app itself signed in: such entries of the log are no news. */
    static final List<Long> signed = new ArrayList<Long>(); interface Sink { void signed(long at); } static volatile Sink sink;
    public void logout() {
        List<Object[]> own; synchronized (this) { own = new ArrayList<Object[]>(side.values()); side.clear(); } for (Object[] x : own) end(x);
        List<Map.Entry<String, Sess>> l; synchronized (sess) { l = new ArrayList<Map.Entry<String, Sess>>(sess.entrySet()); }
        for (String at : new LinkedHashSet<String>(Arrays.asList(route, base, String.valueOf(quick)))) for (Map.Entry<String, Sess> e : l) if (e.getKey().equals(hostOf(at))) try {
            Map<String, String> p = new LinkedHashMap<String, String>();
            p.put("api", "SYNO.API.Auth"); p.put("version", "1"); p.put("method", "logout"); p.put("_sid", e.getValue().sid);
            post(at, cgi("SYNO.API.Auth"), "SYNO.API.Auth", body(p)); break;
        } catch (Exception x) { /* session dies on its own */ }
        sess.clear();
    }

    // ---- sessions
    // DSM ties a session to the address it was opened from. At home the phone has an address of its own, through the outside name the router stands in between, so each way needs a session of its own: with a single one the requests would throw each other out.

    private static final class Sess { final String sid, token; Sess(String s, String t) { sid = s; token = t; } }
    private final Map<String, Sess> sess = Collections.synchronizedMap(new HashMap<String, Sess>()); private volatile long barred; private volatile int again; private volatile String lost = "";
    private static String hostOf(String at) { try { return new URL(at).getHost(); } catch (MalformedURLException e) { return at; } }
    private String sid(String at) { Sess s = sess.get(hostOf(at)); return s == null ? null : s.sid; }
    private String token(String at) { Sess s = sess.get(hostOf(at)); return s == null ? null : s.token; }
    /** For the report: how often it had to sign in again and why, no addresses. */
    public String story() { return "\u0441\u0435\u0430\u043d\u0441\u043e\u0432 " + sess.size() + ", \u043f\u043e\u0432\u0442\u043e\u0440\u043d\u044b\u0445 \u0432\u0445\u043e\u0434\u043e\u0432 " + again + (lost.length() > 0 ? ", \u043f\u043e\u0441\u043b\u0435\u0434\u043d\u0438\u0439 \u043a\u043e\u0434 " + lost : "") + (home != null && !home.startsWith("https:") && base.startsWith("https:") ? ", \u0434\u043e\u043c\u0430\u0448\u043d\u0438\u0439 https " + (tls != null ? "\u0435\u0441\u0442\u044c" : "\u043d\u0435\u0442" + (tlsWhy.length() > 0 ? " (" + tlsWhy + ")" : "")) : "") + (barred > System.currentTimeMillis() ? ", \u0434\u043e\u043c\u0430\u0448\u043d\u0438\u0439 \u0430\u0434\u0440\u0435\u0441 \u043e\u0442\u043b\u043e\u0436\u0435\u043d" : ""); }

    private static boolean expired(ApiError e) { return e.code == 106 || e.code == 107 || e.code == 119 || e.code == 150; } // 150: signed in from another address, as after a change of network

    /** Makes sure there is a session for this address other than the dead one, unless another thread already did it. why: the answer of DSM, 0 if there was no session yet. */
    private synchronized void renew(String at, String dead, int why) throws IOException {
        String now = sid(at); if (now != null && !now.equals(dead)) return; if (dead != null) { again++; lost = String.valueOf(why); }
        if (at.startsWith("https:") || !base.startsWith("https:")) { login(at, null); return; } // a NAS that was added by plain http has nothing better
        String t = tls; if (t == null) t = homeTls(); if (t != null) { login(t, null); return; } // the same machine, so the same session
        // At home there is no https for the password. A session opened outside may do, if this DSM does not look at addresses; if it does, home is of no use for a while.
        String out = only ? seekFor() : base, lent = sid(out);
        if (dead != null && dead.equals(lent) && why == 150) { sess.remove(hostOf(at)); barred = System.currentTimeMillis() + 600000; if (route.equals(at)) route = rest(); return; }
        if (lent == null || lent.equals(dead)) login(out, null); Sess s = sess.get(hostOf(out)); if (s != null) sess.put(hostOf(at), s);
    }
    /** The session for this address, opened if need be. Null if this address is given up: then ask for the way again. */
    private String have(String at) throws IOException { String s = sid(at); if (s != null) return s; renew(at, null, 0); return sid(at); }

    public JSONObject call(String api, int ver, String method, Map<String, String> params) throws IOException {
        for (int i = 0; ; i++) {
            String at = way(), s; try { s = have(at); } catch (ApiError e) { throw e; } catch (IOException e) { if (i > 2 || !left(e, at)) throw e; continue; } if (s == null) { if (i > 2) throw new ApiError(150, api); continue; }
            Map<String, String> p = new LinkedHashMap<String, String>();
            String cgi = cgi(api);
            p.put("api", api); p.put("version", String.valueOf(fit(api, ver))); p.put("method", method);
            p.putAll(params); p.put("_sid", s);
            try { return post(at, cgi, api, body(p)); }
            catch (ApiError e) { if (i > 2 || !expired(e)) throw e; renew(at, s, e.code); }
            catch (IOException e) { if (i > 2 || !left(e, at)) throw e; }
        }
    }

    private volatile boolean bare;
    private static final String ARC = "/webman/3rdparty/arc-control/";
    /** A script of the ARC Control package. It wants the DSM session, the token of the session and an administrator. body == null means GET. An action is never sent twice: the NAS may already be restarting. */
    public JSONObject arc(String path, String body) throws IOException {
        if (!path.matches("[A-Za-z-]+\\.cgi(\\?[A-Za-z0-9_=&%.,:+-]*)?")) throw new IllegalArgumentException("path");
        for (int i = 0; ; i++) {
            String at = way(), s = have(at); if (s == null) continue; if (token(at) == null && !bare) { renew(at, s, 0); bare = token(at) == null; s = sid(at); } HttpURLConnection c = null; boolean sent = false;
            try {
                c = conn(at, ARC + "scripts/" + path, true); c.setReadTimeout(180000);
                if (body != null) { byte[] b = body.getBytes("UTF-8"); c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.length); c.connect(); sent = true; OutputStream o = c.getOutputStream(); o.write(b); o.close(); }
                int r = c.getResponseCode(); if (r == 404) throw new IOException("NOARC"); okHttp(c); String t = new String(all(c.getInputStream()), "UTF-8"), u = t.trim(); JSONObject o;
                if (u.startsWith("{")) try { o = new JSONObject(u); } catch (JSONException e) { o = new JSONObject().put("success", true).put("text", t); } else if (u.startsWith("[")) o = new JSONObject().put("success", true).put("list", new JSONArray(u)); else { if (u.startsWith("<")) throw new IOException("NOARC"); o = new JSONObject().put("success", true).put("text", t); }
                if (o.has("auth") && !o.optBoolean("auth", true)) { if (o.optString("reason").equals("not-admin")) throw new ApiError(105, "ARC"); if (i > 0) throw new ApiError(119, "ARC"); renew(at, s, 119); continue; }
                return o;
            } catch (JSONException e) { throw new IOException("NOT_DSM"); }
            catch (ApiError e) { throw e; }
            catch (IOException e) { e = map(e); if (sent && !(e instanceof ConnectException) || i > 1 || !left(e, at)) throw e; }
            finally { if (c != null) c.disconnect(); }
        }
    }
    private static final String RR = "/webman/3rdparty/rr-manager/scripts/api.cgi?action=";
    /** The script of RR Manager. p == null only asks. An order is never sent twice. */
    JSONObject rr(String action, Map<String, String> p, String lang) throws IOException {
        boolean ask = p == null || action.equals("read"); String more = (lang == null ? "" : "&lang=" + (lang.equals("en") ? "en_US" : lang + "_" + lang.toUpperCase(Locale.ROOT))) + (ask && p != null ? "&" + Rr.form(p) : "");
        for (int i = 0; ; i++) {
            String at = way(), s = have(at); if (s == null) { if (i > 2) throw new ApiError(150, "RR"); continue; } if (token(at) == null && !bare) { renew(at, s, 0); bare = token(at) == null; } HttpURLConnection c = null; boolean sent = false;
            try {
                c = conn(at, RR + action + more, true); c.setReadTimeout(180000);
                if (!ask) { byte[] b = Rr.form(p).getBytes("UTF-8"); c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8"); c.setFixedLengthStreamingMode(b.length); c.connect(); sent = true; OutputStream o = c.getOutputStream(); o.write(b); o.close(); }
                int r = c.getResponseCode(); if (r == 404) throw new IOException("NORR"); InputStream in = r >= 400 ? c.getErrorStream() : c.getInputStream(); String t = in == null ? "" : new String(all(in), "UTF-8").trim(); if (!t.startsWith("{")) { okHttp(c); if (ask && i == 0) { renew(at, s, 119); continue; } throw new IOException("NORR"); } // the page of the sign-in: the session is over
                JSONObject o = new JSONObject(t); if (o.optBoolean("ok")) return o; String e = o.optString("error"); throw new IOException(r == 409 || e.matches("(?i).*busy.*|.*already running.*") ? "RR busy" : "RR say " + (e.length() > 300 ? e.substring(0, 300) : e));
            } catch (JSONException e) { throw new IOException("RR odd"); }
            catch (ApiError e) { throw e; }
            catch (IOException e) { if (String.valueOf(e.getMessage()).matches("(?s)(RR |NORR).*")) throw e; e = map(e); if (sent && !(e instanceof ConnectException) || i > 1 || !left(e, at)) throw e; }
            finally { if (c != null) c.disconnect(); }
        }
    }
    /** Does that script answer one who has not signed in? Asks for a work that does not exist, so nothing happens either way. */
    boolean rrOpen() throws IOException { HttpURLConnection c = conn(way(), RR + "none", false); try { int r = c.getResponseCode(); InputStream in = r >= 400 ? c.getErrorStream() : c.getInputStream(); return in != null && new String(all(in), "UTF-8").contains("Unsupported action"); } catch (IOException e) { throw map(e); } finally { c.disconnect(); } }
    /** A file that ARC Control gives: a snapshot of the configuration, a report, an image. */
    public void arcFile(String path, OutputStream out, Progress pr) throws IOException {
        if (!path.matches("[A-Za-z-]+\\.cgi(\\?[A-Za-z0-9_=&%.,:+-]*)?")) throw new IllegalArgumentException("path"); String at = ready();
        HttpURLConnection c = conn(at, ARC + "scripts/" + path, true); try { c.setReadTimeout(180000); okHttp(c); String t = String.valueOf(c.getContentType()); InputStream in = c.getInputStream(); byte[] b = new byte[65536]; long d = 0; int n; boolean json = t.startsWith("application/json"); while ((n = in.read(b)) > 0) { if (d == 0 && json && c.getHeaderField("Content-Disposition") == null) throw new IOException("ARCFILE"); out.write(b, 0, n); pr.at(d += n); } if (d == 0) throw new IOException("ARCFILE"); } catch (IOException e) { throw map(e); } finally { c.disconnect(); }
    }
    public String token() { return token(route); }
    private String ready() throws IOException { for (int i = 0; ; i++) { String at = way(); if (have(at) != null || i > 1) return at; } }
    /** Opens a session for an address that another window is going to use. */
    public void ready(String at) throws IOException { have(at); }
    /** The page of ARC Control, for its own window. */
    public byte[] arcPage() throws IOException { HttpURLConnection c = conn(ready(), ARC + "ui/index.html", true); try { if (c.getResponseCode() == 404) throw new IOException("NOARC"); okHttp(c); return all(c.getInputStream()); } catch (IOException e) { throw map(e); } finally { c.disconnect(); } }

    /** Passwords and private keys travel only over https: from a plain home address this one call goes to the main one. */
    private void needTls() throws IOException { if (!route.startsWith("https:") && !base.startsWith("https:")) throw new IOException("PLAIN"); safe.set(true); }
    public JSONObject callSafe(String api, int ver, String method, Map<String, String> p) throws IOException { try { needTls(); return call(api, ver, method, p); } finally { safe.remove(); } }
    /** The output of a long job, its last part when it is large. */
    public String text(String api, int ver, String method, Map<String, String> params) throws IOException {
        call("SYNO.DSM.Network", 1, "list", new LinkedHashMap<String, String>()); // the session is alive: the job itself is sent only once
        Map<String, String> p = new LinkedHashMap<String, String>(); String cgi = cgi(api); p.put("api", api); p.put("version", String.valueOf(fit(api, ver))); p.put("method", method); p.putAll(params); String at = ready(); p.put("_sid", sid(at)); StringBuilder q = new StringBuilder(); for (Map.Entry<String, String> e : p.entrySet()) q.append(q.length() > 0 ? "&" : "").append(enc(e.getKey())).append('=').append(enc(e.getValue())); byte[] body = q.toString().getBytes("UTF-8");
        HttpURLConnection c = conn(at, "/webapi/" + cgi, true); try { c.setReadTimeout(900000); c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8"); OutputStream w = c.getOutputStream(); w.write(body); w.close(); okHttp(c); InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) { if (o.size() > 400000) { byte[] x = o.toByteArray(); o.reset(); o.write(x, x.length - 100000, 100000); } o.write(b, 0, n); } String t = new String(o.toByteArray(), "UTF-8"); if (t.trim().startsWith("{")) try { JSONObject r = new JSONObject(t), x = r.optJSONObject("error"); if (!r.optBoolean("success", true)) throw new ApiError(x == null ? 100 : x.optInt("code", 100), api); } catch (JSONException e) { } return t; } finally { c.disconnect(); } }
    /** A settings call: values keep their JSON types and are written the way this API of this DSM wants them. */
    public JSONObject data(String api, int ver, String method, JSONObject d, boolean secret) throws IOException {
        if (secret) try { needTls(); return data(api, ver, method, d, false); } finally { safe.remove(); }
        cgi(api); JSONObject i; synchronized (this) { i = info.optJSONObject(api); }
        boolean json = i != null && "JSON".equals(i.optString("requestFormat")); Map<String, String> p = new LinkedHashMap<String, String>();
        for (Iterator<String> k = d.keys(); k.hasNext(); ) { String n = k.next(); Object v = d.opt(n); p.put(n, v instanceof String && json ? JSONObject.quote((String) v) : String.valueOf(v)); }
        return call(api, ver, method, p);
    }
    /** One file of a form: small enough to be kept in memory, unlike the uploads to File Station. */
    public static final class Part {
        final String field, name, type; final byte[] data;
        public Part(String field, String name, String type, byte[] data) { this.field = field; this.name = name.replaceAll("[\\r\\n\"\\\\/]", "_"); this.type = type; this.data = data; }
    }
    /** A call with files. Most APIs want the envelope in the address, Download Station wants it in the form. */
    public JSONObject form(String api, int ver, String method, boolean inUrl, Map<String, String> fields, Part... parts) throws IOException {
        for (int i = 0; ; i++) {
            String at = way(), s = have(at); if (s == null) continue; cgi(api);
            try { return form1(at, s, api, ver, method, inUrl, fields, parts); }
            catch (ApiError e) { if (i > 1 || !(expired(e) || (i == 0 && e.code == 105))) throw e; renew(at, s, e.code); }
            catch (IOException e) { if (i > 1 || !left(e, at)) throw e; }
        }
    }
    private JSONObject form1(String at, String s, String api, int ver, String method, boolean inUrl, Map<String, String> fields, Part... parts) throws IOException {
        String bd = "----Polka" + Long.toHexString(System.nanoTime()) + Long.toHexString(new Random().nextLong()), url = "/webapi/" + cgi(api);
        Map<String, String> f = new LinkedHashMap<String, String>(); ver = fit(api, ver);
        if (inUrl) { url += "?api=" + api + "&version=" + ver + "&method=" + method + "&_sid=" + enc(s); String token = token(at); if (token != null) url += "&SynoToken=" + enc(token); }
        else { f.put("api", api); f.put("version", String.valueOf(ver)); f.put("method", method); f.put("_sid", s); }
        f.putAll(fields); ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (Map.Entry<String, String> e : f.entrySet()) o.write(("--" + bd + "\r\nContent-Disposition: form-data; name=\"" + e.getKey() + "\"\r\n\r\n" + e.getValue() + "\r\n").getBytes("UTF-8"));
        for (Part x : parts) if (x != null) {
            o.write(("--" + bd + "\r\nContent-Disposition: form-data; name=\"" + x.field + "\"; filename=\"" + x.name + "\"\r\nContent-Type: " + x.type + "\r\n\r\n").getBytes("UTF-8")); o.write(x.data); o.write("\r\n".getBytes("UTF-8"));
        }
        o.write(("--" + bd + "--\r\n").getBytes("UTF-8"));
        HttpURLConnection c = conn(at, url, true);
        try { c.setRequestMethod("POST"); c.setDoOutput(true); c.setReadTimeout(300000); c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + bd); c.setFixedLengthStreamingMode(o.size()); OutputStream w = c.getOutputStream(); o.writeTo(w); w.close(); return parse(c, api); }
        catch (IOException e) { c.disconnect(); throw map(e); }
    }
    public void importCert(byte[] key, byte[] cert, byte[] inter, String id, String desc, boolean def) throws IOException {
        try { needTls(); Map<String, String> f = new LinkedHashMap<String, String>(); f.put("id", id); f.put("desc", desc.replaceAll("[\\r\\n]", " ")); f.put("as_default", def ? "true" : "");
        String t = "application/x-x509-ca-cert"; form("SYNO.Core.Certificate", 1, "import", true, f, new Part("key", "key.pem", t, key), new Part("cert", "cert.pem", t, cert), inter == null ? null : new Part("inter_cert", "inter_cert.pem", t, inter)); } finally { safe.remove(); }
    }
    /** Adds a file to a note together with its new text. ref is the mark of a picture inside the text, null for a plain attachment. */
    public JSONObject noteAttach(JSONObject d, String name, String type, byte[] data, String ref) throws IOException {
        try {
            JSONObject a = new JSONObject().put("action", "create").put("format", "raw").put("name", "file0").put("source", name); if (ref != null) a.put("ref", ref).put("rotate", true);
            Map<String, String> f = new LinkedHashMap<String, String>();
            for (Iterator<String> k = d.keys(); k.hasNext(); ) { String n = k.next(); Object v = d.opt(n); f.put(n, v instanceof String ? JSONObject.quote((String) v) : String.valueOf(v)); }
            f.put("attachment", new JSONArray().put(a).toString());
            return form("SYNO.NoteStation.Note", 3, "set", true, f, new Part("file0", name, type, data));
        } catch (JSONException e) { throw new IOException(e); }
    }
    public void noteFile(String note, String file, OutputStream out, Progress pr) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("object_id", JSONObject.quote(note)); p.put("file_id", JSONObject.quote(file)); p.put("format", JSONObject.quote("raw"));
        save("SYNO.NoteStation.Note", 3, p, out, pr);
    }
    /** MD5 of a file, counted by the NAS itself. */
    public String md5(String path) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("file_path", JSONObject.quote(path));
        String id = JSONObject.quote(call("SYNO.FileStation.MD5", 2, "start", p).optString("taskid")); p.clear(); p.put("taskid", id);
        for (int i = 0; i < 1200; i++) {
            JSONObject r = call("SYNO.FileStation.MD5", 2, "status", p); if (r.optBoolean("finished")) return r.optString("md5", "").toLowerCase(Locale.ROOT);
            try { Thread.sleep(i < 10 ? 60 : 400); } catch (InterruptedException e) { throw new InterruptedIOException(); }
        }
        throw new SocketTimeoutException();
    }

    /** Whether the file on the NAS already is what we were about to send: the answer to an upload may be lost although the file has arrived. */
    public boolean same(String path, String md5) throws IOException { try { return md5 != null && md5.equalsIgnoreCase(md5(path)); } catch (ApiError e) { return false; } }

    /** Opens a binary response (thumbnail or download); DSM reports errors as JSON instead. */
    public HttpURLConnection open(String api, int ver, String method, Map<String, String> params) throws IOException {
        return open(api, ver, method, params, null);
    }
    public HttpURLConnection open(String api, int ver, String method, Map<String, String> params, String range) throws IOException {
        if (api.startsWith("IMMICH.")) return im().open(api, params, range);
        for (int i = 0; ; i++) {
            String at = way(), s = have(at); if (s == null) continue;
            String path = cgi(api); StringBuilder q = new StringBuilder("/webapi/" + path + "?api=" + api + "&version=" + fit(api, ver) + "&method=" + method);
            for (Map.Entry<String, String> e : params.entrySet()) q.append('&').append(enc(e.getKey())).append('=').append(enc(e.getValue()));
            q.append("&_sid=").append(enc(s));
            HttpURLConnection c = conn(at, q.toString(), true);
            if (range != null) { c.setRequestProperty("Range", range); c.setRequestProperty("Accept-Encoding", "identity"); }
            boolean small = api.contains("Thumb"); if (small) track(c);
            try {
                if (range == null || c.getResponseCode() != 206) okHttp(c);
                String t = c.getContentType();
                // A real .json file is sent with a Content-Disposition header, an API error is not.
                if (t != null && (t.contains("json") || t.startsWith("text/plain")) && c.getHeaderField("Content-Disposition") == null) {
                    parse(c, api); throw new IOException("NOT_DSM");
                }
                return c;
            } catch (ApiError e) { if (i > 1 || !expired(e)) throw e; renew(at, s, e.code); }
            catch (IOException e) { c.disconnect(); if (i > 1 || !left(e, at)) throw map(e); }
            finally { if (small) done(c); }
        }
    }

    /** A path that the NAS itself has given, opened at the address in use. */
    HttpURLConnection path(String path) throws IOException { return path(path, 60000); }
    /** wait: how long the NAS may think before it begins to answer, and be silent later. */
    HttpURLConnection path(String path, int wait) throws IOException { HttpURLConnection c = conn(path); try { c.setReadTimeout(wait); okHttp(c); return c; } catch (IOException e) { c.disconnect(); throw map(e); } }
    /** For answers where data is a list and not an object. */
    JSONArray list(String api, int ver, String method, Map<String, String> p) throws IOException { JSONArray l = call(api, ver, method, p).optJSONArray("list"); return l == null ? new JSONArray() : l; }

    static Map<String, String> fileParams(String path) {
        Map<String, String> p = new LinkedHashMap<String, String>();
        p.put("path", new JSONArray().put(path).toString()); p.put("mode", "download"); return p;
    }
    static Map<String, String> photoParams(String unit, String key) {
        Map<String, String> p = new LinkedHashMap<String, String>(); if (Immich.id(unit)) { p.put("id", unit); return p; } if (!String.valueOf(unit).matches("\\d{1,18}")) throw new IllegalArgumentException("unit");
        p.put("unit_id", "[" + unit + "]"); if (key != null && key.length() > 0) p.put("cache_key", JSONObject.quote(key)); return p;
    }
    public void download(String path, OutputStream out, Progress pr) throws IOException { save("SYNO.FileStation.Download", 2, fileParams(path), out, pr); }
    /** space is SYNO.Foto (personal) or SYNO.FotoTeam (shared). */
    public void downloadPhoto(String space, String unit, String key, OutputStream out, Progress pr) throws IOException {
        save(space + (Immich.SPACE.equals(space) ? ".Shown" : ".Download"), 1, photoParams(unit, key), out, pr); // for the screen; what is saved to the phone goes by way of resume
    }
    private void save(String api, int ver, Map<String, String> p, OutputStream out, Progress pr) throws IOException { save(api, ver, "download", p, out, pr); }
    void save(String api, int ver, String method, Map<String, String> p, OutputStream out, Progress pr) throws IOException {
        HttpURLConnection c = open(api, ver, method, p);
        try {
            InputStream in = c.getInputStream(); byte[] b = new byte[65536]; int n; long d = 0;
            String cl = c.getHeaderField("Content-Length"); long want = cl == null ? -1 : Long.parseLong(cl);
            while ((n = in.read(b)) > 0) { out.write(b, 0, n); d += n; pr.at(d); }
            if (want >= 0 && d != want) throw new EOFException("short download");
        } finally { c.disconnect(); }
    }

    /** Where a download goes: how much of it is already there, and a way to write on or from the start. */
    interface Target { long have() throws IOException; OutputStream open(boolean on) throws IOException; String stamp(); void stamp(String s); }
    /** Goes on from the bytes that are already there, if the NAS still has the same file. */
    void resume(String api, int ver, Map<String, String> p, Target part, long size, Progress pr) throws IOException {
        long from = size > 0 && part.stamp() != null ? part.have() : 0; if (from > size) from = 0; HttpURLConnection c = null;
        if (from > 0) try {
            long ask = Math.min(from, size - 1); c = open(api, ver, "download", p, "bytes=" + ask + "-"); String r = String.valueOf(c.getHeaderField("Content-Range")).trim();
            if (c.getResponseCode() != 206 || !r.startsWith("bytes " + ask + "-") || !r.endsWith("/" + size) || !stampOf(c, size).equals(part.stamp())) { c.disconnect(); c = null; from = 0; } else if (from == size) { c.disconnect(); pr.at(size); return; }
        } catch (IOException e) { if (!String.valueOf(e.getMessage()).startsWith("HTTP 416")) throw e; c = null; from = 0; }
        if (c == null) { c = open(api, ver, "download", p); part.stamp(stampOf(c, size)); }
        try {
            OutputStream out = part.open(from > 0);
            try { InputStream in = c.getInputStream(); byte[] b = new byte[65536]; int n; long d = from; String cl = c.getHeaderField("Content-Length"); long want = cl == null ? -1 : from + Long.parseLong(cl); pr.at(d);
                while ((n = in.read(b)) > 0) { out.write(b, 0, n); d += n; pr.at(d); } if (want >= 0 && d != want) throw new EOFException("short download"); } finally { out.close(); }
        } finally { c.disconnect(); }
    }
    private static String stampOf(HttpURLConnection c, long size) { String e = c.getHeaderField("ETag"), l = c.getHeaderField("Last-Modified"); return size + "|" + (e == null ? "" : e) + "|" + (l == null ? "" : l); }

    /** One piece of a file. Returns the name under which the NAS keeps what has come so far, or null if it does not say. */
    String slice(String folder, String name, long size, long mtime, String tmp, final byte[] b, final int n, boolean last, Progress pr) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(), h = new LinkedHashMap<String, String>(); p.put("path", folder); p.put("create_parents", "true"); p.put("overwrite", "true"); if (mtime > 0) p.put("mtime", String.valueOf(mtime));
        h.put("X-TYPE-NAME", "SLICEUPLOAD"); h.put("X-FILE-SIZE", String.valueOf(size)); h.put("X-FILE-CHUNK-END", String.valueOf(last)); if (tmp != null) h.put("X-TMP-FILE", tmp);
        for (int i = 0; ; i++) { String at = way(), s = have(at); if (s == null) continue; cgi("SYNO.FileStation.Upload");
            try { JSONObject r = send1(at, s, "SYNO.FileStation.Upload", 2, true, p, name, n, new Source() { public InputStream open() { return new ByteArrayInputStream(b, 0, n); } }, pr, h); String t = r.optString("tmpfile", r.optString("tmp_file", "")); return t.matches("[\\x21-\\x7e]{1,512}") ? t : null; }
            catch (ApiError e) { if (i > 1 || !expired(e)) throw e; renew(at, s, e.code); } // refused, so nothing was added; after a broken connection it is the caller who decides
            catch (IOException e) { left(e, at); throw e; } }
    }

    /** Returns false when DSM skipped the file because the name is taken. */
    public boolean upload(String folder, String name, long size, long mtime, boolean overwrite, Source src, Progress pr) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>();
        p.put("path", folder); p.put("create_parents", "true"); p.put("overwrite", String.valueOf(overwrite));
        if (mtime > 0) p.put("mtime", String.valueOf(mtime));
        // Of two files sent at the same moment DSM may refuse one with "the name is taken", though there is no such file. So the NAS is asked, and if the name is free, the file is sent again.
        for (int i = 0; ; i++) try { return !send("SYNO.FileStation.Upload", 2, true, p, name, size, src, pr).optBoolean("blSkip"); }
            catch (ApiError e) { if (e.code != 414 && e.code != 1805 || i >= 3) throw e; if (!overwrite && sizeOf(folder + "/" + name) >= 0) return false; try { Thread.sleep(300 + 500 * i); } catch (InterruptedException x) { throw new InterruptedIOException(); } }
    }
    /** Puts a picture into Synology Photos. Returns false when Photos already had a file with this name there. */
    public boolean uploadPhoto(String space, String name, long size, long mtime, String duplicate, Source src, Progress pr) throws IOException { if (Immich.SPACE.equals(space)) { boolean ok = im().upload(name, size, mtime, src, pr); if (!ok && Boolean.TRUE.equals(Immich.binned.get())) throw new Immich.Bad("bin"); return ok; } return !"ignore".equals(photo(space, name, size, mtime, duplicate, src, pr).optString("action")); }
    /** The same for the backup. Cameras start their numbers again, so a taken name may belong to another picture: then ours goes in beside it. */
    public boolean backupPhoto(String space, String name, long size, long mtime, Source src, Progress pr) throws IOException {
        if (Immich.SPACE.equals(space)) return im().upload(name, size, mtime, src, pr);
        JSONObject r = photo(space, name, size, mtime, "ignore", src, pr); if (!"ignore".equals(r.optString("action"))) return true;
        long id = r.optLong("id"), have = -1; if (id <= 0) return false;
        try { Map<String, String> p = new LinkedHashMap<String, String>(); p.put("id", "[" + id + "]"); JSONArray l = call(space + ".Browse.Item", 1, "get", p).optJSONArray("list"); JSONObject o = l == null ? null : l.optJSONObject(0); if (o != null && name.equalsIgnoreCase(o.optString("filename"))) have = o.optLong("filesize", -1); } catch (ApiError e) { return false; }
        if (have <= 0 || have == size) return false;
        photo(space, name, size, mtime, "rename", src, pr); return true;
    }
    /** The backup into a folder of the person's choice. The same rule: a taken name with another size belongs to another picture, and nothing on the NAS is overwritten. */
    public boolean backupFile(String dir, String name, long size, long mtime, Source src, Progress pr) throws IOException {
        int d = name.lastIndexOf('.'); if (d <= 0) d = name.length();
        for (int i = 1; i < 1000; i++) {
            String n = i == 1 ? name : name.substring(0, d) + " (" + i + ")" + name.substring(d); long have = sizeOf(dir + "/" + n);
            if (have == size) return false; if (have < 0 && upload(dir, n, size, mtime, false, src, pr)) return true;
        }
        throw new IOException("STORAGE");
    }
    /** -1: there is no such file. */
    private long sizeOf(String path) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>(); p.put("path", "[" + JSONObject.quote(path) + "]"); p.put("additional", "[\"size\"]"); JSONArray l; try { l = call("SYNO.FileStation.List", 2, "getinfo", p).optJSONArray("files"); } catch (ApiError e) { if (e.code == 408) return -1; throw e; }
        JSONObject o = l == null ? null : l.optJSONObject(0), a = o == null ? null : o.optJSONObject("additional"); return a == null || !o.has("isdir") || o.has("code") ? -1 : a.optLong("size", -1);
    }
    private JSONObject photo(String space, String name, long size, long mtime, String duplicate, Source src, Progress pr) throws IOException {
        Map<String, String> p = new LinkedHashMap<String, String>();
        p.put("name", JSONObject.quote(name)); p.put("duplicate", JSONObject.quote(duplicate)); p.put("folder", "[\"PhotoLibrary\"]");
        if (mtime > 0) p.put("mtime", String.valueOf(mtime / 1000));
        return send(space + ".Upload.Item", 1, false, p, name, size, src, pr);
    }
    private JSONObject send(String api, int ver, boolean query, Map<String, String> p, String name, long size, Source src, Progress pr) throws IOException {
        for (int i = 0; ; i++) {
            String at = way(), s = have(at); if (s == null) continue; cgi(api);
            try { return send1(at, s, api, ver, query, p, name, size, src, pr); }
            catch (ApiError e) { if (i > 1 || !expired(e)) throw e; renew(at, s, e.code); }
            catch (IOException e) { if (i > 1 || !left(e, at)) throw e; }
        }
    }
    private JSONObject send1(String at, String s, String api, int ver, boolean query, Map<String, String> fields, String name, long size, Source src, Progress pr) throws IOException { return send1(at, s, api, ver, query, fields, name, size, src, pr, Collections.<String, String>emptyMap()); }
    private JSONObject send1(String at, String s, String api, int ver, boolean query, Map<String, String> fields, String name, long size, Source src, Progress pr, Map<String, String> more) throws IOException {
        String bd = "----Polka" + Long.toHexString(System.nanoTime()) + Long.toHexString(new Random().nextLong());
        String url = "/webapi/" + cgi(api); ver = fit(api, ver);
        Map<String, String> p = new LinkedHashMap<String, String>();
        // File Station wants the call in the address, Photos wants it in the form.
        if (query) url += "?api=" + api + "&version=" + ver + "&method=upload&_sid=" + enc(s);
        else { p.put("api", api); p.put("version", String.valueOf(ver)); p.put("method", "upload"); }
        p.putAll(fields);
        StringBuilder h = new StringBuilder();
        for (Map.Entry<String, String> e : p.entrySet())
            h.append("--").append(bd).append("\r\nContent-Disposition: form-data; name=\"").append(e.getKey()).append("\"\r\n\r\n").append(e.getValue()).append("\r\n");
        String safe = name.replace("\\", "_").replace("/", "_").replace("\"", "%22").replace("\r", "").replace("\n", "");
        h.append("--").append(bd).append("\r\nContent-Disposition: form-data; name=\"file\"; filename=\"").append(safe)
         .append("\"\r\nContent-Type: application/octet-stream\r\n\r\n");
        byte[] head = h.toString().getBytes("UTF-8"), tail = ("\r\n--" + bd + "--\r\n").getBytes("UTF-8");
        HttpURLConnection c = conn(at, url, true);
        InputStream in = null;
        try {
            in = src.open();
            c.setRequestMethod("POST"); c.setDoOutput(true); c.setReadTimeout(300000);
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + bd); for (Map.Entry<String, String> e : more.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
            c.setFixedLengthStreamingMode(head.length + size + tail.length);
            OutputStream o = c.getOutputStream();
            o.write(head);
            byte[] b = new byte[65536]; int n; long d = 0;
            while ((n = in.read(b)) > 0) {
                d += n; if (d > size) throw new SizeError();
                o.write(b, 0, n); pr.at(d);
            }
            if (d != size) throw new SizeError();
            o.write(tail); o.close();
            return parse(c, api);
        } catch (IOException e) { c.disconnect(); throw map(e); }
        finally { if (in != null) try { in.close(); } catch (IOException e) { } }
    }

    /** The file turned out to be a different length than its provider said. */
    public static class SizeError extends IOException { }
}
