// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.Context;
import android.media.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** The sound of the camera that is being watched. One thread listens to the NAS, another plays: a server hangs up on whoever reads slowly. When the stream breaks off, it is opened again. Lives as long as the page asks about it: a few seconds after the page is gone or hidden it falls silent by itself. */
final class Heard implements AudioManager.OnAudioFocusChangeListener {
    private static Heard now; static final long IDLE = 7000;
    /** Many servers hang up after a few seconds on whoever takes the sound without the picture, so the picture is taken too and thrown away. True: this one did better without it, which is remembered until the app is closed. */
    private static volatile boolean alone;
    private final int cam; private final AudioManager am; private volatile long asked = System.currentTimeMillis(); private volatile String st = "wait", why = "", note = ""; private volatile boolean over; private volatile Rtsp r; private volatile Wire w; private volatile String tried = ""; private volatile int breaks, frames;
    private static final class Bit { Rtsp.Kind k; byte[] b; } private final ArrayBlockingQueue<Bit> line = new ArrayBlockingQueue<Bit>(200);
    private Heard(AudioManager am, final Syno s, int cam) { this.am = am; this.cam = cam;
        Thread t = new Thread("sound") { public void run() { String w = ""; try { hear(s); } catch (Exception e) { w = Errors.of(e); } finally { why = over ? "" : w; st = "off"; close(); } } }; t.setDaemon(true); t.start();
        Thread p = new Thread("sound out") { public void run() { try { play(); } catch (Exception e) { if (!over) { why = "cam:codec " + (live != null && !off_ ? live.name : w != null && w.kind != null ? w.kind.name : r == null ? "" : r.kind.name); st = "off"; } } finally { close(); } } }; p.setDaemon(true); p.start(); }
    static synchronized void set(Context c, Syno s, int cam, boolean on) { if (now != null) now.close(); now = on ? new Heard((AudioManager) c.getSystemService(Context.AUDIO_SERVICE), s, cam) : null; }
    static synchronized JSONObject state(int cam) throws JSONException { if (now == null || now.cam != cam) return new JSONObject().put("st", "off").put("why", "").put("note", ""); now.asked = System.currentTimeMillis(); return new JSONObject().put("st", now.st).put("why", now.why).put("note", now.note); }
    @SuppressWarnings("deprecation") private void close() { if (over) return; over = true; AudioTrack o = out; if (o != null) try { o.pause(); } catch (IllegalStateException e) { } final Rtsp x = r; final Wire y = w; if (x != null || y != null) new Thread() { public void run() { if (x != null) x.close(); if (y != null) y.close(); } }.start(); am.abandonAudioFocus(this); }
    @Override public void onAudioFocusChange(int f) { if (f == AudioManager.AUDIOFOCUS_LOSS || f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) close(); }

