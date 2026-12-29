// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import android.database.ContentObserver;
import android.net.*;
import android.os.*;

/** "Always in the background": stays alive with a quiet notification, sends pictures as soon as the camera has finished them and, if asked to, looks every minute whether the NAS or its cameras have something to say. */
public class Watcher extends Service {
    private final Handler h = new Handler(Looper.getMainLooper()); private ContentObserver eye; private ConnectivityManager.NetworkCallback net; private static volatile boolean up; private static final java.util.concurrent.atomic.AtomicBoolean asking = new java.util.concurrent.atomic.AtomicBoolean();
    private final Runnable go = new Runnable() { public void run() { h.removeCallbacks(this); Backup.auto(Watcher.this); h.postDelayed(this, 15 * 60000L); } };
    private void soon(long ms) { h.removeCallbacks(go); h.postDelayed(go, ms); }

    private final Runnable cams = new Runnable() { public void run() { h.removeCallbacks(this); if (!often(Watcher.this)) return; if (asking.compareAndSet(false, true)) new Thread() { public void run() { try { if (Motion.often(Watcher.this)) Motion.sweep(Watcher.this); if (Herald.often(Watcher.this)) Herald.sweep(Watcher.this); } finally { asking.set(false); } } }.start(); h.postDelayed(this, 60000L); } };
    private static boolean photos(Context c) { SharedPreferences p = Backup.prefs(c); return p.getBoolean("on", false) && p.getBoolean("always", false); }
    /** Something of the NAS is to be asked every minute. */
    private static boolean often(Context c) { return Motion.often(c) || Herald.often(c); }
    static void keep(Context c) {
        boolean on = photos(c) || often(c); Intent i = new Intent(c, Watcher.class);
        if (!on) { c.stopService(i); return; } if (up) { try { c.startService(i); } catch (RuntimeException e) { /* it goes on as it was */ } return; }
        try { Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i); } catch (Exception e) { /* not from the background; the jobs go on without it */ }
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        up = true; PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).putExtra("tab", photos(this) ? "photos" : "nas"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try { startForeground(9, TransferService.builder(this, "watching", Say.t("Автозагрузка фото"), 1).setSmallIcon(R.drawable.ic_note).setContentTitle(!photos(this) ? Herald.often(this) ? Say.t("Следим за уведомлениями NAS") : Say.t("Следим за камерами NAS") : Herald.often(this) ? Say.t("Автозагрузка фото и уведомления NAS") : Motion.often(this) ? Say.t("Автозагрузка фото и камеры") : Say.t("Автозагрузка фото включена")).setShowWhen(false).setOngoing(true).setContentIntent(open).build()); } catch (RuntimeException e) { up = false; stopSelf(); return START_NOT_STICKY; } // Android does not allow it now; the jobs go on without it
        if (!photos(this) && !often(this)) { stopForeground(true); stopSelf(); return START_NOT_STICKY; }
        h.removeCallbacks(cams); if (often(this)) h.postDelayed(cams, 2000);
        if (!photos(this)) { quiet(); return START_STICKY; }
        if (eye == null) {
            eye = new ContentObserver(h) { @Override public void onChange(boolean self) { soon((Marks.REST + 1) * 1000L); } };
            for (Uri u : Backup.MEDIA) getContentResolver().registerContentObserver(u, true, eye);
            net = new ConnectivityManager.NetworkCallback() { @Override public void onAvailable(Network n) { soon(5000); } };
            ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), net);
            soon(3000);
        }
        return START_STICKY;
    }
    /** The time limit of Android 15 does not concern this app now; if it ever does, the jobs take over. */
    public void onTimeout(int id, int type) { stopForeground(true); stopSelf(); }
    @Override public void onDestroy() { up = false; h.removeCallbacks(cams); quiet(); super.onDestroy(); }
    private void quiet() { h.removeCallbacks(go); if (eye != null) { getContentResolver().unregisterContentObserver(eye); ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(net); eye = null; } }
    @Override public IBinder onBind(Intent i) { return null; }

    /** After a restart of the phone or an update of the app. */
    public static final class Boot extends BroadcastReceiver { @Override public void onReceive(Context c, Intent i) { String a = i.getAction(); if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) { Backup.schedule(c); Fresh.schedule(c); keep(c); if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) Transfers.load(c); /* an upload cut short by the update goes on */ } } }
}
