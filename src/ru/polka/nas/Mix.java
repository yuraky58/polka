// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;

/** The order of a queue: mixed or as it was. What plays now goes on playing in both. No Android classes here. */
final class Mix {
    /** Mixes the queue with the current one first; the order before it is kept in plain. Returns the new place of the current one. */
    static <T> int on(List<T> list, int at, List<T> plain, Random r) { plain.clear(); plain.addAll(list); if (list.size() < 2 || at < 0 || at >= list.size()) return at; T now = list.remove(at); Collections.shuffle(list, r); list.add(0, now); return 0; }
    /** Puts the order back. */
    static <T> int off(List<T> list, int at, List<T> plain) { if (plain.size() != list.size() || at < 0 || at >= list.size()) return at; T now = list.get(at); list.clear(); list.addAll(plain); plain.clear(); for (int i = 0; i < list.size(); i++) if (list.get(i) == now) return i; return 0; }
    /** The picture of an album that lies beside the tracks: by its name, or the only one there is. */
    static String cover(List<String> names) { String one = null, best = null; int n = 0, rank = 99; String[] k = { "cover", "folder", "front", "album", "обложка" }; for (String s : names) { String l = s.toLowerCase(Locale.ROOT); if (!l.matches(".*\\.(jpe?g|png|webp)")) continue; n++; one = s; for (int i = 0; i < k.length; i++) if (i < rank && l.startsWith(k[i])) { rank = i; best = s; } } return best != null ? best : n == 1 ? one : null; }
}