    private boolean take(Rtsp.Kind k, byte[] b, int off, int len) { Bit i = new Bit(); i.k = k; i.b = Arrays.copyOfRange(b, off, off + len); while (!line.offer(i)) line.poll(); frames++; if (System.currentTimeMillis() - asked > IDLE) close(); return !over; } // better a gap than to fall behind for ever
    /** The sound that comes with the picture on the screen: one connection for both, so they do not drift apart. Returns when there is no such sound any more. */
    private void along() throws IOException {
        final Rtsp.Sink to = new Rtsp.Sink() { public boolean sound(Rtsp.Kind k, byte[] b, int off, int len) { if (System.currentTimeMillis() - asked > IDLE) close(); if (over || off_) return false; live = k; return take(k, b, off, len); } }; long none = System.currentTimeMillis(); int had = 0;
        while (!over) { boolean on; try { on = Cams.Live.listen(cam, to); } catch (IOException e) { if (had == 0) throw e; off_ = lost = true; return; } /* this size of the picture has no sound, the one before had */ if (on && frames > had) { had = frames; none = System.currentTimeMillis(); if (note.length() == 0 && live != null) tell(); } if (System.currentTimeMillis() - none > (on || Cams.Live.shows(cam) ? had > 0 ? 12000 : 5000 : 200)) { off_ = true; return; } if (System.currentTimeMillis() - asked > IDLE) { close(); return; } try { Thread.sleep(100); } catch (InterruptedException e) { return; } }
    }
    private boolean lost; private volatile boolean off_; private volatile Rtsp.Kind live;
    private void hear(Syno s) throws IOException, JSONException {
        // First the way through the port of DSM, encrypted wherever DSM is; the plain stream of the guide only at home or in a VPN, if the first is closed.
        along(); if (over) return; note = ""; frames = 0; // what came with the picture says nothing about the ways that follow
        IOException first; try { try { far(s, 2); } catch (IOException e) { if (!lost || over || frames > 0) throw e; w = null; far(s, 0); } return; } catch (IOException e) { String x = Errors.of(e); if (over || frames > 0 || x.startsWith("cam:codec") || x.equals("cam:silent")) throw e; first = e; tried = "wss " + x.replaceAll("cert:.*", "cert"); w = null; }
        try { near(s); } catch (IOException e) { if (over) return; String m = String.valueOf(e.getMessage()); if (frames > 0) throw e; tried += ", rtsp " + Errors.of(e); tell(); if (m.equals("CAM away")) throw first; throw e; }
    }
    private void far(Syno s, int size) throws IOException {
        int empty = 0; boolean own = true; while (!over) { final int had = frames; IOException bad = null; long t = System.currentTimeMillis();
            try { w = new Wire(s.line(!Cams.near(s), own), cam, size); if (over) { w.close(); return; } w.play(new Rtsp.Sink() { public boolean sound(Rtsp.Kind k, byte[] b, int off, int len) { boolean go = take(k, b, off, len); if (note.length() == 0) tell(); return go; } }); } catch (IOException e) { bad = e; } finally { if (w != null) w.close(); }
            if (over) return; if (frames == 0 && own) { own = false; continue; } if (frames == had) { if (frames == 0 && bad != null && !String.valueOf(bad.getMessage()).equals("CAM drop") || ++empty > 3) throw bad == null ? new IOException("CAM drop") : bad; } else empty = 0;
            breaks++; broke = (w == null ? "wss" : w.about()) + ", \u043e\u0431\u0440\u044b\u0432\u043e\u0432 " + breaks + ", \u043f\u043e\u0441\u043b\u0435\u0434\u043d\u0438\u0439 \u0447\u0435\u0440\u0435\u0437 " + (System.currentTimeMillis() - t) / 1000 + " \u0441"; tell(); try { Thread.sleep(400L * (empty + 1)); } catch (InterruptedException x) { return; } }
    }
    private void near(Syno s) throws IOException, JSONException {
        int empty = 0, brief = 0; boolean wide = !alone;
        while (!over) { long t = System.currentTimeMillis(); final int had = frames; IOException bad = null;
            try { r = new Rtsp(Cams.loud(s, cam), wide); if (over) { r.close(); return; } final Rtsp x = r; x.play(new Rtsp.Sink() { public boolean sound(Rtsp.Kind k, byte[] b, int off, int len) { return take(k, b, off, len); } }); }
            catch (IOException e) { bad = e; } finally { if (r != null) r.close(); }
            if (over) return; String e = bad == null ? "" : String.valueOf(bad.getMessage()); boolean got = frames > had; if (!got && wide && frames == 0 && e.matches("CAM (rtsp\\d+|drop)") && breaks == 0) { breaks++; wide = false; alone = true; continue; } if (!got && !(e.equals("CAM drop") || e.equals("CAM port") && frames > 0)) throw bad; // it says why it cannot
            long lived = System.currentTimeMillis() - t; breaks++; broke = (r == null ? "" : r.about()) + ", \u043e\u0431\u0440\u044b\u0432\u043e\u0432 " + breaks + ", \u043f\u043e\u0441\u043b\u0435\u0434\u043d\u0438\u0439 \u0447\u0435\u0440\u0435\u0437 " + lived / 1000 + " \u0441" + (wide ? ", \u0432\u043c\u0435\u0441\u0442\u0435 \u0441 \u043a\u0430\u0440\u0442\u0438\u043d\u043a\u043e\u0439" : ""); tell();
            if (got) empty = 0; else if (++empty > 3) throw new IOException("CAM drop"); if (lived < 20000 && ++brief > 1) { alone = wide; wide = !wide; brief = 0; } if (empty > 0 || lived < 700) try { Thread.sleep(400L * Math.max(1, empty)); } catch (InterruptedException x) { return; } }
    }
    @SuppressWarnings("deprecation") private void play() throws IOException {
        AudioTrack t = null; MediaCodec dec = null; Rtsp.Kind now = null; long n = 0; int rate = 0, ch = 0; final MediaCodec.BufferInfo i = new MediaCodec.BufferInfo();
        try { while (!over) { Bit x; try { x = line.poll(500, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { return; } if (System.currentTimeMillis() - asked > IDLE) { close(); return; } if (x == null) continue; Rtsp.Kind k = x.k; boolean aac = k.name.equals("aac");
            if (now == null) am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            if (now == null || !same(now, k)) { if (dec != null) dec.release(); dec = null; if (t != null) t.release(); t = null; now = k; n = 0; if (aac) { dec = MediaCodec.createDecoderByType("audio/mp4a-latm"); MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", k.rate, k.ch); if (k.setup != null) f.setByteBuffer("csd-0", ByteBuffer.wrap(k.setup)); dec.configure(f, null, null, 0); dec.start(); } else t = track(k.rate, k.ch, room); wrote = 0; }
            if (!aac) { byte[] p = Rtsp.pcm(k.name, x.b, 0, x.b.length); t = put(t, p, k.rate, k.ch); continue; }
            int q = dec.dequeueInputBuffer(20000); if (q >= 0) { ByteBuffer y = dec.getInputBuffer(q); y.clear(); int z = Math.min(x.b.length, y.remaining()); y.put(x.b, 0, z); dec.queueInputBuffer(q, 0, z, n++ * 1024000000L / k.rate, 0); }
            for (int o; (o = dec.dequeueOutputBuffer(i, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER; ) { if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED || o >= 0 && t == null) { MediaFormat f = dec.getOutputFormat(); if (t != null) t.release(); rate = f.getInteger("sample-rate"); ch = f.getInteger("channel-count"); t = track(rate, ch, room); wrote = 0; } if (o < 0) continue; byte[] p = new byte[i.size]; ByteBuffer y = dec.getOutputBuffer(o); y.position(i.offset); y.get(p); dec.releaseOutputBuffer(o, false); t = put(t, p, rate, ch); }
        } } finally { if (t != null) t.release(); if (dec != null) dec.release(); }
    }
    private volatile AudioTrack out; private static final int LEAD = 250; private long wrote; private int gaps, room = 900;
    /** When the net has kept the sound waiting, it begins again with a stock, or every late piece would be a new gap; the second time with a bigger one. */
    private AudioTrack put(AudioTrack t, byte[] p, int rate, int ch) throws IOException {
        if (wrote > 0 && (t.getPlaybackHeadPosition() & 0xFFFFFFFFL) >= wrote) { gaps++; tell(); if (gaps >= 2 && room < 1200) { room = 1200; t.release(); t = track(rate, ch, room); } else { t.pause(); t.flush(); t.play(); } wrote = 0; }
        if (wrote == 0) { byte[] z = new byte[rate * LEAD / 1000 * 2 * ch]; t.write(z, 0, z.length); wrote = z.length / 2 / ch; } // a stock of silence, as the picture has one of frames
        out = t; if (over) return t; t.write(p, 0, p.length); wrote += p.length / 2 / ch; st = "on"; return t;
    }
    private volatile String broke = ""; private void tell() { Rtsp x = r; Wire y = w; note = (!off_ && live != null ? "\u0432\u043c\u0435\u0441\u0442\u0435 \u0441 \u0432\u0438\u0434\u0435\u043e, " + live.name + " " + live.rate : broke.length() > 0 ? broke : y != null ? y.about() : x == null ? "" : x.about()) + (tried.length() > 0 ? ", " + tried : "") + (gaps > 0 ? ", \u0437\u0430\u043c\u0438\u043d\u043e\u043a " + gaps : ""); }
    private static boolean same(Rtsp.Kind a, Rtsp.Kind b) { return a == b || a.name.equals(b.name) && a.rate == b.rate && a.ch == b.ch && Arrays.equals(a.setup, b.setup); }
    @SuppressWarnings("deprecation") static AudioTrack track(int rate, int ch, int ms) throws IOException {
        int c = ch > 1 ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO, z = AudioTrack.getMinBufferSize(rate, c, AudioFormat.ENCODING_PCM_16BIT); if (z <= 0) throw new IOException("CAM codec " + rate);
        AudioTrack t = new AudioTrack(AudioManager.STREAM_MUSIC, rate, c, AudioFormat.ENCODING_PCM_16BIT, Math.max(z, (int) (rate * 2L * ch * ms / 1000)), AudioTrack.MODE_STREAM); if (t.getState() != AudioTrack.STATE_INITIALIZED) { t.release(); throw new IOException("CAM codec " + rate); } t.play(); return t;
    }
}
