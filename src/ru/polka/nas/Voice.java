// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.media.AudioTrack;
import android.os.SystemClock;
import java.io.IOException;
import java.util.ArrayDeque;

/** Plays the sound of a recording beside the player of the phone, when that one leaves it out. One thread reads seconds ahead, another plays and follows the clock of the film: a small drift is made up quietly, only a real jump starts anew. */
final class Voice {
    private static final int STEP = 100, STOCK = 4000, FIRST = 600; // ms: one piece, how much is kept ready, how much is enough to begin
    /** How the last one went, for the report. */
    static volatile String last = "";
    private volatile boolean over, on, mute, moves; private volatile long at, when, stir; private volatile String about = ""; private final Feed near; private final Feed.Door door; private Feed own; private volatile Mp4a film; private volatile boolean none;
    private final ArrayDeque<byte[]> line = new ArrayDeque<byte[]>(); private long head = -1, want = -1; private int turn; private boolean end; private int starts, gaps, shifts;
    Voice(Feed.Door d) { this(d, null); }
    /** near: what the player has read already, so as not to fetch the film twice. */
    Voice(Feed.Door d, Feed near) { door = d; this.near = near;
        run("voice", new Runnable() { public void run() { try { load(); } catch (IOException e) { none = true; } catch (RuntimeException e) { none = true; } catch (OutOfMemoryError e) { none = true; /* an index too big for this phone: no sound, but the film goes on */ } finally { synchronized (Voice.this) { if (own != null) own.close(); } } } });
        run("voice out", new Runnable() { public void run() { try { play(); } catch (IOException e) { } catch (RuntimeException e) { } } }); }
    private static void run(String n, Runnable r) { Thread t = new Thread(r, n); t.setDaemon(true); t.start(); }
    /** Told several times a second by whoever owns the player. */
    void clock(int ms, boolean plays) { long t = SystemClock.elapsedRealtime(); if (!plays) moves = false; else if (ms != at || !on) { moves = on; stir = t; } at = ms; when = t; on = plays; }
    void mute(boolean m) { mute = m; } String about() { return about; } void close() { over = true; synchronized (this) { if (own != null) own.close(); notifyAll(); } }
    private long now() { return at + Math.min(1000, SystemClock.elapsedRealtime() - when); }
    /** The film really goes on: a player that waits for the network says that it plays while its clock stands still. */
    private boolean goes() { return on && moves && !mute && SystemClock.elapsedRealtime() - stir < 1200; }

    private int read(long at, byte[] b, int off, int len) throws IOException { if (near != null) for (int i = 0; i < 8 && !over; i++) { int k = near.held(at, b, off, len); if (k != 0) return k; SystemClock.sleep(50); } return own().read(at, b, off, len); }
    private Feed own() throws IOException { synchronized (this) { if (over) throw new IOException("closed"); if (own == null) own = new Feed(door); return own; } }
    private void load() throws IOException {
        Mp4a m = Mp4a.open(new Mp4a.Src() { public int read(long at, byte[] b, int off, int len) throws IOException { return Voice.this.read(at, b, off, len); } public long size() throws IOException { long z = near == null ? -1 : near.known(); return z >= 0 ? z : own().size(); } });
        about = m == null ? "звука в файле нет" : m.code + " " + m.rate; if (m == null || !m.ours()) { none = true; return; } about += ", играет Polka"; film = m; int bad = 0;
        while (!over) { long from; int mine; synchronized (this) { while (!over && (want < 0 || end || line.size() >= STOCK / STEP)) try { wait(); } catch (InterruptedException e) { return; } if (over) return; from = want; mine = turn; }
            byte[] b; try { b = m.at(from, STEP); bad = 0; } catch (IOException e) { if (over) return; if (++bad > 5) throw e; SystemClock.sleep(300L * bad); continue; }
            synchronized (this) { if (mine != turn) continue; if (b == null) end = true; else { line.add(b); want += STEP; } } }
    }
    /** From this moment on; keeps what is ready if it is among it. */
    private synchronized void aim(long ms) { while (!line.isEmpty() && head + STEP <= ms) { line.remove(); head += STEP; } if (head < 0 || ms < head || line.isEmpty() && head != ms || ms >= head + STEP) { turn++; line.clear(); head = want = ms; end = false; } notifyAll(); }
    private synchronized boolean enough() { return line.size() * STEP >= FIRST || end; }
    private synchronized byte[] take() { byte[] b = line.poll(); if (b != null) { head += STEP; notifyAll(); } return b; }
    private synchronized boolean ended() { return end && line.isEmpty(); }

    private void play() throws IOException {
        while (film == null) { if (over || none) return; SystemClock.sleep(20); } final Mp4a m = film; AudioTrack t = Heard.track(m.rate, m.ch, 500); long next = -1, wrote = 0, off = 0, fixed = 0, aimed = -1;
        try { while (!over && !none) {
            if (!goes()) { if (next >= 0) { t.pause(); t.flush(); next = -1; } aimed = -1; SystemClock.sleep(30); continue; }
            if (next < 0) { long s = now() + 60; if (aimed < 0 || Math.abs(s - aimed) > 3000) aimed = s; aim(aimed); if (!enough()) { SystemClock.sleep(20); continue; } aim(s = now() + 60); if (!enough() || ended()) { aimed = s; SystemClock.sleep(20); continue; }
                byte[] b; long from; synchronized (this) { from = head; b = take(); } if (b == null) continue; int cut = (int) Math.max(0, Math.min(b.length, (s - from) * m.rate / 1000 * 2 * m.ch)); t.pause(); t.flush(); t.play(); wrote = 0; if (b.length > cut) t.write(b, cut, b.length - cut); wrote += (b.length - cut) / 2 / m.ch; next = from + STEP; off = fixed = 0; starts++; say(); continue; }
            long left = (wrote - (t.getPlaybackHeadPosition() & 0xFFFFFFFFL)) * 1000 / m.rate, d = next - left - now(), c = SystemClock.elapsedRealtime();
            if (Math.abs(d) > 1500) { t.pause(); t.flush(); next = aimed = -1; continue; } // a jump
            if (Math.abs(d) < 300) off = 0; else if (off == 0) off = c; else if (c - off > 1500 && c - fixed > 2500) { shifts++; say(); off = 0; fixed = c; // drifted apart for good, not a hiccup of the clock
                if (d > 0) { byte[] q = new byte[(int) (d * m.rate / 1000) * 2 * m.ch]; t.write(q, 0, q.length); wrote += q.length / 2 / m.ch; } else for (long k = -d / STEP; k > 0 && take() != null; k--) next += STEP; }
            byte[] b = take(); if (b == null) { if (left <= 0 && !ended()) { gaps++; say(); t.pause(); t.flush(); next = aimed = -1; } SystemClock.sleep(20); continue; }
            int k = t.write(b, 0, b.length); if (k < 0) { t.release(); t = Heard.track(m.rate, m.ch, 500); next = aimed = -1; continue; } wrote += b.length / 2 / m.ch; next += STEP;
        } } finally { t.release(); }
    }
    private void say() { last = "начинали " + starts + ", заминок " + gaps + ", подстроек " + shifts; }
}
