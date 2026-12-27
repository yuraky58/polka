package ru.polka.nas;

import android.graphics.*;
import android.media.*;
import java.io.*;
import java.nio.ByteBuffer;

/** Turns the video of a camera into pictures for the page with the decoder of the phone. Every frame is decoded, but only the ones the page is waiting for become pictures. */
final class Sight implements Cams.Eye {
    private MediaCodec d; private long n; private int w, h; private boolean full; private final MediaCodec.BufferInfo i = new MediaCodec.BufferInfo();
    @Override public void open(String codec) throws IOException {
        String m = codec.equals("H265") || codec.equals("HEVC") ? "video/hevc" : codec.equals("H264") ? "video/avc" : null; if (m == null) throw new IOException("CAM codec " + codec);
        try { MediaFormat f = MediaFormat.createVideoFormat(m, 1920, 1080); f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible); f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 4 << 20); f.setInteger("low-latency", 1); d = MediaCodec.createDecoderByType(m); d.configure(f, null, null, 0); d.start(); } catch (RuntimeException e) { close(); throw new IOException("CAM decoder"); }
    }
    @Override public byte[] see(byte[] b, boolean want) throws IOException {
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
    @Override public int width() { return w; } @Override public int height() { return h; }
    @Override public void close() { MediaCodec x = d; d = null; if (x != null) try { x.release(); } catch (RuntimeException e) { } }
}
