// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.util.*;

/** A file on the NAS as something that can be read at any place. Reads ahead in one request while the reader goes forward and remembers the last pieces, so the jumps of a film's header and index cost little. */
final class Feed implements Closeable {
    /** Opens the file from a byte; tells its whole size. */
    interface Door { Piece open(long from) throws IOException; }
    static final class Piece { final InputStream in; final long size; final Closeable end; Piece(InputStream in, long size, Closeable end) { this.in = in; this.size = size; this.end = end; } }
    static final int BLOCK = 256 * 1024, KEEP = 64, AHEAD = 24; private final int ahead;
    private final Door door; private final LinkedHashMap<Long, byte[]> have = new LinkedHashMap<Long, byte[]>(16, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<Long, byte[]> e) { return size() > KEEP; } };
    private long size = -1, need = 0, turn = 0; private boolean closed; private IOException bad; private Piece piece; int opened;
    Feed(Door d) { this(d, AHEAD); }
    /** ahead: how many pieces are fetched before they are asked for. */
    Feed(Door d, int ahead) { door = d; this.ahead = ahead; Thread t = new Thread("feed") { public void run() { load(); } }; t.setDaemon(true); t.start(); }

    synchronized long size() throws IOException { while (size < 0) { if (closed) throw new IOException("closed"); if (bad != null) throw bad; nap(); } return size; }
    private void nap() throws IOException { try { wait(); } catch (InterruptedException e) { throw new InterruptedIOException(); } }
    int read(long at, byte[] to, int off, int len) throws IOException {
        long all = size(); if (len == 0) return 0; if (at < 0 || at >= all) return -1; len = (int) Math.min(len, all - at); int done = 0;
        while (done < len) { long n = (at + done) / BLOCK; int from = (int) ((at + done) % BLOCK); byte[] b = block(n); int k = Math.min(len - done, b.length - from); if (k <= 0) break; System.arraycopy(b, from, to, off + done, k); done += k; }
        return done;
    }
    /** What is at hand already, without asking for it: 0 if not all of it is, -1 after the end. */
    synchronized int held(long at, byte[] to, int off, int len) { if (size < 0 || closed) return 0; if (at < 0 || at >= size) return -1; len = (int) Math.min(len, size - at); for (long n = at / BLOCK; n <= (at + len - 1) / BLOCK; n++) if (!have.containsKey(n)) return 0; for (int done = 0; done < len; ) { byte[] b = have.get((at + done) / BLOCK); int from = (int) ((at + done) % BLOCK), k = Math.min(len - done, b.length - from); System.arraycopy(b, from, to, off + done, k); done += k; } return len; }
    synchronized long known() { return size; }
    private synchronized byte[] block(long n) throws IOException {
        if (need != n) { need = n; turn++; bad = null; notifyAll(); }
        for (;;) { if (closed) throw new IOException("closed"); byte[] b = have.get(n); if (b != null) return b; if (bad != null) { IOException e = bad; bad = null; notifyAll(); throw e; } nap(); }
    }
    /** The next piece worth having, or -1 when there is enough. */
    private long next() { if (size < 0) return 0; if (size == 0) return -1; long last = (size - 1) / BLOCK; for (long n = need; n <= last && n < need + ahead; n++) if (!have.containsKey(n)) return n; return -1; }
    private void load() {
        long pos = -1; int tries = 0;
        for (;;) {
            long n; synchronized (this) { while (!closed && (bad != null || (n = next()) < 0)) try { wait(); } catch (InterruptedException e) { closed = true; } if (closed) { shut(); return; } n = next(); }
            try {
                if (piece == null || pos != n * BLOCK) { shut(); Piece p = door.open(n * BLOCK); opened++; synchronized (this) { piece = p; if (size < 0) size = p.size; notifyAll(); if (closed) continue; } pos = n * BLOCK; if (size == 0) continue; }
                byte[] b = new byte[(int) Math.min(BLOCK, size - pos)]; int at = 0, k; long mine; synchronized (this) { mine = turn; }
                while (at < b.length && (k = piece.in.read(b, at, b.length - at)) > 0) { at += k; synchronized (this) { if (closed || turn != mine && far(n)) break; } }
                if (at < b.length) { synchronized (this) { if (closed || turn != mine && far(n)) { pos = -1; continue; } } throw new EOFException(); }
                pos += at; tries = 0; synchronized (this) { have.put(n, b); notifyAll(); }
            } catch (IOException e) { shut(); pos = -1; if (++tries < 4 && !(e instanceof FileNotFoundException)) { synchronized (this) { if (!closed) try { wait(tries * 500L); } catch (InterruptedException x) { } } continue; } tries = 0; synchronized (this) { bad = e; notifyAll(); } }
        }
    }
    /** The reader has jumped away from what is being loaded. */
    private boolean far(long n) { return n < need || n >= need + ahead; }
    private void shut() { Piece p; synchronized (this) { p = piece; piece = null; } if (p != null) try { p.end.close(); } catch (IOException e) { } }
    /** Comes from the main thread: the connection is dropped elsewhere. */
    @Override public void close() { synchronized (this) { if (closed) return; closed = true; have.clear(); notifyAll(); } new Thread() { public void run() { shut(); } }.start(); }
}
