// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import org.json.*;

/** The preview in the side pane, played by the decoders of the phone. The picture lies over the page exactly where the page keeps a place for it; buttons and the time are drawn by the page. Everything here runs on the main thread. */
final class Peek implements TextureView.SurfaceTextureListener, SurfaceHolder.Callback, AudioManager.OnAudioFocusChangeListener {
    interface Say { void say(String json); }
    private final FrameLayout root; private final Say out; private final AudioManager am; private final Handler clock = new Handler(Looper.getMainLooper());
    private FrameLayout box; private View view; private ProgressBar wait; private Surface surf; private boolean soft; private long since; private MediaPlayer mp; private Stream.Entry item; private Feed feed; private Voice voice; private boolean mute; private int moves, acts; private boolean locked; private int id, at, vw, vh; private boolean video, ready, want, shown, lit; private int[] r = new int[8];
    Peek(FrameLayout root, Say out) { this.root = root; this.out = out; am = (AudioManager) root.getContext().getSystemService(Context.AUDIO_SERVICE); }

    /** soft: through a texture of the window. Otherwise the picture gets a surface of its own, as in every video player, with HDR and all. */
    void open(int id, Stream.Entry item, boolean video, int at, boolean soft) {
        close(); this.soft = soft; this.id = id; this.item = item; this.video = video; this.at = at; want = true;
        if (!video) { start(); return; }
        box = new FrameLayout(root.getContext()); box.setTranslationX(FAR);
        if (soft) { TextureView t = new TextureView(root.getContext()); t.setSurfaceTextureListener(this); view = t; } else { SurfaceView s = new SurfaceView(root.getContext()); s.getHolder().addCallback(this); view = s; }
        if (soft) { box.setClipToOutline(true); }
        box.addView(view, new FrameLayout.LayoutParams(1, 1)); wait = new ProgressBar(root.getContext()); box.addView(wait, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); if (soft) spin(false); if (locked) { box.setVisibility(View.INVISIBLE); want = false; } root.addView(box, new FrameLayout.LayoutParams(1, 1)); place();
    }
    private void start() {
        final int me = id; mp = new MediaPlayer();
        mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(video ? AudioAttributes.CONTENT_TYPE_MOVIE : AudioAttributes.CONTENT_TYPE_MUSIC).build());
        if (surf != null) mp.setSurface(surf);
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { public void onPrepared(MediaPlayer p) { if (p != mp) return; ready = true; if (mute) p.setVolume(0, 0); if (video && silent(p)) speak(); if (at > 0) p.seekTo(at); tell("ready", 0, 0); if (want) play(); } });
        mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() { public void onVideoSizeChanged(MediaPlayer p, int w, int h) { if (p != mp || w <= 0 || h <= 0) return; vw = w; vh = h; place(); tell("size", 0, 0); } });
        mp.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() { public void onSeekComplete(MediaPlayer p) { if (p == mp) { if (voice != null) voice.clock(p.getCurrentPosition(), p.isPlaying()); tell("seeked", 0, 0); } } });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { public void onCompletion(MediaPlayer p) { if (p == mp && ready) { want = false; keep(false); tell("end", 0, 0); } } });
        mp.setOnInfoListener(new MediaPlayer.OnInfoListener() { public boolean onInfo(MediaPlayer p, int w, int x) { if (p != mp) return true;
            if (w == 3) seen(); else if (w == 701) { spin(true); tell("busy", 0, 0); } else if (w == 702) { spin(!lit && !soft); tell("free", 0, 0); } else if (w == 804) tell("mute", 0, 0); else if (w == 805) fail(w, x); return true; } });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() { public boolean onError(MediaPlayer p, int w, int x) { if (p == mp) fail(w, x); return true; } });
        feed = new Feed(door(item)); final Feed f = feed; // by address Android first gathers seconds of film in store; from a source like this it starts at once
        try { mp.setDataSource(new MediaDataSource() {
                @Override public int readAt(long at, byte[] b, int off, int len) throws IOException { return f.read(at, b, off, len); }
                @Override public long getSize() throws IOException { return f.size(); }
                @Override public void close() { f.close(); }
            }); mp.prepareAsync(); } catch (Exception e) { fail(-1, 0); return; }
        watch(me);
    }
    private void watch(final int me) {
        clock.postDelayed(new Runnable() { public void run() { if (me != id || mp == null) return; if (voice != null) voice.clock(ready ? mp.getCurrentPosition() : 0, ready && mp.isPlaying()); if (ready && mp.isPlaying()) { tell("time", 0, 0); if (video && since == 0) since = SystemClock.elapsedRealtime(); if (video && voice == null && !told && SystemClock.elapsedRealtime() - since > 700 && dumb(mp)) speak(); if (video && since > 0 && !told && SystemClock.elapsedRealtime() - since > 2000) { told = true; look(); } } clock.postDelayed(this, 250); } }, 250);
    }
    static Feed.Door door(final Stream.Entry e) { return new Feed.Door() { public Feed.Piece open(long from) throws IOException {
        final HttpURLConnection c = e.api.open(e.name, e.ver, e.method, e.params, "bytes=" + from + "-"); boolean ok = false;
        try { String r = c.getHeaderField("Content-Range"), l = c.getHeaderField("Content-Length"); boolean part = c.getResponseCode() == 206; long all = part && r != null && r.matches(".*/\\d+") ? Long.parseLong(r.substring(r.lastIndexOf('/') + 1)) : !part && l != null ? Long.parseLong(l.trim()) : -1;
            if (all < 0 || !part && from > 0) throw new FileNotFoundException("no ranges"); Feed.Piece p = new Feed.Piece(c.getInputStream(), all, new Closeable() { public void close() { c.disconnect(); } }); ok = true; return p;
        } finally { if (!ok) c.disconnect(); } } }; }
    private boolean told; private float rate = 1;
    /** Whether the player of the phone has found no sound in the film. Cameras often write it in a format that Android leaves out. */
    static boolean silent(MediaPlayer p) { try { for (MediaPlayer.TrackInfo t : p.getTrackInfo()) if (t.getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) return false; return true; } catch (RuntimeException e) { return false; } }
    /** The same question once it plays: the sound is in the film, but nothing decodes it (API 26). */
    static boolean dumb(MediaPlayer p) { try { PersistableBundle b = (PersistableBundle) MediaPlayer.class.getMethod("getMetrics").invoke(p); return b != null && b.getString("android.media.mediaplayer.audio.codec") == null; } catch (Exception e) { return false; } }
    private void speak() { if (voice != null || item == null) return; voice = new Voice(door(item), feed); voice.mute(mute || rate != 1); }
    private void spin(boolean on) { if (wait != null) wait.setVisibility(on ? View.VISIBLE : View.GONE); }
    private void seen() { if (lit) return; lit = true; spin(false); tell("lit", 0, 0); }
    /** Two seconds in: what was decoded, by what, and did any of it reach the screen. The numbers come from the player itself (API 26). */
    private void look() {
        String s = ""; long frames = -1, lost = 0; boolean dumb = false;
        try { PersistableBundle b = (PersistableBundle) MediaPlayer.class.getMethod("getMetrics").invoke(mp); String p = "android.media.mediaplayer."; if (b != null) { frames = b.getLong(p + "frames", -1); lost = b.getLong(p + "dropped", 0); dumb = dumb(mp); s = b.getString(p + "video.mime", "видео нет") + " " + b.getString(p + "video.codec", "без декодера") + ", " + b.getString(p + "audio.mime", "звука нет") + " " + b.getString(p + "audio.codec", ""); } } catch (Exception e) { s = "без данных"; }
        if (dumb) speak(); else if (frames >= 0 && voice != null && !silent(mp)) { voice.close(); voice = null; } if (voice != null && voice.about().length() > 0) s += ", \u0432 \u0444\u0430\u0439\u043b\u0435 " + voice.about();
        int[] on = new int[2]; view.getLocationInWindow(on); s += ", " + vw + "x" + vh + ", кадров " + frames + ", потеряно " + lost + ", " + (soft ? "текстура" : "поверхность") + " " + view.getWidth() + "x" + view.getHeight() + " в " + on[0] + ":" + on[1] + ", " + (shown ? "открыта" : "закрыта") + ", " + (lit ? "первый кадр был" : "первого кадра не было");
        try { out.say(new JSONObject().put("id", id).put("e", "facts").put("say", s).put("lit", lit || soft && frames > lost).put("has", vw > 0).put("soft", soft).put("on", mp.isPlaying()).put("at", mp.getCurrentPosition()).toString()); } catch (Exception e) { }
    }
    private static final float FAR = 100000f;
    private void fail(int w, int x) { tell("error", w, x); close(); }
    private void tell(String what, int w, int x) {
        try { JSONObject o = new JSONObject().put("id", id).put("e", what).put("w", vw).put("h", vh).put("on", ready && mp != null && mp.isPlaying());
            if (ready && mp != null) o.put("at", mp.getCurrentPosition()).put("dur", Math.max(0, mp.getDuration())); if (what.equals("error")) o.put("why", w + "/" + x); out.say(o.toString());
        } catch (JSONException e) { } catch (IllegalStateException e) { }
    }
    private void keep(boolean on) { if (box != null) box.setKeepScreenOn(on); }
    @SuppressWarnings("deprecation") void play() { want = true; if (!ready || mp == null) return; am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); mp.start(); pace(); keep(true); tell("play", 0, 0); }
    /** Faster or slower. Set only while it plays: on a paused player it would start it. The sound that Polka decodes itself is silent meanwhile. */
    private void pace() { try { if (ready && mp != null && mp.isPlaying() && mp.getPlaybackParams().getSpeed() != rate) mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(rate)); } catch (RuntimeException e) { rate = 1; } }
    /** What the page asks travels on several threads: whoever comes late is not listened to. */
    void act(int no, String d, int to) { if (d.equals("seek")) { seek(to); return; } if (d.equals("mute")) { mute = to == 1; if (ready && mp != null) mp.setVolume(mute ? 0 : 1, mute ? 0 : 1); if (voice != null) voice.mute(mute || rate != 1); return; } if (d.equals("speed")) { rate = Math.max(.25f, Math.min(8, to / 100f)); if (voice != null) voice.mute(mute || rate != 1); pace(); return; } if (no < acts) return; acts = no; if (d.equals("play")) play(); else pause(); }
    void pause() { want = false; if (!ready || mp == null) return; if (mp.isPlaying()) mp.pause(); if (voice != null) voice.clock(mp.getCurrentPosition(), false); keep(false); tell("pause", 0, 0); }
    void seek(int to) { at = to; if (ready && mp != null) mp.seekTo(to); }
    /** In pixels: the part of the page that may be covered, then the whole place of the picture, then whether anything lies over it. */
    void move(int id, int no, int[] to) { if (id != this.id || box == null || no < moves) return; moves = no; r = to; shown = to[6] == 1; place(); light(); }
    /** While the app is locked nothing may be seen or heard. */
    void cover(boolean on) { locked = on; if (on) pause(); if (box != null) box.setVisibility(on ? View.INVISIBLE : View.VISIBLE); }
    private void light() { if (box != null) box.setTranslationX(shown ? 0f : FAR); }
    private void place() {
        if (box == null) return; final int cx = r[0], cy = r[1], cw = Math.max(1, r[2]), ch = Math.max(1, r[3]), fy = r[4], fh = Math.max(1, r[5]);
        FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) box.getLayoutParams(); b.gravity = Gravity.TOP | Gravity.LEFT; b.leftMargin = cx; b.topMargin = cy; b.width = cw; b.height = ch; box.setLayoutParams(b);
        double k = vw > 0 ? Math.min((double) cw / vw, (double) fh / vh) : 0; int w = vw > 0 ? Math.max(1, (int) Math.round(vw * k)) : cw, h = vw > 0 ? Math.max(1, (int) Math.round(vh * k)) : fh;
        FrameLayout.LayoutParams v = (FrameLayout.LayoutParams) view.getLayoutParams(); v.gravity = Gravity.TOP | Gravity.LEFT; v.width = w; v.height = h; v.leftMargin = (cw - w) / 2; v.topMargin = fy - cy + (fh - h) / 2; view.setLayoutParams(v);
        final int top = fy - cy, round = r[7]; if (soft) box.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, top, cw, top + fh, round); } });
    }
    @SuppressWarnings("deprecation") void close() { if (voice != null) voice.close(); voice = null; if (feed != null) feed.close(); feed = null; item = null;
        clock.removeCallbacksAndMessages(null); id = 0; since = 0; ready = want = lit = shown = told = false; rate = 1; vw = vh = 0; r = new int[8]; MediaPlayer p = mp; mp = null; if (p != null) { am.abandonAudioFocus(this); p.release(); }
        if (box != null) { FrameLayout b = box; box = null; if (view instanceof TextureView) ((TextureView) view).setSurfaceTextureListener(null); else ((SurfaceView) view).getHolder().removeCallback(this); view = null; wait = null; root.removeView(b); } if (surf != null) { if (soft) surf.release(); surf = null; }
    }
    @Override public void surfaceCreated(SurfaceHolder h) { surf = h.getSurface(); if (mp == null) start(); else mp.setSurface(surf); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { surf = null; if (mp != null) mp.setSurface(null); }
    @Override public void onAudioFocusChange(int f) { if (f < 0 && f != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) pause(); }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) { if (surf != null) surf.release(); surf = new Surface(t); if (mp == null) start(); else mp.setSurface(surf); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { if (mp != null) mp.setSurface(null); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) { if (ready) seen(); }
}
