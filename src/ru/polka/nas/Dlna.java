// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** Finds TVs in the home network and tells them what to show (UPnP AVTransport). Pure Java. */
final class Dlna {
    static final class Tv { String name, control, host; }
    static List<Tv> find(int ms, SocketAddress to) throws IOException {
        Map<String, Tv> found = new LinkedHashMap<String, Tv>(); Set<String> asked = new HashSet<String>(); DatagramSocket s = new DatagramSocket();
        try {
            byte[] q = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n").getBytes("US-ASCII"); if (to == null) to = new InetSocketAddress("239.255.255.250", 1900);
            long end = System.currentTimeMillis() + ms; int sent = 0; byte[] b = new byte[4096];
            while (System.currentTimeMillis() < end) { if (sent < 3) { s.send(new DatagramPacket(q, q.length, to)); sent++; } s.setSoTimeout(Math.max(1, Math.min(700, (int) (end - System.currentTimeMillis())))); DatagramPacket p = new DatagramPacket(b, b.length); try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
                Matcher m = Pattern.compile("(?im)^location:\\s*(http://\\S+)").matcher(new String(b, 0, p.getLength(), "ISO-8859-1")); if (!m.find()) continue; URL u; try { u = new URL(m.group(1)); } catch (MalformedURLException e) { continue; }
                if (!u.getHost().equals(p.getAddress().getHostAddress()) || !asked.add(u.toString())) continue; // a description from some other machine is not this TV
                try { Tv t = describe(u); if (t != null) found.put(t.control, t); } catch (IOException e) { } }
        } finally { s.close(); }
        return new ArrayList<Tv>(found.values());
    }
    static Tv describe(URL u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) u.openConnection(); c.setConnectTimeout(2500); c.setReadTimeout(4000); c.setInstanceFollowRedirects(false); String x; try { if (c.getResponseCode() != 200) return null; x = text(c.getInputStream(), 300000); } finally { c.disconnect(); }
        Matcher m = Pattern.compile("<service>(.*?)</service>", Pattern.DOTALL).matcher(x); while (m.find()) if (m.group(1).contains(":service:AVTransport:")) { String p = tag(m.group(1), "controlURL"), base = tag(x, "URLBase"); if (p == null) return null; Tv t = new Tv(); URL z = new URL(base != null && base.startsWith("http") ? new URL(base) : u, p); if (!z.getProtocol().equals("http") || !z.getHost().equals(u.getHost())) return null; t.control = z.toString(); t.host = u.getHost(); String n = tag(x, "friendlyName"); t.name = n == null || n.length() == 0 ? u.getHost() : n; return t; }
        return null;
    }
    static void show(String control, String url, String title, String mime) throws IOException {
        String cls = mime.startsWith("video") ? "videoItem" : mime.startsWith("audio") ? "audioItem.musicTrack" : "imageItem.photo";
        String meta = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\"><item id=\"1\" parentID=\"0\" restricted=\"1\"><dc:title>" + esc(title) + "</dc:title><upnp:class>object.item." + cls + "</upnp:class><res protocolInfo=\"http-get:*:" + mime + ":" + Stream.dlna(mime) + "\">" + esc(url) + "</res></item></DIDL-Lite>";
        soap(control, "SetAVTransportURI", "<CurrentURI>" + esc(url) + "</CurrentURI><CurrentURIMetaData>" + esc(meta) + "</CurrentURIMetaData>");
        try { soap(control, "Play", "<Speed>1</Speed>"); } catch (IOException e) { if (!String.valueOf(e.getMessage()).startsWith("TV 70")) throw e; try { Thread.sleep(700); } catch (InterruptedException i) { throw new Syno.Halt(); } soap(control, "Play", "<Speed>1</Speed>"); } // 701, 705: still loading the address
    }
    static void stop(String control) throws IOException { soap(control, "Stop", ""); }
    static void pause(String control, boolean on) throws IOException { if (on) soap(control, "Pause", ""); else soap(control, "Play", "<Speed>1</Speed>"); }
    private static void soap(String control, String action, String args) throws IOException {
        byte[] b = ("<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\"><InstanceID>0</InstanceID>" + args + "</u:" + action + "></s:Body></s:Envelope>").getBytes("UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(control).openConnection(); c.setConnectTimeout(4000); c.setReadTimeout(20000); c.setRequestMethod("POST"); c.setDoOutput(true); c.setInstanceFollowRedirects(false); c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\""); c.setRequestProperty("SOAPAction", "\"urn:schemas-upnp-org:service:AVTransport:1#" + action + "\""); c.setFixedLengthStreamingMode(b.length);
        try { OutputStream o = c.getOutputStream(); o.write(b); o.close(); int r = c.getResponseCode(); if (r == 200) return; InputStream i = c.getErrorStream(); String e = i == null ? null : tag(text(i, 20000), "errorCode"); throw new IOException("TV " + (e == null ? "" + r : e)); } finally { c.disconnect(); }
    }
    static String tag(String x, String n) { Matcher m = Pattern.compile("<(?:\\w+:)?" + n + "(?:\\s[^>]*)?>(.*?)</", Pattern.DOTALL).matcher(x); return m.find() ? m.group(1).trim().replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&") : null; }
    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
    private static String text(InputStream i, int max) throws IOException { try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = i.read(b)) > 0 && o.size() < max) o.write(b, 0, n); return new String(o.toByteArray(), "UTF-8"); } finally { i.close(); } }
    /** The address of this phone as the TV sees it. */
    static InetAddress mine(String host) throws IOException {
        InetAddress to = InetAddress.getByName(host); byte[] h = to.getAddress(); // with a VPN on, the way out is not the home network, so first a network that the TV itself is in
        try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && !n.isPointToPoint()) for (InterfaceAddress a : n.getInterfaceAddresses()) { byte[] m = a.getAddress().getAddress(); int p = a.getNetworkPrefixLength(); if (m.length != h.length || p < 8 || p > 30) continue; boolean same = true; for (int i = 0; i < p; i++) same &= ((m[i / 8] ^ h[i / 8]) >> 7 - i % 8 & 1) == 0; if (same && !a.getAddress().isLoopbackAddress()) return a.getAddress(); } } catch (SocketException e) { } catch (NullPointerException e) { }
        DatagramSocket s = new DatagramSocket(); try { s.connect(InetAddress.getByName(host), 1900); return s.getLocalAddress(); } finally { s.close(); }
    }
}
