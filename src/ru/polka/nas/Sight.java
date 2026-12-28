// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.graphics.*;
import android.media.*;
import android.view.Surface;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** The video of a camera, decoded by the phone. Usually it is drawn straight on the screen, each frame at its own moment, a little later than it came: that evens out the net. Without a place on the screen the frames become pictures for the page. */
final class Sight implements Cams.Eye {
    private final Scene scene; private MediaCodec d; private long n; private volatile int w, h, drawn; private boolean full, direct; private final MediaCodec.BufferInfo i = new MediaCodec.BufferInfo();
    private static final class Bit { byte[] b; long ms; } private final ArrayDeque<Bit> line = new ArrayDeque<Bit>(); private volatile boolean over, broken; private Thread hand; private boolean skip; private int heavy; private String kind = ""; private final Cams.Pace pace = new Cams.Pace();
    Sight(Scene scene) { this.scene = scene; }
    @Override public void open(String codec) throws IOException {
        kind = codec; String m = codec.equals("H265") || codec.equals("HEVC") ? "video/hevc" : codec.equals("H264") ? "video/avc" : null; if (m == null) throw new IOException("CAM codec " + codec); Surface s = scene == null ? null : scene.surface();
        try { start(m, s); } catch (RuntimeException e) { free(); if (s == null) throw new IOException("CAM decoder"); try { start(m, null); } catch (RuntimeException x) { free(); throw new IOException("CAM decoder"); } }
        if (direct) { hand = new Thread("camera screen") { public void run() { try { show(); } catch (RuntimeException e) { broken = true; } catch (InterruptedException e) { } finally { free(); } } }; hand.setDaemon(true); hand.setPriority(Thread.MAX_PRIORITY - 2); hand.start(); }
    }
    private void start(String m, Surface s) throws IOException {
        MediaFormat f = MediaFormat.createVideoFormat(m, 1920, 1080); f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 4 << 20); f.setInteger("low-latency", 1); if (s == null) f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        d = MediaCodec.createDecoderByType(m); if (s != null) try { if (d.getCodecInfo().getCapabilitiesForType(m).isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_AdaptivePlayback)) { f.setInteger(MediaFormat.KEY_MAX_WIDTH, 3840); f.setInteger(MediaFormat.KEY_MAX_HEIGHT, 2160); } } catch (RuntimeException e) { }
        d.configure(f, s, null, 0); d.start(); direct = s != null;
    }
    private synchronized void free() { MediaCodec x = d; d = null; if (x != null) try { x.release(); } catch (RuntimeException e) { } }

    /** The thread that draws. */
    private void show() throws InterruptedException {
        while (!over) { Bit x; synchronized (line) { while (line.isEmpty() && !over) line.wait(500); x = line.poll(); if (x != null) heavy -= x.b.length; } if (over || x == null) continue;
            long due = pace.due(x.ms, System.currentTimeMillis()); for (long left; !over && (left = due - System.currentTimeMillis()) > 0; ) { out(Math.min(left, 10)); } if (over) return;
            for (int t = 0; !over; t++) { int q = d.dequeueInputBuffer(5000); if (q >= 0) { ByteBuffer y = d.getInputBuffer(q); y.clear(); int z = Math.min(x.b.length, y.remaining()); y.put(x.b, 0, z); d.queueInputBuffer(q, 0, z, n++ * 1000, 0); break; } out(0); if (t > 400) throw new IllegalStateException(); }
            out(0); }
    }
    private void out(long ms) { int o = d.dequeueOutputBuffer(i, ms * 1000); while (o != MediaCodec.INFO_TRY_AGAIN_LATER) { if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { MediaFormat f = d.getOutputFormat(); boolean c = f.containsKey("crop-right") && f.containsKey("crop-bottom"); w = c ? f.getInteger("crop-right") - f.getInteger("crop-left") + 1 : f.getInteger("width"); h = c ? f.getInteger("crop-bottom") - f.getInteger("crop-top") + 1 : f.getInteger("height"); scene.size(w, h); } else if (o >= 0) { d.releaseOutputBuffer(o, i.size > 0); if (i.size > 0) drawn++; } o = d.dequeueOutputBuffer(i, 0); } }

    @Override public byte[] see(byte[] b, boolean want, long ms) throws IOException {
        if (direct) { if (broken) throw new IOException("CAM decoder"); synchronized (line) { if (line.size() > 150 || heavy > 24 << 20) { line.clear(); heavy = 0; skip = true; } if (skip && Wire.what(kind, b) != 2) return null; skip = false; Bit x = new Bit(); x.b = b; x.ms = ms; line.add(x); heavy += b.length; line.notify(); } return null; } // too far behind: on from the next frame that stands by itself
        byte[] out = null; try { for (int t = 0; ; t++) { int q = d.dequeueInputBuffer(10000); if (q >= 0) { ByteBuffer y = d.getInputBuffer(q); y.clear(); if (b.length > y.remaining()) { d.queueInputBuffer(q, 0, 0, n, 0); throw new IOException("CAM decoder"); } y.put(b); d.queueInputBuffer(q, 0, b.length, n++ * 40000, 0); byte[] x = drain(want); return x == null ? out : x; } byte[] x = drain(want); if (x != null) out = x; if (t > 100) throw new IOException("CAM decoder"); } } catch (RuntimeException e) { throw new IOException("CAM decoder"); }
    }
    private byte[] drain(boolean want) {
        byte[] r = null; for (int o; (o = d.dequeueOutputBuffer(i, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER; ) { if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { MediaFormat f = d.getOutputFormat(); full = f.containsKey("color-range") && f.getInteger("color-range") == 1; } if (o < 0) continue;
            try { if (i.size > 0) { Image m = d.getOutputImage(o); if (m != null) { Rect c = m.getCropRect(); w = c.width(); h = c.height(); if (want && r == null) r = jpeg(m, c); m.close(); } } } finally { d.releaseOutputBuffer(o, false); } } return r;
    }
    private byte[] jpeg(Image m, Rect c) {
        int step = c.width() > 2560 ? 2 : 1, w = c.width() / step & ~1, h = c.height() / step & ~1; Image.Plane[] p = m.getPlanes(); byte[] b = Cams.nv21(p[0].getBuffer(), p[0].getRowStride(), p[1].getBuffer(), p[2].getBuffer(), p[1].getRowStride(), p[1].getPixelStride(), c.left, c.top, w, h, step, !full);
        ByteArrayOutputStream o = new ByteArrayOutputStream(w * h / 6); new YuvImage(b, ImageFormat.NV21, w, h, null).compressToJpeg(new Rect(0, 0, w, h), 82, o); return o.toByteArray();
    }
    @Override public int width() { return w; } @Override public int height() { return h; } @Override public int drawn() { return direct ? drawn : -1; } @Override public int lead() { return direct ? pace.lead() : 0; } @Override public int late() { return direct ? pace.late() : 0; } @Override public String about() { return direct ? pace.about() : ""; }
    @Override public void close() { over = true; synchronized (line) { line.notifyAll(); } Thread t = hand; if (t == null) { free(); return; } try { t.join(1500); } catch (InterruptedException e) { } }
}
