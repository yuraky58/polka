// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import android.os.*;

/** Foreground service: shows overall progress and stops itself when the queue is empty. */
public class TransferService extends Service {
    private final Handler h = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock lock;
    private boolean ticking;
    private int last; private String told; static volatile boolean up;

    static void start(Context c) {
        Status.kick(c);
        try { Context.class.getMethod("startForegroundService", Intent.class).invoke(c, new Intent(c, TransferService.class)); }
        catch (Exception e) { /* not allowed from background: the transfer still runs while the app is open */ }
    }
    static Notification.Builder builder(Context c) { return builder(c, "transfers", Say.t("Передачи"), 2); }
    static Notification.Builder builder(Context c, String id, String name, int importance) {
        // Channels appeared in API 26, the compile-time SDK here is 23.
        try {
            Class<?> ch = Class.forName("android.app.NotificationChannel");
            Object o = ch.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, importance);
            NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(c.getSystemService(NOTIFICATION_SERVICE), o);
            return Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, id);
        } catch (Exception e) { return new Notification.Builder(c); }
    }
    private Notification note() { return Status.note(this); }
    private final Runnable tick = new Runnable() { public void run() {
        Doing.check(TransferService.this);
        if (!Status.busy() && !Status.on && !Stream.shared() && !Stream.watched() && !Loader.on && !Doing.on) { ticking = false; stopForeground(true); stopSelfResult(last); return; } // by id: a start that is already on its way must win
        // only when it has something new to say: put up again every second, it would come back after being swiped away. The rest is drawn by Status
        String now = Status.busy() || Status.on ? null : Doing.on ? Doing.told() : Loader.on ? Loader.told() : Status.tv(); if (now != null && !now.equals(told) && !(Doing.on ? Doing.hidden : Loader.on && Loader.hidden)) ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, note()); told = now;
        h.postDelayed(this, 1000);
    } };
    @Override public int onStartCommand(Intent i, int f, int id) {
        last = id;
        up = true; startForeground(1, note()); told = null;
        if (lock == null) {
            lock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "polka:transfer");
            lock.acquire(6 * 3600 * 1000L);
        }
        if (!ticking) { ticking = true; h.postDelayed(tick, 500); }
        return START_NOT_STICKY;
    }
    /** Android 15+ limits this service type to 6 hours a day and calls this at the limit. */
    public void onTimeout(int id, int type) { stopForeground(true); stopSelf(); }
    @Override public void onDestroy() { up = false; h.removeCallbacks(tick); if (lock != null && lock.isHeld()) lock.release(); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
