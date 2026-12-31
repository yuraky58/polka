// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Home network helpers: find a NAS by its ports and wake it up. */
final class Lan {
    static List<Inet4Address> own() throws SocketException {
        List<Inet4Address> l = new ArrayList<Inet4Address>();
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!n.isUp() || n.isLoopback() || n.isPointToPoint() || !home(n.getName())) continue;
            for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress()) l.add((Inet4Address) a);
        }
        return l;
    }
    /** Wi-Fi, cable and the phone's own access point. Mobile operators give private addresses too, their network is not ours to look through. */
    static boolean home(String n) { return n.matches("(s?wlan|eth|ap|softap|usb|rndis|en).*"); }
    /** Looks through the /24 networks this phone is in. */
    static List<String> scan() throws Exception {
        Set<String> hosts = new LinkedHashSet<String>();
        for (Inet4Address a : own()) { byte[] b = a.getAddress(); for (int i = 1; i < 255; i++) hosts.add((b[0] & 255) + "." + (b[1] & 255) + "." + (b[2] & 255) + "." + i); }
        return probe(hosts, 5000, 5001);
    }
    static List<String> probe(Collection<String> hosts, final int http, final int https) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(64);
        try {
            List<Future<String>> f = new ArrayList<Future<String>>();
            for (final String h : hosts) f.add(ex.submit(new Callable<String>() { public String call() {
                if (open(h, https)) return "https://" + h + ":" + https;
                return open(h, http) && dsm(h, http) ? "http://" + h + ":" + http : null;
            } }));
            List<String> r = new ArrayList<String>();
            for (Future<String> x : f) if (x.get() != null) r.add(x.get());
            return r;
        } finally { ex.shutdownNow(); }
    }
    /** Does anything answer there? Nothing is sent. */
    static boolean alive(String url) { try { URL u = new URL(url); String h = u.getHost(); return open(h.startsWith("[") ? h.substring(1, h.length() - 1) : h, u.getPort() > 0 ? u.getPort() : u.getDefaultPort(), 4000); } catch (IOException e) { return false; } }
    private static boolean open(String h, int port) { return open(h, port, 700); }
    private static boolean open(String h, int port, int ms) {
        Socket s = new Socket();
        try { s.connect(new InetSocketAddress(h, port), ms); return true; } catch (IOException e) { return false; }
        finally { try { s.close(); } catch (IOException e) { } }
    }
    private static boolean dsm(String h, int port) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("http://" + h + ":" + port + "/webapi/query.cgi?api=SYNO.API.Info&version=1&method=query&query=SYNO.API.Auth").openConnection();
            c.setInstanceFollowRedirects(false); c.setConnectTimeout(1500); c.setReadTimeout(2500);
            int r = c.getResponseCode(); if (r / 100 == 3) return true; // DSM set to redirect to https
            byte[] b = new byte[2048]; int n = c.getInputStream().read(b); c.disconnect();
            return n > 0 && new String(b, 0, n, "UTF-8").contains("SYNO.API.Auth");
        } catch (IOException e) { return false; }
    }
    static byte[] magic(String mac) {
        String[] p = mac.trim().split("[:-]"); if (p.length != 6) throw new IllegalArgumentException("mac");
        byte[] b = new byte[102]; Arrays.fill(b, 0, 6, (byte) 255);
        for (int i = 6; i < 102; i++) b[i] = (byte) Integer.parseInt(p[(i - 6) % 6], 16);
        return b;
    }
    static void wake(List<String> macs) throws IOException {
        Set<InetAddress> to = new LinkedHashSet<InetAddress>(); to.add(InetAddress.getByName("255.255.255.255"));
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast());
        DatagramSocket s = new DatagramSocket(); try { send(s, macs, to); } finally { s.close(); }
    }
    /** Every card of the NAS is called: which of them has the cable is not known while it sleeps. Three times, on both usual ports; one word that got out is enough. */
    static void send(DatagramSocket s, List<String> macs, Collection<InetAddress> to) throws IOException {
        IOException last = null; int sent = 0; s.setBroadcast(true);
        for (int i = 0; i < 3; i++) for (String m : macs) { byte[] b = magic(m); for (InetAddress a : to) for (int port : new int[] { 9, 7 }) try { s.send(new DatagramPacket(b, b.length, a, port)); sent++; } catch (IOException e) { last = e; } }
        if (sent == 0 && last != null) throw last;
    }
    /** The address that everybody in this network listens to. */
    static InetAddress all(Inet4Address a, int prefix) throws UnknownHostException { byte[] b = a.getAddress(); for (int i = prefix; i < 32; i++) b[i / 8] |= 1 << (7 - i % 8); return InetAddress.getByAddress(b); }
}
