// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
public class TallyTest {
    static void ck(boolean b, String s) { System.out.println((b ? "PASS " : "FAIL ") + s); }
    static Tally.In in(int up, int all, long done, long size) { Tally.In i = new Tally.In(); i.up = up; i.upAll = all; i.done = done; i.size = size; i.name = "IMG_1.jpg"; return i; }
    public static void main(String[] a) {
        long M = 1 << 20; Tally t = new Tally(); Tally.Out o = null;
        for (int s = 0; s <= 10; s++) o = t.say(in(2, 10, s * 4 * M, 100 * M), 1000 + s * 1000);
        ck(o.title.equals("Загрузка на NAS: 3 из 10") && o.pc == 40 && o.chip.equals("40 %"), "title and percent " + o.title + " " + o.chip);
        ck(o.text.equals("4,0 МБ/с, осталось меньше минуты, IMG_1.jpg"), "speed and time left: " + o.text);
        o = t.say(in(0, 3, 0, 5 * M), 12000); ck(o.text.equals("IMG_1.jpg") && o.pc == 0, "another batch starts the speed anew: " + o.text);
        Tally.In p = new Tally.In(); p.backup = true; p.photo = 37; p.photoAll = 38; p.name = "Тест.jpg"; o = new Tally().say(p, 5); ck(o.title.equals("Фото на NAS: 38 из 38") && o.pc == 97, "backup: " + o.title + " " + o.pc);
        p.photoAll = p.photo = 0; p.name = ""; o = new Tally().say(p, 5); ck(o.title.equals("Ищем новые фото") && o.pc == -1 && o.text.equals("") && o.chip.equals(""), "backup is still looking");
        Tally.In d = new Tally.In(); d.downAll = 2; d.bad = 1; d.again = true; o = new Tally().say(d, 5); ck(o.title.equals("Скачивание: 1 из 2") && o.text.equals("Ждём сеть, не вышло: 1"), "download without network: " + o.text);
        t = new Tally(); t.say(in(0, 1, 0, M), 0); o = t.say(in(0, 1, 9 * M, M), 3600000L); ck(o.pc == 100 && !o.text.contains("/с"), "after sleep no made up speed: " + o.text);
        ck(Tally.left(60).equals("1 мин") && Tally.left(3599).equals("60 мин") && Tally.left(3700).equals("1 ч 1 мин"), "time left");
        ck(Tally.files(1).equals("1 файл") && Tally.files(3).equals("3 файла") && Tally.files(12).equals("12 файлов") && Tally.files(21).equals("21 файл"), "word forms");
        Tally.In e = in(3, 4, 0, 0); e.bad = 1; String[] r = Tally.end(e, false); ck(r[0].equals("Передано не всё") && r[1].equals("На NAS: 3 файла, не вышло: 1"), "result: " + r[1]);
        e = new Tally.In(); e.photo = 5; ck(Tally.end(e, false)[1].equals("Фото и видео: 5 файлов") && Tally.end(e, true) == null && Tally.end(new Tally.In(), false) == null, "result of the backup, nothing after Stop or without news");
        Tally.In g = in(2, 2, M, M); o = Tally.done(g, false); ck(o.chip.equals("Готово") && o.pc == 100 && o.end && !o.down, "the bar is full at the end"); g.bad = 1; ck(Tally.done(g, false) == null && Tally.done(in(2, 2, M, M), true) == null, "not after a failure or Stop");
    }
}
