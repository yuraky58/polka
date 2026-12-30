package ru.polka.nas;

import java.util.*;
import java.util.concurrent.*;

/** The console of a container against a server that speaks as Container Manager does and runs a real sh. */
final class InsideTest {
    static int n; static void ck(boolean ok, String t) { System.out.println((ok ? "PASS " : "FAIL ") + t); n++; }
    static final class Out implements Ssh.Out { final StringBuffer b = new StringBuffer(); final BlockingQueue<String> end = new LinkedBlockingQueue<String>(); public void text(String s) { b.append(s); } public void closed(String why) { end.add(why); }
        boolean has(String s) throws Exception { for (int i = 0; i < 80; i++) { if (b.indexOf(s) >= 0) return true; Thread.sleep(50); } return false; } }
    static String ctl(String q) throws Exception { java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(CTL + q).openConnection(java.net.Proxy.NO_PROXY); Scanner s = new Scanner(c.getInputStream(), "UTF-8").useDelimiter("\\A"); return s.hasNext() ? s.next() : ""; }
    static String CTL;
    static String fails(Syno s, String name) { try { new Inside(s, name, 80, 24, new Out()).close(); return "opened"; } catch (Exception e) { return String.valueOf(e.getMessage()); } }
    public static void main(String[] a) throws Exception {
        CTL = a[1]; Inside.PATIENCE = 2500; Inside.BEAT = 300; Inside.HUSH = 1500; Syno s = new Syno(a[0], "anna", "pw", null, null); s.login(null); Out o = new Out(); Inside i = new Inside(s, "web", 91, 33, o);
        i.write("echo one=$((40+2)) \"\u043f\u0440\u0438\u0432\u0435\u0442\"\r"); ck(o.has("one=42 \u043f\u0440\u0438\u0432\u0435\u0442"), "a command and its answer, letters of any alphabet"); i.write("stty size\r"); ck(o.has("33 91"), "the size of the screen is told"); i.size(50, 20); Thread.sleep(200); i.write("stty size\r"); ck(o.has("20 50"), "and told again when it changes");
        StringBuilder l = new StringBuilder("echo "); for (int k = 0; k < 900; k++) l.append('x'); i.write(l + "END | tail -c 5\r"); ck(o.has("xEND"), "a long line goes whole"); Thread.sleep(900); String h = ctl("/seen"); ck(h.contains("origin ok") && h.contains("cookie ok"), "the address and the session are told as a browser does: " + h); ck(h.contains("pings "), "it says that it is alive"); ck(!h.contains("force"), "nobody else is thrown out");
        i.write("exit\r"); ck("".equals(o.end.poll(4, TimeUnit.SECONDS)), "exit ends it without a complaint"); Thread.sleep(200); ck(ctl("/open").equals("0"), "nothing is left running");
        o = new Out(); i = new Inside(s, "web", 80, 24, o); i.write("echo hi\r"); o.has("hi"); i.close(); ck("".equals(o.end.poll(3, TimeUnit.SECONDS)), "closed by us: no complaint"); Thread.sleep(300); ck(ctl("/open").equals("0"), "the shell in the container is ended with the page");
        o = new Out(); i = new Inside(s, "web", 80, 24, o); ctl("/drop"); ck("net".equals(o.end.poll(4, TimeUnit.SECONDS)), "a broken line is told"); ck(ctl("/open").equals("1"), "its shell stays behind"); o = new Out(); i = new Inside(s, "web", 80, 24, o); Thread.sleep(200); ck(ctl("/open").equals("1"), "and is ended by the next one"); i.close(); Thread.sleep(200);
        o = new Out(); i = new Inside(s, "web", 80, 24, o); Thread.sleep(700); ctl("/mute"); ck("net".equals(o.end.poll(6, TimeUnit.SECONDS)), "a line that went silent is noticed"); ctl("/loud");
        ck(fails(s, "stopped").equals("INSIDE enter"), "a container that does not run"); ck(fails(s, "nobash").equals("INSIDE create"), "a session that is refused"); ck(fails(s, "busy").equals("INSIDE attach"), "taken by somebody"); ctl("/code403"); String w = fails(s, "web"); ck(w.equals("INSIDE ws403 Bad Request at * nginx"), "a proxy without WebSocket, in its own words and without addresses: " + w); ck(Inside.probe(s).startsWith("ws403 Bad"), "and in the report"); ctl("/code0"); ck(fails(s, "a b").equals("name") && fails(s, "x;rm").equals("name"), "only names of Docker"); 
        o = new Out(); i = new Inside(s, "web", 80, 24, o); i.write("i=0; while [ $i -lt 400 ]; do echo line$i; i=$((i+1)); done; echo DONE$((1+1))\r"); ck(o.has("DONE2") && o.b.indexOf("line399") > 0, "much text at once"); i.close(); 
        s = new Syno(a[2], "anna", "pw", null, a[3]); s.login(null); o = new Out(); i = new Inside(s, "web", 80, 24, o); i.write("echo t=$((2+3))\r"); ck(o.has("t=5"), "https behind one port with another site: its own certificate"); i.close(); ck(Inside.probe(s).equals(""), "the probe"); ctl("/deaf"); String f = fails(s, "web"); ck(f.equals("OTHERCERT nas.test trust other.test"), "the certificate of another site is refused and named: " + f); ctl("/hears"); ck(!Inside.probe(new Syno(a[2], "anna", "pw", null, null)).contains("nas.test"), "the report names no address: " + Inside.probe(new Syno(a[2], "anna", "pw", null, null))); ck(fails(s, "web").equals("opened"), "and nothing of it is kept"); System.out.println("END " + n); System.exit(0);
    }
}
