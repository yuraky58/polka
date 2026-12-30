// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.media.session.*;
import android.net.wifi.WifiManager;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Plays music from the NAS while other apps are in use; the lock screen and headphones control it through a media session. Everything here runs on the main thread. */
public class MusicService extends Service implements MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener, AudioManager.OnAudioFocusChangeListener {
    static final class Track { Syno api; String path, name, title, artist; /** Its tags have been looked at. */ boolean read; String label() { return title != null ? title : Mix.label(name); } }
    static final List<Track> list = new ArrayList<Track>(); static int at; static boolean shuffle, repeat; private static final List<Track> plain = new ArrayList<Track>();
    static MusicService me; private static volatile String json = "null"; private static final Handler main = new Handler(Looper.getMainLooper());

    private MediaPlayer mp; private MediaSession ms; private WifiManager.WifiLock wifi; private AudioManager am; private boolean ready, want, ducked, resume; private int misses, turn, seek; private Bitmap art;
    private final BroadcastReceiver noisy = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { pause(); } }; // headphones pulled out

    static String json() { return json; }
    static void start(Context c, List<Track> l, int from, boolean mix) {
        list.clear(); list.addAll(l); at = from; plain.clear(); shuffle = mix; if (mix) at = Mix.on(list, at, plain, new Random());
        if (me != null) { me.load(true); return; }
        try { Context.class.getMethod("startForegroundService", Intent.class).invoke(c, new Intent(c, MusicService.class)); } catch (Exception e) { }
    }
    static void command(String m, int v) {
        MusicService s = me; if (s == null) return;
        if (m.equals("toggle")) { if (s.want) s.pause(); else s.play(); } else if (m.equals("next")) s.step(1, true); else if (m.equals("prev")) s.back(); else if (m.equals("seek")) s.seek(v); else if (m.equals("stop")) s.stopSelf(); else if (m.equals("repeat")) { repeat = v > 0; s.tell(); } else if (m.equals("shuffle")) { if (v > 0 == shuffle) return; shuffle = v > 0; at = shuffle ? Mix.on(list, at, plain, new Random()) : Mix.off(list, at, plain); s.tell(); } else if (m.equals("at") && v >= 0 && v < list.size()) { at = v; s.load(true); }
    }
    @Override public void onCreate() {
        super.onCreate(); me = this; am = (AudioManager) getSystemService(AUDIO_SERVICE); wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "polka:music"); wifi.setReferenceCounted(false);
        ms = new MediaSession(this, "polka"); ms.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        ms.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play(); } @Override public void onPause() { pause(); } @Override public void onStop() { stopSelf(); }
            @Override public void onSkipToNext() { step(1, true); } @Override public void onSkipToPrevious() { back(); } @Override public void onSeekTo(long p) { seek((int) p); }
            @Override public void onCustomAction(String a, Bundle b) { if (a.equals("shuffle")) command(a, shuffle ? 0 : 1); }
        });
        registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        String a = i == null ? null : i.getAction(); front();
        if (list.isEmpty()) { stopSelf(); return START_NOT_STICKY; }
        if (a == null) load(true); else command(a, 0); return START_NOT_STICKY;
    }
    private void front() { try { startForeground(4, note()); } catch (RuntimeException e) { } } // Android may refuse it to an app in the background; the music goes on
    private void load(boolean play) {
        if (at < 0 || at >= list.size()) return; final Track t = list.get(at); final int my = ++turn; ready = false; want = play; seek = 0; art = null; drop(); ms.setActive(true); tell();
        new Thread() { public void run() { try {
            Stream.Entry e = new Stream.Entry(); e.api = t.api; e.name = "SYNO.FileStation.Download"; e.ver = 2; e.params = Syno.fileParams(t.path); e.mime = OpenProvider.mime(t.name); final String url = Stream.add(e, Transfers.clean(t.name));
            main.post(new Runnable() { public void run() { if (my == turn && me != null) open(url); } }); tags(t, url, my);
        } catch (Exception e) { main.post(new Runnable() { public void run() { if (my == turn && me != null) onError(null, 0, 0); } }); } } }.start();
    }
    private void open(String url) {
        mp = new MediaPlayer(); mp.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK); mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        mp.setOnPreparedListener(this); mp.setOnCompletionListener(this); mp.setOnErrorListener(this); if (want) wifi.acquire();
        try { mp.setDataSource(url); mp.prepareAsync(); } catch (Exception e) { onError(mp, 0, 0); }
    }
    /** Title, artist and cover from the file itself. */
    private void tags(final Track t, String url, final int my) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(url, new HashMap<String, String>()); final String title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE), artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST); byte[] p = r.getEmbeddedPicture(); Bitmap b = null;
            if (p != null) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(p, 0, p.length, o); o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / 600))); o.inJustDecodeBounds = false; b = BitmapFactory.decodeByteArray(p, 0, p.length, o); }
            final Bitmap cover = b != null ? b : beside(t); main.post(new Runnable() { public void run() { t.read = true; if (title != null && title.trim().length() > 0) t.title = title.trim(); if (artist != null) t.artist = artist.trim(); if (my == turn && me != null) { art = cover; tell(); } } });
        } catch (Throwable e) { main.post(new Runnable() { public void run() { t.read = true; if (my == turn && me != null) tell(); } }); } finally { try { r.release(); } catch (Exception e) { } }
    }
    private static volatile String dir = ""; private static volatile Bitmap dirArt;
    /** Many files have no picture inside, but it lies in the folder of the album. One folder is remembered. */
    private Bitmap beside(Track t) {
        String d = t.path.substring(0, Math.max(1, t.path.lastIndexOf('/'))); if (d.equals(dir)) return dirArt; Bitmap b = null;
        try { Map<String, String> p = new LinkedHashMap<String, String>(); p.put("folder_path", JSONObject.quote(d).replace("\\/", "/")); p.put("filetype", "\"file\""); p.put("pattern", "\"*.jpg,*.jpeg,*.png,*.webp\""); p.put("limit", "200"); p.put("offset", "0"); JSONArray l = t.api.call("SYNO.FileStation.List", 2, "list", p).optJSONArray("files"); List<String> n = new ArrayList<String>(); for (int i = 0; l != null && i < l.length(); i++) n.add(l.getJSONObject(i).optString("name")); String c = Mix.cover(n);
            if (c != null) b = BitmapFactory.decodeFile(Thumbs.get(t.api, new File(getCacheDir(), "thumbs"), null, "large", "cover", d + "/" + c).getPath());
        } catch (IOException e) { return null; } catch (JSONException e) { return null; }
        if (b != null && Math.max(b.getWidth(), b.getHeight()) > 800) { float k = 800f / Math.max(b.getWidth(), b.getHeight()); b = Bitmap.createScaledBitmap(b, Math.max(1, (int) (b.getWidth() * k)), Math.max(1, (int) (b.getHeight() * k)), true); } dir = d; dirArt = b; return b;
    }
    private static Bitmap blank;
    /** For the shade, where an empty place looks like a fault. */
    private static Bitmap blank() { if (blank != null) return blank; Bitmap b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setShader(new LinearGradient(0, 0, 400, 400, 0xFF14347E, 0xFF3A1D63, Shader.TileMode.CLAMP)); c.drawRect(0, 0, 400, 400, p); p.setShader(null); int[] col = { 0xFF5B63F6, 0xFF9A4FEA, 0xFFFF7A3D }, top = { 180, 120, 155 }; for (int i = 0; i < 3; i++) { p.setColor(col[i]); c.drawRoundRect(new RectF(115 + i * 65, top[i], 155 + i * 65, 280), 20, 20, p); } return blank = b; }
    static byte[] cover() { MusicService s = me; Bitmap b = s == null ? null : s.art; if (b == null) return null; ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 88, o); return o.toByteArray(); }
    @Override public void onPrepared(MediaPlayer p) { if (p != mp) return; ready = true; misses = 0; if (seek > 0) p.seekTo(seek); if (want) play(); else tell(); }
    @Override public void onCompletion(MediaPlayer p) { if (p != mp || !ready) return; step(1, false); }
    @Override public boolean onError(MediaPlayer p, int w, int x) { // a file this phone cannot play is passed over; when none plays, the fault is elsewhere
        if (p != null && p != mp) return true; if (++misses >= Math.min(4, list.size() + 1) || list.size() < 2) { misses = 0; want = false; ready = false; drop(); tell(); if (Transfers.ui != null) Transfers.ui.music("fail"); return true; } step(1, true); return true;
    }
    private void step(int d, boolean hand) { if (at + d >= list.size()) { if (!repeat) { if (hand && misses == 0) return; at = 0; load(false); return; } at = 0; } else at += d; load(true); }
    private void back() { if (at == 0 || ready && mp != null && mp.getCurrentPosition() > 4000) seek(0); else { at--; load(true); } }
    private void play() {
        if (mp == null) { load(true); return; } want = true; if (!ready) { tell(); return; }
        if (am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { want = false; tell(); return; }
        if (ducked) { mp.setVolume(1, 1); ducked = false; } wifi.acquire(); mp.start(); front(); tell();
    }
    private void pause() { want = false; resume = false; if (ready && mp != null && mp.isPlaying()) mp.pause(); if (wifi.isHeld()) wifi.release(); tell(); stopForeground(false); }
    private void seek(int ms) { if (!ready || mp == null) { seek = ms; return; } mp.seekTo(ms); tell(); }
    @Override public void onAudioFocusChange(int c) {
        if (c == AudioManager.AUDIOFOCUS_GAIN) { if (ducked && mp != null) mp.setVolume(1, 1); ducked = false; if (resume) play(); resume = false; }
        else if (c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { if (ready && mp != null) mp.setVolume(.25f, .25f); ducked = true; }
        else { boolean was = want; pause(); resume = was && c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT; } // a phone call: go on after it
    }
    private void drop() { if (mp != null) { mp.setOnErrorListener(null); mp.setOnCompletionListener(null); try { mp.release(); } catch (RuntimeException e) { } mp = null; } }
    private void tell() {
        Track t = at < list.size() ? list.get(at) : null; if (t == null) return; int pos = ready && mp != null ? mp.getCurrentPosition() : seek, dur = ready && mp != null ? Math.max(0, mp.getDuration()) : 0; String title = t.label();
        ms.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP).addCustomAction("shuffle", shuffle ? Say.t("Не перемешивать") : Say.t("Перемешать"), shuffle ? R.drawable.m_mix_on : R.drawable.m_mix_off)
            .setState(want ? ready ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PAUSED, pos, want && ready ? 1 : 0).build());
        MediaMetadata.Builder m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist == null ? "" : t.artist).putLong(MediaMetadata.METADATA_KEY_DURATION, dur); m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art != null ? art : blank()); ms.setMetadata(m.build());
        try { json = new JSONObject().put("title", title).put("artist", t.artist == null ? "" : t.artist).put("path", t.path).put("read", t.read).put("n", list.size()).put("i", at).put("pos", pos).put("dur", dur).put("time", System.currentTimeMillis()).put("on", want).put("ready", ready).put("shuffle", shuffle).put("repeat", repeat).put("art", art == null ? 0 : turn).toString(); } catch (JSONException e) { }
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(4, note()); // one card is enough: the system itself puts the player by the camera
        if (Transfers.ui != null) Transfers.ui.music(null);
    }
    private PendingIntent act(String a, int n) { return PendingIntent.getService(this, 20 + n, new Intent(this, MusicService.class).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
    private Notification note() {
        Track t = at < list.size() ? list.get(at) : null; String title = t == null ? Say.t("Музыка") : t.label();
        Notification.Builder b = TransferService.builder(this, "music", Say.t("Музыка"), 2).setSmallIcon(R.drawable.ic_note).setContentTitle(title).setContentText(t == null || t.artist == null ? "" : t.artist).setVisibility(Notification.VISIBILITY_PUBLIC).setShowWhen(false).setOngoing(want)
            .setContentIntent(PendingIntent.getActivity(this, 5, new Intent(this, MainActivity.class).putExtra("goto", "{\"k\":\"music\"}"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).setDeleteIntent(act("stop", 4))
            .addAction(android.R.drawable.ic_media_previous, Say.t("Назад"), act("prev", 1)).addAction(want ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, want ? Say.t("Пауза") : Say.t("Играть"), act("toggle", 2)).addAction(android.R.drawable.ic_media_next, Say.t("Дальше"), act("next", 3))
            .setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0, 1, 2)); b.setLargeIcon(art != null ? art : blank()); return b.build();
    }
    @Override public void onDestroy() { turn++; want = false; drop(); am.abandonAudioFocus(this); if (wifi.isHeld()) wifi.release(); unregisterReceiver(noisy); ms.release(); stopForeground(true); me = null; json = "null"; list.clear(); if (Transfers.ui != null) Transfers.ui.music(null); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
