// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.os.*;
import android.service.quicksettings.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import org.json.*;

/** Tiles in the quick settings: wake the NAS, start a backup copy, run a command of one's own. */
public abstract class Shade extends TileService {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("shade", MODE_PRIVATE); }
    /** What the tile says. Throws when it has nothing to do yet. */
    abstract String work() throws Exception; boolean guarded() { return true; }
    @Override public void onStartListening() { Tile t = getQsTile(); if (t != null) { t.setState(Tile.STATE_INACTIVE); t.updateTile(); } }
    @Override public void onClick() { if (guarded() && isLocked()) unlockAndRun(new Runnable() { public void run() { go(); } }); else go(); } // the lock screen must not start anything on the NAS
    private void go() {
        final Tile t = getQsTile(); if (t != null) { t.setState(Tile.STATE_ACTIVE); t.updateTile(); } final Context c = getApplicationContext(); final Handler h = new Handler(Looper.getMainLooper());
        new Thread() { public void run() { String s; try { s = work(); } catch (Exception e) { s = say(e); } final String m = s; h.post(new Runnable() { public void run() { Toast.makeText(c, m, Toast.LENGTH_LONG).show(); if (t != null) try { t.setState(Tile.STATE_INACTIVE); t.updateTile(); } catch (RuntimeException e) { } } }); } }.start();
    }
    static String say(Exception e) { String k = Errors.of(e); return k.equals("lan") || k.equals("net") || k.equals("timeout") || k.equals("refused") || k.equals("host") ? Say.t("Polka: NAS не отвечает") : "UNSET".equals(e.getMessage()) ? Say.t("Выберите действие для этой плитки в Polka: «Настройки», «Плитки в шторке»") : k.startsWith("auth") ? Say.t("Polka: войдите в NAS заново") : Say.t("Polka: не получилось ({0})", k); }

    public static class Wake extends Shade { boolean guarded() { return false; } String work() throws Exception { Store s = new Store(this); JSONObject o = s.find(s.currentId()); JSONArray l = o == null ? null : o.optJSONArray("macs"); if (l == null || l.length() == 0) return Say.t("Polka ещё не знает адрес карты NAS. Откройте приложение, пока NAS включён"); List<String> k = new ArrayList<String>(); for (int i = 0; i < l.length(); i++) k.add(l.getString(i)); try { Lan.wake(k); } catch (IOException e) { return Say.t("Разбудить NAS можно только из домашней сети"); } return Say.t("Сигнал отправлен, NAS загружается несколько минут"); } }
    public static class Copy extends Shade { String work() throws Exception { JSONObject o = new JSONObject(prefs(this).getString("copy", "{}")); if (!o.has("id")) throw new IOException("UNSET"); Syno s = new Store(this).syno(o.getString("nas")); try { s.checkHome(); } catch (IOException e) { } s.data("SYNO.Backup.Task", 1, "backup", new JSONObject().put("task_id", o.get("id")), false); return Say.t("Копирование «{0}» запущено", o.optString("name")); } }
    public static class Command extends Shade { String work() throws Exception { JSONObject o = new JSONObject(prefs(this).getString("cmd", "{}")); if (!o.has("cmd")) throw new IOException("UNSET"); JSONObject r = exec(this, o.getString("nas"), o.optInt("port", 22), o.getString("cmd"), o.has("root") ? o.getBoolean("root") : Ssh.asks(o.getString("cmd")), null, null, 60); if (r.has("need")) return Say.t("Сначала подключитесь к терминалу в Polka"); String t = r.optString("out").trim(); return o.optString("name") + ": " + (r.optInt("code") == 0 ? Say.t("готово") : r.optInt("code") == -2 ? Say.t("ещё выполняется") : Say.t("ошибка {0}", r.optInt("code"))) + (t.length() > 0 ? "\n" + (t.length() > 160 ? t.substring(0, 160) + "…" : t) : ""); } }

    /** One command on the NAS over SSH. need: the key of the server has not been confirmed, or the password is not kept. */
    static JSONObject exec(Context c, String nas, int port, String cmd, boolean root, String once, String trust, int seconds) throws Exception {
        Store store = new Store(c); Syno s = store.syno(nas); try { s.checkHome(); } catch (IOException e) { } if (s.relayed()) throw new IOException("QUICK ssh"); JSONObject o = store.find(nas); String pw = once != null ? once : store.password(nas), known = trust != null ? trust : o.optString("sshKey", null); if (known != null && known.length() == 0) known = null; Own key = store.ownKey(nas); if (pw == null && (key == null || root)) return new JSONObject().put("need", "pass");
        try { Ssh.Result r = Ssh.run(Ssh.pick(s.hosts(), port, known), port, o.getString("user"), pw, key, known, cmd, root, seconds); if (trust != null) store.set(nas, "sshKey", trust); return new JSONObject().put("code", r.code).put("out", r.out).put("cut", r.cut); }
        catch (Ssh.KeyError e) { return new JSONObject().put("need", e.changed ? "changed" : "key").put("fp", e.fp).put("type", e.type); } catch (Ssh.AuthError e) { return new JSONObject().put("need", "pass").put("wrong", pw != null); }
    }
    /** The key of this phone. add: made if need be, put on the NAS with the password and tried; test: only tried; drop: taken off the NAS and destroyed. It is used from the moment the NAS has let the phone in with it. */
    static JSONObject key(Context c, String nas, String op, int port, String once, String trust) throws Exception {
        Store store = new Store(c); JSONObject o = store.find(nas); boolean on = store.ownKey(nas) != null; Own k = store.key(nas, op.equals("add")); JSONObject r = new JSONObject();
        if (op.equals("drop")) { boolean off = !on; if (on) try { JSONObject x = exec(c, nas, port, Own.uninstall(k.line()), false, once, trust, 20); off = x.optInt("code", -1) == 0; } catch (IOException e) { } store.dropKey(nas); return r.put("on", false).put("left", !off); }
        if (k == null) return r.put("on", false); r.put("on", on).put("pub", k.line()); if (op.equals("state")) return r;
        Syno s = store.syno(nas); try { s.checkHome(); } catch (IOException e) { } if (s.relayed()) throw new IOException("QUICK ssh");
        if (op.equals("add")) { JSONObject x = exec(c, nas, port, Own.install(k.line()), false, once, trust, 30); if (x.has("need")) return x; if (x.optInt("code") != 0) return r.put("fail", x.optInt("code")).put("out", x.optString("out")); o = store.find(nas); }
        String known = trust != null ? trust : o.optString("sshKey", ""); if (known.length() == 0) known = null;
        try { Ssh.run(Ssh.pick(s.hosts(), port, known), port, o.getString("user"), null, k, known, "true", false, 15); } catch (Ssh.KeyError e) { return new JSONObject().put("need", e.changed ? "changed" : "key").put("fp", e.fp).put("type", e.type); } catch (Ssh.AuthError e) { store.set(nas, "sshOwn", false); return r.put("on", false).put("refused", true); }
        if (trust != null) store.set(nas, "sshKey", trust); store.set(nas, "sshOwn", true); return r.put("on", true);
    }
}
