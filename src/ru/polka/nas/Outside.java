// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.*;
import javax.net.SocketFactory;
import javax.net.ssl.*;
import org.json.*;

/** How the home looks from the internet: the phone knocks at its own home address through mobile data. It sends nothing but a request for the first page, no name, no password, and goes nowhere except the address that the NAS itself has named. No Android classes. */
final class Outside {
    static int WAIT = 5000;
    /** An address of the internet, in figures: a name could lead anywhere. */
    static boolean open(String ip) {
        if (ip == null || !ip.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false; String[] s = ip.split("\\."); int[] n = new int[4]; for (int i = 0; i < 4; i++) { n[i] = Integer.parseInt(s[i]); if (n[i] > 255) return false; }
        return !(n[0] == 0 || n[0] == 10 || n[0] == 127 || n[0] >= 224 || n[0] == 100 && n[1] >= 64 && n[1] < 128 || n[0] == 169 && n[1] == 254 || n[0] == 172 && n[1] >= 16 && n[1] < 32 || n[0] == 192 && n[1] == 168 || n[0] == 198 && (n[1] == 18 || n[1] == 19));
    }
    static JSONArray look(final SocketFactory net, final String ip, JSONArray ports) throws IOException, JSONException {
        if (!TEST && !open(ip)) throw new IOException("BADIP"); if (ports.length() == 0 || ports.length() > 32) throw new IOException("BADIP"); ExecutorService pool = Executors.newFixedThreadPool(8); List<Future<JSONObject>> all = new ArrayList<Future<JSONObject>>();
        try { for (int i = 0; i < ports.length(); i++) { final int p = ports.getInt(i); if (p < 1 || p > 65535) throw new IOException("BADIP"); all.add(pool.submit(new Callable<JSONObject>() { public JSONObject call() throws Exception { return knock(net, ip, p); } })); }
            JSONArray out = new JSONArray(); for (Future<JSONObject> f : all) try { out.put(f.get()); } catch (ExecutionException e) { throw new IOException("net", e.getCause()); } catch (InterruptedException e) { throw new InterruptedIOException("stopped"); } return out;
        } finally { pool.shutdownNow(); }
    }
    static boolean TEST;
    private static JSONObject knock(SocketFactory net, String ip, int port) throws JSONException {
        JSONObject r = new JSONObject().put("p", port).put("open", false).put("dsm", false); Socket s = null; String page = null;
        try { s = net.createSocket(); s.connect(new InetSocketAddress(ip, port), WAIT); r.put("open", true); page = page(s, ip); } catch (IOException e) { } catch (RuntimeException e) { } finally { shut(s); } if (!r.getBoolean("open")) return r;
        if (kind(page).length() == 0) { String plain = page; s = null; try { s = net.createSocket(); s.connect(new InetSocketAddress(ip, port), WAIT); s.setSoTimeout(WAIT); SSLSocket t = (SSLSocket) blind().createSocket(s, ip, port, true); s = t; t.startHandshake(); page = page(t, ip); if (page.length() == 0) page = plain; } catch (IOException e) { } catch (RuntimeException e) { } catch (java.security.GeneralSecurityException e) { } finally { shut(s); } }
        String k = kind(page); return r.put("dsm", k.equals("dsm")).put("kind", k).put("title", title(page));
    }
    /** dsm: the sign-in of DSM; web: the web server of the NAS with a site or a page of its own, which is another matter; empty: somebody else. */
    static String kind(String page) { if (page == null) return ""; String t = title(page); if (page.contains("Web Station") || page.contains("web_images/")) return "web"; if (page.contains("webman/") || page.contains("SYNO.") || t.matches(".*(DiskStation|Synology NAS).*")) return "dsm"; return page.contains("Synology") ? "web" : ""; }
    /** What the page calls itself: short plain words of a stranger. */
    static String title(String page) {
        if (page == null) return ""; java.util.regex.Matcher m = java.util.regex.Pattern.compile("<title[^>]{0,200}>([^<]{1,300})<", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(page); if (!m.find()) return "";
        String t; try { t = new String(m.group(1).getBytes("ISO-8859-1"), "UTF-8"); } catch (UnsupportedEncodingException e) { return ""; } t = t.replace("&nbsp;", " ").replace("&amp;", "&").replaceAll("[^\\p{L}\\p{N} .,:!&()_-]", " ").replaceAll("\\s+", " ").trim(); return t.length() > 48 ? t.substring(0, 47).trim() + "\u2026" : t;
    }
    private static String page(Socket s, String ip) throws IOException {
        s.setSoTimeout(WAIT); s.getOutputStream().write(("GET / HTTP/1.1\r\nHost: " + ip + "\r\nConnection: close\r\n\r\n").getBytes("US-ASCII")); s.getOutputStream().flush(); byte[] b = new byte[48 << 10]; int n = 0; long end = System.nanoTime() + WAIT * 1000000L; InputStream in = s.getInputStream();
        try { for (int k; n < b.length && System.nanoTime() < end && (k = in.read(b, n, b.length - n)) > 0; ) n += k; } catch (SocketTimeoutException e) { } return new String(b, 0, n, "ISO-8859-1");
    }
    private static void shut(Socket s) { if (s != null) try { s.close(); } catch (IOException e) { } }
    /** Any certificate will do here: nothing secret is sent and nothing that comes is trusted, the only question is who answers. Not for use anywhere else. */
    private static SSLSocketFactory blind() throws java.security.GeneralSecurityException { SSLContext c = SSLContext.getInstance("TLS"); c.init(null, new TrustManager[] { new X509TrustManager() { public void checkClientTrusted(X509Certificate[] a, String b) { } public void checkServerTrusted(X509Certificate[] a, String b) { } public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; } } }, null); return c.getSocketFactory(); }
}
