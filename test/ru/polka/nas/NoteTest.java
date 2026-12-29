// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;
import java.util.*; import org.json.*;
public class NoteTest { static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); }
  static JSONObject n(long t, String k, String... m) throws Exception { return new JSONObject().put("time", t).put("title", k).put("msg", new JSONArray(Arrays.asList(m))); }
  public static void main(String[] a) throws Exception { JSONArray l = new JSONArray().put(n(30, "C")).put(n(10, "A")).put(n(20, "B")); List<JSONObject> f = Note.after(l, 10);
    ok(f.size() == 2 && f.get(0).optString("title").equals("B") && Note.newest(l) == 30 && Note.after(l, 30).isEmpty() && Note.after(null, 0).isEmpty(), "notices: only the new ones, the oldest first");
    Map<String, String> w = new HashMap<String, String>(); w.put("dsm:volume:volume", "Том"); JSONObject ip = n(1, "IPBlocked", "{\"%IP%\":\"186.239.41.74\",\"%HOSTNAME%\":\"SA6400\",\"%APP%\":\"MailPlus Server\",\"DESKTOP_NOTIFY_CLASSNAME\":\"x\"}");
    ok(Note.text(ip, "IP-адрес [%IP%] заблокирован на %HOSTNAME% через %APP%.<br>%PRE_APP_LINK%", w).equals("IP-адрес [186.239.41.74] заблокирован на SA6400 через MailPlus Server."), "notices: the text of DSM with its values: " + Note.text(ip, "IP-адрес [%IP%] заблокирован на %HOSTNAME% через %APP%.<br>%PRE_APP_LINK%", w));
    ok(Note.text(ip, null, w).equals("IP Blocked: MailPlus Server, 186.239.41.74"), "notices: without a text the key and the values: " + Note.text(ip, null, w));
    ok(Note.text(n(1, "VolLow", "{\"%VOL%\":\"%_V% 1\",\"%_V%\":\"dsm:volume:volume\"}"), "%VOL%: мало места", w).equals("Том 1: мало места"), "notices: a value within a value");
    ok(Note.text(n(1, "X", "{\"%A%\":\"$1 \\\\ %A%\"}"), "a %A% b", w).startsWith("a $1"), "notices: signs in values do no harm, a value of itself does not loop");
    ok(Note.text(n(1, "Скрипт", "Скопировано 5 файлов"), null, w).equals("Скопировано 5 файлов") && Note.text(n(1, "arc_notify_x", "{\"%NOTIFICATION%\":\"<b>Готово</b>\"}"), null, w).equals("Готово"), "notices: plain words and the loader");
    ok(Note.sender(new JSONObject().put("className", "SYNO.Mail"), new JSONArray("[{\"id\":\"P\",\"additional\":{\"dsm_apps\":\"SYNO.Other\"}},{\"id\":\"M\",\"additional\":{\"dsm_apps\":\"X SYNO.Mail\"}}]")).equals("M"), "notices: who has sent it"); } }
