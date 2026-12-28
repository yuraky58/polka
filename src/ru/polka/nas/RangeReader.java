// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.net.HttpURLConnection;
import java.util.Map;

/** Random access to a file on the NAS: goes on reading one connection while the reader moves forward, opens a new one when it jumps. */
final class RangeReader {
    private final Syno api; private final Map<String, String> params; private final long size;
    private HttpURLConnection c; private InputStream in; private long at;
    int opened;
    RangeReader(Syno api, String path, long size) { this.api = api; this.params = Syno.fileParams(path); this.size = size; }
    synchronized int read(long pos, byte[] b, int len) throws IOException {
        if (pos >= size) return 0;
        len = (int) Math.min(len, size - pos);
        for (int tries = 0; ; tries++) try {
            if (in == null || pos < at || pos - at > 262144) open(pos);
            skip(pos - at);
            int n = 0; while (n < len) { int k = in.read(b, n, len - n); if (k < 0) throw new EOFException(); n += k; at += k; }
            return n;
        } catch (Syno.ApiError e) { throw e; } catch (IOException e) { close(); if (tries > 1) throw e; }
    }
    private void open(long pos) throws IOException {
        close(); opened++;
        c = api.open("SYNO.FileStation.Download", 2, "download", params, "bytes=" + pos + "-");
        in = c.getInputStream(); at = c.getResponseCode() == 206 ? pos : 0; // an old NAS may answer with the whole file
    }
    private void skip(long n) throws IOException { byte[] b = new byte[16384]; while (n > 0) { int k = in.read(b, 0, (int) Math.min(b.length, n)); if (k < 0) throw new EOFException(); n -= k; at += k; } }
    synchronized void close() { if (c != null) c.disconnect(); c = null; in = null; at = 0; }
}
