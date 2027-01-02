// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;

/** Turns exceptions into short codes; the wording for the user lives in the UI (app.js). */
final class Errors {
    static String of(Throwable e) {
        if (e instanceof Syno.ApiError) return ("SYNO.API.Auth".equals(((Syno.ApiError) e).api) ? "auth:" : "dsm:") + ((Syno.ApiError) e).code;
        if (e instanceof Syno.CertError) return "cert:" + ((Syno.CertError) e).fp;
        if (e instanceof UnknownHostException) return "host";
        if (e instanceof SocketTimeoutException) return "timeout";
        if (e instanceof ConnectException || e instanceof NoRouteToHostException) return "refused";
        if (e instanceof FileNotFoundException) return "gone";
        String m = String.valueOf(e.getMessage());
        // A connection that was cut looks like a TLS fault on Android; it is worth another try, unlike a real one.
        if (e instanceof javax.net.ssl.SSLException) return m.toLowerCase(java.util.Locale.ROOT).matches("(?s).*(connection (closed|reset|abort)|closed by|i/o error|broken pipe|software caused|socket (is )?closed|remote host terminated|peer shut down).*") ? "net" : "tls";
        if (m.startsWith("OTHERCERT ")) return "othercert:" + m.substring(10);
        if (m.startsWith("INSIDE ")) return "inside:" + m.substring(7).trim();
        if (m.startsWith("CAM ")) return "cam:" + m.substring(4).trim();
        if (m.startsWith("QB ")) return "qb:" + m.substring(3);
        if (m.startsWith("ARR ")) return "arr:" + m.substring(4); if (m.startsWith("IM ")) return "im:" + m.substring(3);
        if (m.startsWith("QUICK ")) return "quick:" + m.substring(6);
        if (m.matches("HTTP 50[0234]")) return "busy";
        if (m.startsWith("SSHALG ")) return "sshalg:" + m.substring(7); if (m.equals("SSHDROP")) return "sshdrop"; if (m.startsWith("SSHBAD ")) return "sshbad:" + m.substring(7);
        if (m.startsWith("ANYKEY ")) return "anykey:" + m.substring(7); if (m.startsWith("ANYCHANGED ")) return "anychanged:" + m.substring(11); if (m.equals("ANYSFTP")) return "anysftp"; if (m.startsWith("PVE ")) return "pve:" + m.substring(4); // ANY
        if (m.startsWith("REDIRECT")) return "redirect:" + m.substring(8).trim();
        if (m.equals("NOT_DSM") || m.startsWith("HTTP ")) return "notdsm";
        if (m.equals("lock") || m.equals("nolock")) return m;
        if (m.matches("MAIN(DUP|OTHER|BLIND)")) return m.toLowerCase(java.util.Locale.ROOT); if (m.equals("NOARC")) return "noarc"; if (m.equals("NOLIST")) return "nolist"; if (m.equals("NOCELL")) return "nocell"; if (m.equals("BADLIST")) return "badlist"; if (m.equals("BADIP")) return "badip"; if (m.equals("NORR")) return "norr"; if (m.startsWith("RR say ")) return "rr:say " + m.substring(7); if (m.matches("RR (busy|odd|differs)")) return "rr:" + m.substring(3); if (m.equals("ARCFILE") || m.equals("ARCFORM")) return "arcfile"; if (m.equals("GITHUB")) return "github"; if (m.equals("BADNEWS")) return "badnews"; if (m.startsWith("TV ")) return "tv:" + m.substring(3); if (m.startsWith("MANY ")) return "many:" + m.substring(5); if (m.equals("NOTV")) return "notv"; if (m.equals("TVAWAY")) return "tvaway"; if (m.equals("CAST")) return "cast"; if (m.equals("CASTFILE")) return "castfile"; if (m.equals("BIG")) return "big"; if (m.equals("PAIRED")) return "paired"; if (m.equals("NOT_IMAGE")) return "notimage"; if (m.equals("FOLDER")) return "folder";
        if (m.equals("LAN")) return "lan"; if (m.equals("PLAIN")) return "plain"; if (m.equals("PERMISSION")) return "permission"; if (m.equals("BIGTEXT")) return "bigtext"; if (m.equals("BINARY") || m.equals("MIXED") || m.equals("CHARS") || m.equals("CLASH")) return m.toLowerCase(java.util.Locale.ROOT); if (m.equals("BIGKEY")) return "bigkey";
        if (m.equals("STORAGE") || m.contains("ENOSPC")) return "storage";
        if (e instanceof IOException) return "net";
        return "other:" + e.getClass().getSimpleName();
    }
}
