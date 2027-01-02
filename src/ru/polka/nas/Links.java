// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.Context;
import android.net.*;

/** What the phone is connected by. A VPN hides it: for Android it stays one and the same network while Wi-Fi under it gives way to mobile data, and many of them call themselves metered whatever they run over. So under a VPN the networks below are looked at. */
final class Links {
    private static ConnectivityManager cm(Context c) { return (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE); }
    private static boolean fast(NetworkCapabilities c) { return c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET); }
    /** The network that carries the VPN: Wi-Fi or a cable if there is one, or else mobile data. Null if there is none. */
    @SuppressWarnings("deprecation") private static Network under(ConnectivityManager cm) { Network cell = null; for (Network n : cm.getAllNetworks()) { NetworkCapabilities c = cm.getNetworkCapabilities(n); if (c == null || c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) || !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue; if (fast(c)) return n; cell = n; } return cell; }
    private static boolean vpn(NetworkCapabilities c) { return c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN); }
    /** Changes whenever the way out of the phone changes. */
    static String mark(Context x) { try { ConnectivityManager cm = cm(x); Network n = cm.getActiveNetwork(); if (n == null) return "null"; return vpn(cm.getNetworkCapabilities(n)) ? n + "/" + under(cm) : n.toString(); } catch (RuntimeException e) { return "?"; } }
    static boolean metered(Context x) { try { ConnectivityManager cm = cm(x); Network n = cm.getActiveNetwork(); if (n == null || !vpn(cm.getNetworkCapabilities(n))) return cm.isActiveNetworkMetered(); Network u = under(cm); NetworkCapabilities c = u == null ? null : cm.getNetworkCapabilities(u); return c == null ? cm.isActiveNetworkMetered() : !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED); } catch (RuntimeException e) { return true; } }
    /** Mobile data and nothing else: no home to look for there. A VPN may lead home from anywhere. */
    static boolean mobile(Context x) { try { ConnectivityManager cm = cm(x); NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork()); return c == null || !fast(c) && !vpn(c); } catch (RuntimeException e) { return false; } }
    /** What the page can say when a NAS keeps silent. */
    static String only(Context x) { try { return cm(x).getActiveNetwork() == null ? "none" : mobile(x) ? "cell" : ""; } catch (RuntimeException e) { return ""; } }
    /** Mobile data itself, even while the phone is on Wi-Fi or a VPN is on. Waits for it at most ms; the caller lets it go. */
    static Network cell(Context x, final ConnectivityManager.NetworkCallback[] hold, int ms) throws java.io.IOException {
        final Network[] got = new Network[1]; final java.util.concurrent.CountDownLatch up = new java.util.concurrent.CountDownLatch(1); ConnectivityManager cm = cm(x);
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() { @Override public void onAvailable(Network n) { got[0] = n; up.countDown(); } };
        try { cm.requestNetwork(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb); hold[0] = cb; up.await(ms, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (RuntimeException e) { throw new java.io.IOException("NOCELL"); } catch (InterruptedException e) { throw new java.io.InterruptedIOException("stopped"); }
        if (got[0] == null) throw new java.io.IOException("NOCELL"); return got[0];
    }
    static void drop(Context x, ConnectivityManager.NetworkCallback cb) { if (cb != null) try { cm(x).unregisterNetworkCallback(cb); } catch (RuntimeException e) { } }
    /** For the report. */
    static String say(Context x) { try { ConnectivityManager cm = cm(x); NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork()); if (c == null) return "\u043d\u0435\u0442"; boolean v = vpn(c); Network u = v ? under(cm) : null; NetworkCapabilities b = v ? u == null ? null : cm.getNetworkCapabilities(u) : c; return (b == null ? "?" : fast(b) ? "Wi-Fi" : "\u043c\u043e\u0431\u0438\u043b\u044c\u043d\u0430\u044f") + (v ? ", VPN" : "") + (metered(x) ? ", \u043b\u0438\u043c\u0438\u0442\u043d\u0430\u044f" : ""); } catch (RuntimeException e) { return "?"; } }
}
