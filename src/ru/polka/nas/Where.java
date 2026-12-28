// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Looks where DSM lives before any password is sent: on its own port, or behind a proxy such as Caddy, nginx or Traefik on 443. */
final class Where {
    /** ok: DSM with a good certificate; self: DSM, but Android does not know the certificate; otherwise why not. */
    static String look(String url) {
        try { new Syno(url, "", "", null, null).hello(); return "ok"; }
        catch (Syno.CertError e) { try { new Syno(url, "", "", null, e.fp).hello(); return "self"; } catch (IOException x) { return why(x); } }
        catch (IOException e) { return why(e); }
    }
    private static String why(IOException e) { String m = String.valueOf(e.getMessage()); return m.matches("HTTP \\d+") && !m.matches("HTTP 50[0234]") ? "notdsm:" + m.substring(5) : Errors.of(e); }
    /** A name without a port. DSM's own port wins, a certificate that is known wins over one that is not. */
    static JSONObject find(final String host, int... ports) throws JSONException {
        ExecutorService ex = Executors.newFixedThreadPool(ports.length); JSONObject seen = new JSONObject(), out = new JSONObject().put("seen", seen);
        try {
            List<Future<String>> f = new ArrayList<Future<String>>();
            for (final int p : ports) f.add(ex.submit(new Callable<String>() { public String call() { return look("https://" + host + ":" + p); } }));
            String[] r = new String[ports.length]; for (int i = 0; i < r.length; i++) { try { r[i] = f.get(i).get(); } catch (Exception e) { r[i] = "net"; } seen.put(String.valueOf(ports[i]), r[i]); }
            for (String want : new String[] { "ok", "self" }) for (int i = 0; i < r.length; i++) if (r[i].equals(want)) return out.put("url", "https://" + host + ":" + ports[i]).put("st", want);
            return out;
        } finally { ex.shutdownNow(); }
    }
}
