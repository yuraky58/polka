// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.*;
import java.util.concurrent.Semaphore;

/** Map squares from OpenStreetMap, only when the person has turned them on. Kept on the phone, as their rules ask. */
final class Tiles {
    static String BASE = "https://tile.openstreetmap.org/"; private static final Semaphore gate = new Semaphore(4);
    static File get(File dir, int z, int x, int y) throws IOException {
        if (z < 0 || z > 19 || x < 0 || y < 0 || x >= 1 << z || y >= 1 << z) throw new FileNotFoundException();
        File f = new File(dir, z + "_" + x + "_" + y); if (f.length() > 0) return f; dir.mkdirs(); gate.acquireUninterruptibly();
        try {
            if (f.length() > 0) return f; HttpURLConnection c = (HttpURLConnection) new URL(BASE + z + "/" + x + "/" + y + ".png").openConnection();
            try { c.setConnectTimeout(8000); c.setReadTimeout(15000); c.setRequestProperty("User-Agent", "Polka/5.0 (ru.polka.nas; personal NAS client)"); if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode()); Thumbs.write(f, c.getInputStream()); return f; } finally { c.disconnect(); }
        } finally { gate.release(); }
    }
}
