// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.*;
import org.json.*;

public class RrTest {
    static void ck(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + "rr: " + what); }
    interface T { Object run() throws Exception; } static String err(T t) { try { return "ok:" + t.run(); } catch (Exception e) { return Errors.of(e); } }
    static JSONObject op(String o, Object... a) throws Exception { JSONObject j = new JSONObject().put("op", o); for (int i = 0; i < a.length; i += 2) j.put((String) a[i], a[i + 1]); return j; }
    static String with(final String t, final String n, final boolean on) { return err(new T() { public Object run() throws Exception { return Rr.with(t, "addons", n, on, null); } }); }
    static JSONObject item(JSONObject l, String n) throws Exception { for (int i = 0; i < l.getJSONArray("items").length(); i++) if (l.getJSONArray("items").getJSONObject(i).getString("name").equals(n)) return l.getJSONArray("items").getJSONObject(i); return new JSONObject(); }

    public static void main(String[] x) throws Exception {
        String t = "model: SA6400\naddons:\n  acpid: \"\"\n  beep: \"-m 3\"\nmodules:\n  8139cp: \"\"\nsn: X\n";
        ck(with(t, "acpid", false).equals("ok:model: SA6400\naddons:\n  beep: \"-m 3\"\nmodules:\n  8139cp: \"\"\nsn: X\n") && with(t, "hdddb", true).contains("addons:\n  \"hdddb\": \"\"\n  acpid") && with(t, "beep", true).equals("ok:" + t) && with(t, "nope", false).equals("ok:" + t), "one line is changed, what the others were told stays");
        ck(with("model: a\naddons: {}\nsn: X", "acpid", true).equals("ok:model: a\naddons:\n  \"acpid\": \"\"\nsn: X\n") && with("model: a\naddons:\n    acpid: \"\"\nsn: X", "acpid", false).equals("ok:model: a\naddons: {}\nsn: X\n") && with("model: a\naddons:\n    b: 'x y'\nsn: X", "acpid", true).contains("\n    \"acpid\": \"\"\n    b: 'x y'\n"), "an empty section, the last one out, another indent");
        String bad = ""; for (String b : new String[] { "model: a\nsn: X", "model: a\naddons: {acpid: \"\"}\n", "model: a\naddons:\n  - acpid\n", "model: a\naddons:\n  x: \"a\n  b\"\n", "model: a\naddons:\n  x: \"a\\b\"\n", "model: a\naddons:\n  x: |\n    text here\n", "model: a\naddons:\n  a: \"\"\naddons:\n  b: \"\"\n", "model: a\naddons: &q\n  a: \"\"\n", "model: a\n\taddons:\n" }) if (!with(b, "acpid", true).equals("rr:odd")) bad += b + " => " + with(b, "acpid", true) + "; "; ck(bad.length() == 0, "a file written in another way is not touched " + bad); ck(with(t, "a b\": x", true).equals("rr:odd") && with(t, "a\nsn", true).equals("rr:odd"), "a name cannot bring a line of its own");
        Map<String, String> f = new HashMap<String, String>(); f.put("content", "a: \"%x*?[ +&\"\nж"); ck(Rr.form(f).equals("content=a%3A%20%22%25x%2A%3F%5B%20%2B%26%22%0A%D0%B6"), "everything unusual is sent as %XX: " + Rr.form(f));
        String fp = null; try { new Syno(x[0], "anna", "p&ss=ё", null, null).login(null); } catch (Syno.CertError c) { fp = c.fp; } final Syno s = new Syno(x[0], "anna", "p&ss=ё", null, fp); s.login(null); boolean real = x.length > 2 && x[2].equals("real");
        ck(Rr.run(s, op("open"), "n").getBoolean("open"), "a script that answers strangers is noticed");
        JSONObject st = Rr.run(s, op("state"), "n"); ck(st.getString("mount").equals("ready") && st.getString("version").startsWith("26.") && st.getString("model").equals("SA6400") && !st.toString().contains("SECRET") && !st.toString().contains("aabbcc"), "the state, without the serial number and addresses: " + st);
        JSONObject l = Rr.run(s, op("list", "kind", "addons", "lang", "ru"), "n"); ck(item(l, "beep").getBoolean("installed") && item(l, "beep").optBoolean("words") && !item(l, "acpid").has("words") && !l.toString().contains("-m 3"), "add-ons: " + l);
        Rr.run(s, op("set", "kind", "addons", "name", "beep", "on", false), "n"); ck(!Rr.config(s).contains("beep") && Rr.config(s).contains("powersched"), "switched off"); Rr.run(s, op("set", "kind", "addons", "name", "beep", "on", true), "n"); ck(Rr.config(s).contains("\"beep\": \"-m 3\"") && Rr.words(Rr.config(s), "addons").get("beep").equals("-m 3"), "and on again with the same words: " + Rr.words(Rr.config(s), "addons"));
        ck(Rr.run(s, op("state"), "n").getString("state").equals("pending-reboot"), "a restart is due");
        if (real) { System.out.println(Rr.config(s)); return; }
        ck(Rr.words(Rr.config(s), "modules").containsKey("8139cp") && Rr.run(s, op("set", "kind", "modules", "name", "igc", "on", true), "n").length() == 1 && Rr.config(s).contains("modules:\n  \"igc\": \"\""), "a driver");
        Arc.WEB = x[1] + "/web/"; Arc.API = x[1] + "/api/"; Arc.RAW = x[1] + "/raw/"; JSONObject o = Arc.look("SA6400", "rr"); List<String> b = new ArrayList<String>(); for (int i = 0; i < o.getJSONArray("builds").length(); i++) b.add(o.getJSONArray("builds").getString(i)); Collections.sort(b); ck(o.getString("loader").equals("26.9.0") && o.getString("control").equals("4.0-8") && o.getString("platform").equals("epyc7002") && b.toString().equals("[7.2.1-69057-0, 7.2.1-69057-1, 7.2.2-72806-0, 7.3.2-86009-0]"), "its release, its package, and only the DSM this release is ready for: " + b); ck(o.getString("notes").startsWith("1. Fixed the p3") && !o.getString("notes").contains("修"), "the notes in English: " + o.getString("notes").replace("\n", " | "));
        ck(Rr.run(s, op("update"), "n").getString("to").equals("26.9.0") && err(new T() { public Object run() throws Exception { return Rr.run(s, op("update"), "n"); } }).equals("rr:busy"), "an update begins once"); JSONObject w = Rr.status(Rr.run(s, op("state"), "n")); ck(Arc.state(w) == 1 && Arc.job(w, "rr").equals("Обновление RR") && Arc.step(w).length() > 0 && !w.has("percent"), "the shade knows how far it is: " + w); for (int i = 0; i < 5; i++) w = Rr.status(Rr.run(s, op("state"), "n")); ck(Arc.state(w) == 2 && Arc.end(w, "rr")[0].equals("RR обновлён"), "and how it ended: " + w);
        ck(Arc.state(Rr.status(Rr.brief(new JSONObject("{\"updateState\":\"running\",\"updateRunning\":false}")))) == 3, "work that broke off is a failure");
    }
}
