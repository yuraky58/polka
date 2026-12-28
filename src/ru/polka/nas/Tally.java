// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;

/** Words and numbers for the progress in the notification and the widget. No Android classes here, so it is tested on a plain JVM. */
final class Tally {
    static final class In { int up, upAll, down, downAll, photo, photoAll, photoBad, bad; boolean backup, again; long done, size; String name = "", other = ""; }
    static final class Out { String title, text, chip; int pc; boolean down, end; }
    private final ArrayDeque<long[]> past = new ArrayDeque<long[]>();

    static String size(double b) { String[] u = { Say.t("Б"), Say.t("КБ"), Say.t("МБ"), Say.t("ГБ"), Say.t("ТБ") }; int i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return String.format(new Locale(Say.lang()), b < 10 && i > 0 ? "%.1f " : "%.0f ", b) + u[i]; }
    static String left(long s) { return s < 60 ? Say.t("меньше минуты") : s < 3600 ? Say.t("{0} мин", (s + 30) / 60) : Say.t("{0} ч {1} мин", s / 3600, s % 3600 / 60); }
    static String files(int n) { return Say.n(n, "{0} файл|{0} файла|{0} файлов"); }

    Out say(In i, long now) {
        Out o = new Out(); o.down = i.downAll > 0 && i.upAll == 0; int all = i.upAll + i.downAll, n = i.up + i.down; boolean photos = i.backup && all == 0;
        if (photos) o.title = i.photoAll == 0 ? Say.t("Ищем новые фото") : Say.t("Фото на NAS: {0} из {1}", Math.min(i.photo + 1, i.photoAll), i.photoAll);
        else if (all > 0) o.title = i.downAll == 0 ? Say.t("Загрузка на NAS: {0} из {1}", Math.min(n + 1, all), all) : i.upAll == 0 ? Say.t("Скачивание: {0} из {1}", Math.min(n + 1, all), all) : Say.t("Передача: {0} из {1}", Math.min(n + 1, all), all);
        else o.title = i.other.length() > 0 ? i.other : Say.t("Polka работает");
        if (!past.isEmpty() && (i.done < past.getLast()[1] || now - past.getLast()[0] > 10000)) past.clear(); // another batch, a file from the start again or a long sleep
        past.add(new long[] { now, i.done }); while (past.size() > 2 && now - past.getFirst()[0] > 12000) past.removeFirst();
        long span = now - past.getFirst()[0]; double v = span >= 2500 ? (i.done - past.getFirst()[1]) * 1000.0 / span : 0; List<String> t = new ArrayList<String>();
        if (i.again) t.add(Say.t("ждём сеть")); else if (v >= 1024) { t.add(Say.t("{0}/с", size(v))); if (i.size > i.done && span >= 5000) t.add(Say.t("осталось {0}", left((long) ((i.size - i.done) / v)))); }
        if (i.name.length() > 0) t.add(i.name); if (i.bad > 0) t.add(Say.t("не вышло: {0}", i.bad));
        StringBuilder b = new StringBuilder(); for (String x : t) b.append(b.length() > 0 ? ", " : "").append(x); o.text = b.length() == 0 ? b.toString() : Character.toUpperCase(b.charAt(0)) + b.substring(1);
        o.pc = i.size > 0 ? (int) Math.max(0, Math.min(100, i.done * 100 / i.size)) : photos && i.photoAll > 0 ? i.photo * 100 / i.photoAll : -1; o.chip = o.pc < 0 ? "" : o.pc + " %"; return o;
    }
    /** The last second or two: the bar is full. Null when there is nothing to be glad of. */
    static Out done(In i, boolean stopped) { String[] e = end(i, stopped); if (e == null || i.bad + i.photoBad > 0) return null; Out o = new Out(); o.title = e[0]; o.text = e[1]; o.chip = Say.t("Готово"); o.pc = 100; o.end = true; o.down = i.downAll > 0 && i.upAll == 0; return o; }
    /** What to leave in the shade when all is over; null when there is nothing worth telling. */
    static String[] end(In i, boolean stopped) {
        if (stopped) return null; List<String> t = new ArrayList<String>(); boolean bad = i.bad > 0 || i.photoBad > 0;
        int good = i.up + i.down; if (good > 0) t.add(i.downAll == 0 ? Say.t("На NAS: {0}", files(good)) : i.upAll == 0 ? Say.t("Скачано: {0}", files(good)) : Say.t("Передано: {0}", files(good)));
        if (i.photo > 0) t.add(Say.t("Фото и видео: {0}", files(i.photo))); if (bad) t.add(Say.t("Не вышло: {0}", (i.bad + i.photoBad))); if (t.isEmpty()) return null;
        StringBuilder b = new StringBuilder(); for (String x : t) b.append(b.length() > 0 ? ", " : "").append(b.length() > 0 ? x.substring(0, 1).toLowerCase(new Locale("ru")) + x.substring(1) : x);
        return new String[] { bad ? Say.t("Передано не всё") : Say.t("Передача закончена"), b.toString() };
    }
}
