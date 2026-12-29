// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.IOException;
import java.net.*;

/** Over plain http a password or a key goes only where the NAS itself has just answered: in a foreign network somebody else may have its home address. */
final class Near {
    private volatile long sure; private volatile int net;
    /** s: the NAS, at: where the secret is about to go, who: the prefix of the error. */
    void check(Syno s, String at, String who) throws IOException {
        if (s == null || !at.regionMatches(true, 0, "http://", 0, 7) || net == s.nets && System.currentTimeMillis() - sure < 30000 && sure > 0) return; int now = s.nets;
        String me = new URL(at).getHost(), home = s.homeAt(), hh = home == null ? null : new URL(home).getHost();
        if (home != null && (me.equalsIgnoreCase(hh) || inside(me))) { try { s.checkHome(); } catch (IOException e) { throw new IOException(who + " away"); } if (!s.atHome()) throw new IOException(who + " away"); }
        else if (s.base.startsWith("https:") && me.equalsIgnoreCase(new URL(s.base).getHost())) { try { s.hello(); } catch (IOException e) { throw new IOException(who + " away"); } }
        else if (inside(me) && inside(new URL(s.base).getHost())) { try { s.hello(); } catch (IOException e) { throw new IOException(who + " away"); } } // another machine of the same network
        else if (inside(me)) throw new IOException(who + " nohome"); // the same address may be anybody's in another network, and nothing tells which one this is
        else return; // a public address: the person was warned when adding it
        net = now; sure = System.currentTimeMillis();
    }
    /** An address or a name that means something only in a private network, where anybody may have it. Nothing is looked up. */
    static boolean inside(String h) { h = h.toLowerCase(java.util.Locale.ROOT); return h.startsWith("[") ? h.matches("\\[(f[cd]|fe[89ab]|::1).*") : h.indexOf('.') < 0 || h.matches(".*\\.(local|lan|home|internal|localdomain|home\\.arpa)\\.?") || h.matches("(10|127)(\\.\\d{1,3}){3}|192\\.168(\\.\\d{1,3}){2}|172\\.(1[6-9]|2\\d|3[01])(\\.\\d{1,3}){2}|169\\.254(\\.\\d{1,3}){2}"); }
}
