// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.*;

/** Progress outside the app: one notification with a bar and a Stop button, and the widget. From Android 16 on the system may also show it as a chip in the status bar. */
final class Status {
    private static final Handler h = new Handler(Looper.getMainLooper()); static volatile boolean on; private static Tally tally = new Tally(); private static int beat; private static Tally.In was;
    /** hidden: the person has swiped the progress away, so it stays away until the next run. */
    static volatile boolean front, stopped, hidden; static String tv() { return Stream.shared() ? Say.t("Показ на телевизоре") : Say.t("Видео открыто в другом плеере"); } static volatile Tally.Out last;

    static boolean busy() { return Transfers.active() > 0 || Backup.running.get() || Offline.running.get() || Free.running.get() || Pairs.running.get(); }
    static Tally.In now() {
        Tally.In i = Transfers.batch(); i.backup = Backup.running.get();
        if (i.backup) { i.photo = Backup.done; i.photoAll = Backup.total; i.photoBad = Backup.badNow; i.done += Backup.bytes; i.size += Backup.size; if (i.name.length() == 0) i.name = Backup.current; }
        i.other = Pairs.running.get() ? Say.t("Синхронизация папок") : Offline.running.get() ? Say.t("Обновляем папки на телефоне") : Free.running.get() ? Say.t("Сверяем фото с NAS") : ""; return i;
    }
    static void kick(Context c) { final Context a = c.getApplicationContext(); h.post(new Runnable() { public void run() { if (on) return; on = true; stopped = hidden = false; tally = new Tally(); was = null; beat = 0; h.post(tick(a)); } }); }
    private static Runnable tick(final Context c) { return new Runnable() { int idle; public void run() {
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (!busy()) { if (idle++ < 3) { if (idle == 2 && was != null && Transfers.held() == 0) { Tally.Out d = Tally.done(ended(), stopped); if (d != null && !hidden) { last = d; m.notify(1, face(c, d, null).build()); } } h.postDelayed(this, 700); return; } // the next stage may be about to begin
            on = false; last = null; if (!Stream.shared() && !Stream.watched() && !Loader.on && !Doing.on) m.cancel(1); int held = Transfers.held(); if (held > 0 && !front) { m.notify(5, TransferService.builder(c, "done", Say.t("Итог передачи"), 2).setSmallIcon(R.drawable.ic_note).setContentTitle(Say.t("Передачи на паузе")).setContentText(Say.t("Ждут: {0}", Tally.files(held))).setContentIntent(open(c)).addAction(button(c, Say.t("Продолжить"), "resume", 8)).build()); StatusWidget.draw(c); return; }
            Tally.In fin = was == null ? null : ended(); boolean plain = fin != null && fin.photo > 0 && !Backup.hand && fin.upAll + fin.downAll == 0 && fin.photoBad == 0; // a word after every picture taken would be a nuisance
            String[] e = fin == null || plain ? null : Tally.end(fin, stopped); if (e != null && !front) m.notify(5, TransferService.builder(c, "done", Say.t("Итог передачи"), 2).setSmallIcon(R.drawable.ic_note).setContentTitle(e[0]).setContentText(e[1]).setAutoCancel(true).setContentIntent(open(c)).build()); StatusWidget.draw(c); return; }
        idle = 0; was = now(); last = tally.say(was, SystemClock.elapsedRealtime()); if (beat == 0) m.cancel(5); if (!hidden) m.notify(1, note(c)); if (beat++ % 2 == 0) StatusWidget.draw(c); h.postDelayed(this, 1000);
    } }; }
    /** The last look came a moment before the end, so the final numbers are taken from the lists themselves. */
    private static Tally.In ended() { Tally.In i = Transfers.batch(); if (was.backup) { i.photo = Backup.sentNow; i.photoBad = Backup.badNow; } return i; }
    private static PendingIntent open(Context c) { return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).putExtra("tab", "transfers"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
    static Notification note(Context c) {
        if (Doing.on && !busy()) return Doing.note(c); if (Loader.on && !busy()) return Loader.note(c);
        boolean tv = !busy() && (Stream.shared() || Stream.watched()); Tally.Out o = last != null && busy() ? last : tally.say(now(), SystemClock.elapsedRealtime());
        if (tv) return TransferService.builder(c).setSmallIcon(R.drawable.ic_note).setContentTitle(tv()).setContentText(Say.t("Polka передаёт видео с NAS")).addAction(button(c, Say.t("Завершить"), "close", 9)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentIntent(open(c)).setCategory(Notification.CATEGORY_PROGRESS).build();
        Notification.Builder b = face(c, o, Backup.running.get() && Transfers.active() == 0 ? Backup.art : null); if (o.end) return b.build();
        if (Transfers.active() > 0) b.addAction(button(c, Say.t("Пауза"), "pause", 7)); b.addAction(new Notification.Action.Builder(null, Say.t("Остановить"), PendingIntent.getBroadcast(c, 6, new Intent(c, Stop.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        if (!TransferService.up) try { Notification.Builder.class.getMethod("setTimeoutAfter", long.class).invoke(b, 30000L); } catch (Exception e) { } // a run without the service: if the system ends it, the note goes too
        return b.build();
    }
    /** The look of it. From Android 16 on the bar has the phone at one end, the NAS at the other and an arrow between them, and the system may put it by the camera or the clock. */
    static Notification.Builder face(Context c, Tally.Out o, Bitmap art) {
        int color = o.end ? 0xFF2E9E6B : 0xFF2F6BFF; Notification.Builder b = TransferService.builder(c).setSmallIcon(o.end ? R.drawable.ic_ok : o.down ? R.drawable.ic_down : R.drawable.ic_up).setColor(color).setContentTitle(o.title).setContentText(o.text).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentIntent(open(c)).setCategory(Notification.CATEGORY_PROGRESS).setProgress(100, Math.max(0, o.pc), o.pc < 0).setDeleteIntent(PendingIntent.getBroadcast(c, 10, new Intent(c, Stop.class).setAction("hide"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        if (art != null) b.setLargeIcon(art); b.getExtras().putBoolean("android.requestPromotedOngoing", true);
        try { Notification.Builder.class.getMethod("setForegroundServiceBehavior", int.class).invoke(b, 1); } catch (Exception e) { /* before Android 12 */ }
        try { // Android 16
            Notification.Builder.class.getMethod("setShortCriticalText", String.class).invoke(b, o.chip.length() > 0 ? o.chip : null);
            Class<?> P = Class.forName("android.app.Notification$ProgressStyle"), G = Class.forName("android.app.Notification$ProgressStyle$Segment"); Object p = P.getConstructor().newInstance(), g = G.getConstructor(int.class).newInstance(100); G.getMethod("setColor", int.class).invoke(g, color);
            P.getMethod("addProgressSegment", G).invoke(p, g); P.getMethod("setStyledByProgress", boolean.class).invoke(p, true); P.getMethod("setProgress", int.class).invoke(p, Math.max(0, o.pc)); P.getMethod("setProgressIndeterminate", boolean.class).invoke(p, o.pc < 0);
            P.getMethod("setProgressStartIcon", Icon.class).invoke(p, Icon.createWithResource(c, o.down ? R.drawable.p_nas : R.drawable.p_phone)); P.getMethod("setProgressEndIcon", Icon.class).invoke(p, Icon.createWithResource(c, o.down ? R.drawable.p_phone : R.drawable.p_nas));
            if (o.pc >= 0) P.getMethod("setProgressTrackerIcon", Icon.class).invoke(p, Icon.createWithResource(c, o.end ? R.drawable.p_ok : R.drawable.p_go)); b.setStyle((Notification.Style) p);
        } catch (Exception e) { /* the plain bar stays */ }
        return b;
    }
    /** Twenty seconds of a made-up upload, to see how this phone shows it. */
    static void demo(final Context a) { final Context c = a.getApplicationContext(); final NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); h.removeCallbacks(show); show = new Runnable() { int s; public void run() {
        if (s > 21) { m.cancel(6); return; } Tally.Out o = new Tally.Out(); o.pc = Math.min(100, s * 5); o.end = s >= 20; o.title = o.end ? Say.t("Передача закончена") : Say.t("Пример: {0} из 8", Math.min(8, s * 2 / 5 + 1)); o.text = o.end ? Say.t("Это был пример") : Say.t("Файлы на самом деле не передаются"); o.chip = o.end ? Say.t("Готово") : o.pc + " %"; m.notify(6, face(c, o, null).build()); s++; h.postDelayed(this, 1000);
    } }; h.postDelayed(show, 1500); }
    private static Runnable show = new Runnable() { public void run() { } };
    static void stop() { stopped = true; Transfers.cancel(-1); Backup.halt(); Offline.stop = Free.stop = Pairs.stop = true; }
    public static final class Stop extends BroadcastReceiver { @Override public void onReceive(Context c, Intent i) { String a = String.valueOf(i.getAction()); if (a.equals("hide")) hidden = true; else if (a.equals("hideLoader")) Loader.hidden = true; else if (a.equals("hideDoing")) Doing.hidden = true; else if (a.equals("close")) { Stream.seen = 0; Stream.unshare(); } else if (a.equals("pause")) Transfers.pause(-1); else if (a.equals("resume")) { Transfers.load(c); ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(5); Transfers.resume(c, -1); } else stop(); } }
    private static Notification.Action button(Context c, String t, String a, int code) { return new Notification.Action.Builder(null, t, PendingIntent.getBroadcast(c, code, new Intent(c, Stop.class).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build(); }

    /** Whether the system lets Polka into the status bar: 1 yes, 0 no, -1 this Android cannot do it. */
    static int live(Context c) { try { return Boolean.TRUE.equals(NotificationManager.class.getMethod("canPostPromotedNotifications").invoke(c.getSystemService(Context.NOTIFICATION_SERVICE))) ? 1 : 0; } catch (Exception e) { return -1; } }
    static void settings(Activity a) {
        for (String s : new String[] { live(a) >= 0 ? "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS" : "", "android.settings.APP_NOTIFICATION_SETTINGS" }) if (s.length() > 0) try { a.startActivity(new Intent(s).putExtra("android.provider.extra.APP_PACKAGE", a.getPackageName())); return; } catch (ActivityNotFoundException e) { } catch (SecurityException e) { }
    }
}
