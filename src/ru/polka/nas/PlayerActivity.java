// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.Activity;
import android.content.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;

/** Full-screen video. Uses the phone's own decoders; formats they lack go to another player. */
public class PlayerActivity extends Activity {
    private VideoView video; private int at; private Voice voice; private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() { public void run() { if (voice == null) return; voice.clock(video.getCurrentPosition(), video.isPlaying()); clock.postDelayed(this, 200); } };
    /** The same film once more, for the sound that the player of the phone leaves out. */
    private static Feed.Door door(final String u) { return new Feed.Door() { public Feed.Piece open(long from) throws IOException { final HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setRequestProperty("Range", "bytes=" + from + "-"); c.setRequestProperty("Accept-Encoding", "identity"); c.setConnectTimeout(5000); c.setReadTimeout(30000); boolean ok = false;
        try { String r = c.getHeaderField("Content-Range"); if (c.getResponseCode() != 206 || r == null || !r.matches(".*/\\d+")) throw new FileNotFoundException("no ranges"); Feed.Piece p = new Feed.Piece(c.getInputStream(), Long.parseLong(r.substring(r.lastIndexOf('/') + 1)), new Closeable() { public void close() { c.disconnect(); } }); ok = true; return p; } finally { if (!ok) c.disconnect(); } } }; }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        final Uri u = Uri.parse(getIntent().getStringExtra("url"));
        FrameLayout f = new FrameLayout(this); f.setBackgroundColor(0xFF000000);
        video = new VideoView(this);
        f.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        final ProgressBar wait = new ProgressBar(this); f.addView(wait, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(f);
        MediaController m = new MediaController(this); m.setAnchorView(video); video.setMediaController(m);
        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { public void onPrepared(final MediaPlayer p) { wait.setVisibility(View.GONE); if (at > 0) video.seekTo(at); video.start(); if (voice != null || !String.valueOf(u).startsWith("http://127.0.0.1:")) return; if (Peek.silent(p)) speak(u); else clock.postDelayed(new Runnable() { public void run() { if (voice == null && Peek.dumb(p)) speak(u); } }, 2500); } });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() { public boolean onError(MediaPlayer p, int w, int x) {
            if (x == -1004 || x == -110) { Toast.makeText(PlayerActivity.this, Say.t("Связь с NAS прервалась. Откройте видео ещё раз."), Toast.LENGTH_LONG).show(); finish(); return true; } // MEDIA_ERROR_IO, MEDIA_ERROR_TIMED_OUT
            Toast.makeText(PlayerActivity.this, Say.t("Телефон не умеет такой формат, выберите другой плеер"), Toast.LENGTH_LONG).show();
            if (Stream.lend(String.valueOf(u))) TransferService.start(PlayerActivity.this);
            try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW).setDataAndType(u, "video/*"), null)); } catch (ActivityNotFoundException e) { }
            finish(); return true;
        } });
        at = b != null ? b.getInt("at") : getIntent().getIntExtra("at", 0);
        video.setVideoURI(u);
    }
    @Override protected void onPause() { at = video.getCurrentPosition(); super.onPause(); }
    private void speak(Uri u) { voice = new Voice(door(u.toString())); clock.post(tick); }
    @Override protected void onDestroy() { clock.removeCallbacksAndMessages(null); if (voice != null) voice.close(); voice = null; super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("at", at); }
}
