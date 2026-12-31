// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.Context;
import android.net.*;
import java.io.IOException;
import java.net.*;
import java.util.*;
import org.json.*;

/** Wakes a NAS. With a VPN on, a plain broadcast goes into the tunnel and is lost, so the word is also said straight into Wi-Fi and the cable. */
final class Wol {
    static List<String> list(JSONArray a) { List<String> l = new ArrayList<String>(); for (int i = 0; a != null && i < a.length(); i++) l.add(a.optString(i)); return l; }
    static JSONObject send(Context c, List<String> macs) throws IOException, JSONException {
        boolean vpn = false; int ok = 0; IOException bad = null; ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network n : m.getAllNetworks()) {
            NetworkCapabilities k = m.getNetworkCapabilities(n); LinkProperties p = m.getLinkProperties(n); if (k == null || p == null) continue; if (k.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) { vpn = true; continue; }
            if (!k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !k.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue;
            Set<InetAddress> to = new LinkedHashSet<InetAddress>(); to.add(InetAddress.getByName("255.255.255.255")); for (LinkAddress a : p.getLinkAddresses()) if (a.getAddress() instanceof Inet4Address) to.add(Lan.all((Inet4Address) a.getAddress(), a.getPrefixLength()));
            DatagramSocket s = new DatagramSocket(); try { n.bindSocket(s); Lan.send(s, macs, to); ok++; } catch (IOException e) { bad = e; } finally { s.close(); } // a strict VPN does not let anything past it
        }
        try { Lan.wake(macs); } catch (IOException e) { if (ok == 0) throw bad != null ? bad : e; }
        return new JSONObject().put("home", !Lan.own().isEmpty()).put("vpn", vpn).put("past", ok > 0);
    }
}
