// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.util.concurrent.atomic.*;
import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.*;
import android.net.*;
import android.os.*;
import android.provider.*;
import android.view.*;
import android.webkit.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class MainActivity extends Activity implements Transfers.Listener {
    private static final String ORIGIN = "https://polka.local/";
    private static final int FILES = 1, FOLDER = 2, SHOT = 3, PAGES = 4, TREE = 5, AGAIN = 6; private static final int FREED = 77, SETSOUT = 78, SETSIN = 79; private static String setsText; private static JSONObject clip;
    /** Files chosen on the phone, by id: the UI never sees or sends raw URIs. */
    private static final Map<Integer, JSONObject> picked = new ConcurrentHashMap<Integer, JSONObject>();
    private static int nextPick = 1;

    private WebView web;
    private android.widget.FrameLayout root;
    private volatile String insets = "[0,0]";
    private Store store;
    private boolean ready; private volatile boolean dead; private static long goneAt;
    private volatile Ssh ssh; private volatile Tty inside;
    /** One terminal at a time: what was open is closed. */
    private void hush() { Ssh s = ssh; Tty i = inside; ssh = null; inside = null; if (s != null) s.close(); if (i != null) i.close(); }
    private volatile Semaphore ttyRoom;
    private ConnectivityManager.NetworkCallback net, below;
    private static String text(java.io.InputStream i) throws java.io.IOException { try { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); return o.toString("UTF-8"); } finally { i.close(); } }
    private long lookedAt;
    private final List<Integer> incoming = new ArrayList<Integer>();
    private JSONObject jump;
    private String startTab = "";
    private final ExecutorService pool = Executors.newCachedThreadPool(); private Scene scene; private Peek peek; private volatile int peekNo;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        Transfers.ui = this; Transfers.load(this); for (Uri u : Backup.MEDIA) getContentResolver().registerContentObserver(u, true, gallery);
        final Context app = getApplicationContext(); new Thread() { public void run() { OpenProvider.sweep(app); for (String k : new String[] { "tiles", "thumbs", "full" }) wipe(new File(app.getCacheDir(), k), System.currentTimeMillis() - (k.equals("full") ? 2L : 30L) * 86400000L); } }.start();
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setTextZoom(Math.round(100 * getResources().getConfiguration().fontScale));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setBackgroundColor(dark() ? 0xFF0C1A20 : 0xFFEDF1F2);
        web.addJavascriptInterface(new Bridge(), "polkaNative");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String u) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return serve(r.getUrl()); }
            /** Android may take the page away to free memory. Unless told otherwise it ends the whole app then, with the transfers and the music. API 26. */
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { dead = true; ready = false; peek.close(); scene.close(); long t = SystemClock.elapsedRealtime(); boolean again = goneAt == 0 || t - goneAt > 10000; goneAt = t; root.removeView(web); if (again) recreate(); else finish(); return true; }
        });
        root = new android.widget.FrameLayout(this); root.addView(web);
        scene = new Scene(root); final Scene sc = scene; Cams.eyes = new Cams.Eyes() { public Cams.Eye make() { return new Sight(sc); } };
        peek = new Peek(root, new Peek.Say() { public void say(String j) { emit("peek", j); } });
        setContentView(root);
        look(!dark());
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                float d = getResources().getDisplayMetrics().density; int b = i.getSystemWindowInsetBottom();
                boolean keys = b > 140 * d; // the page draws under the bars, but must end above the keyboard
                root.setPadding(i.getSystemWindowInsetLeft(), 0, i.getSystemWindowInsetRight(), keys ? b : 0);
                insets = "[" + Math.round(i.getSystemWindowInsetTop() / d) + "," + (keys ? 0 : Math.round(b / d)) + "]";
                emit("insets", insets); return i.consumeSystemWindowInsets();
            }
        });
        web.loadUrl(ORIGIN + "index.html");
        if (b == null) take(getIntent());
        net = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { moved(); }
            @Override public void onLost(Network n) { moved(); }
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { if (!Links.mark(MainActivity.this).equals(on)) moved(); }
        };
        below = new ConnectivityManager.NetworkCallback() { @Override public void onAvailable(Network n) { look(); } @Override public void onLost(Network n) { look(); } private void look() { if (!Links.mark(MainActivity.this).equals(on)) moved(); } };
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE); on = Links.mark(this);
        // Follows the network in use: Wi-Fi may linger for half a minute after the phone has gone over to mobile data.
        try { ConnectivityManager.class.getMethod("registerDefaultNetworkCallback", ConnectivityManager.NetworkCallback.class).invoke(cm, net); }
        catch (Exception e) { cm.registerNetworkCallback(new NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), net); }
        try { cm.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), below); } catch (RuntimeException e) { below = null; } // what lies under a VPN
        route1();
    }
    @Override protected void onResume() {
        super.onResume(); looksee(); if (askNow) { askNow = false; unlock(); } // once per return: after a refusal the button is there
        if (!on.equals(Links.mark(this))) moved(); else if (SystemClock.elapsedRealtime() - lookedAt > 20000) route1();
    }
    private void looksee() { try { pool.execute(new Runnable() { public void run() { Edits.check(getApplicationContext()); } }); } catch (RejectedExecutionException e) { } }
    private volatile String on = ""; private final AtomicInteger moves = new AtomicInteger();
    private void route1() { try { pool.execute(new Runnable() { public void run() { route(); } }); } catch (RejectedExecutionException e) { } }
    /** The phone may have changed networks: find the right address, let the page load again, give up what is stuck on the old one. */
    private void moved() {
        final int my = moves.incrementAndGet();
        try { pool.execute(new Runnable() { public void run() {
            try { Thread.sleep(300); if (my != moves.get()) return; // events come in bunches
                String now = Links.mark(MainActivity.this); for (int i = 0; now.equals(on); i++) { if (i > 2) { route(); return; } Thread.sleep(1000); if (my != moves.get()) return; now = Links.mark(MainActivity.this); } on = now; Seeker.note("\u0441\u0435\u0442\u044c: " + Links.say(MainActivity.this)); // the system may be a moment late itself
                Syno s; try { s = need(); } catch (IOException e) { return; }
                List<HttpURLConnection> old = s.underWay(); s.fresh(); route(); Cams.Live.moved(); emit("net", String.valueOf(!now.equals("null"))); if (!now.equals("null")) Transfers.revive(getApplicationContext());
                Thread.sleep(6000); s.drop(old);
            } catch (InterruptedException e) { }
        } }); } catch (RejectedExecutionException e) { }
    }
    /** Chooses between the home and the outside address and tells the page. */
    private void route() {
        lookedAt = SystemClock.elapsedRealtime(); Cams.thrift = Links.metered(this); Syno s;
        try { s = need(); } catch (IOException e) { return; }
        try { s.checkHome(); } catch (IOException e) { /* not at home */ }
        sure(s); told = ""; tell(s);
    }
    /** While the app is on the screen it looks every few seconds whether the phone is connected as before and the way to the NAS is the best one, and does something about it if not. Events of the system alone are not enough: some phones deliver them late or not at all. */
    private final Seeker seeker = new Seeker(); private final AtomicInteger guards = new AtomicInteger();
    private void guard() {
        final int no = guards.incrementAndGet(); Thread t = new Thread("way to the NAS") { public void run() { try { while (no == guards.get() && !isDestroyed()) { Thread.sleep(2500); if (no != guards.get()) return; String m = Links.mark(MainActivity.this); if (!m.equals(on)) { moved(); Thread.sleep(1500); continue; } if (m.equals("null") || mobile()) continue;
            Syno s; try { s = need(); } catch (IOException e) { continue; } tell(s); boolean best = s.hasHome() ? s.atHome() : !s.relayed(); if (!seeker.due(m, best, SystemClock.elapsedRealtime())) continue; boolean won = false; String why = "";
            if (s.hasHome()) try { s.checkHome(); won = s.atHome(); } catch (IOException e) { why = Errors.of(e).replaceAll("cert:.*", "cert"); } if (!won && s.relayed()) try { won = s.better(); } catch (IOException e) { why += " " + Errors.of(e).replaceAll("cert:.*", "cert"); }
            Seeker.note(won ? "\u043d\u0430\u0448\u043b\u0438: " + s.via() : "\u0438\u0449\u0435\u043c, \u043d\u0435\u0442: " + why.trim()); if (!won) continue; sure(s); told = ""; tell(s); Cams.Live.moved(); } } catch (InterruptedException e) { } } }; t.setDaemon(true); t.start();
    }
    private boolean mobile() { return Links.mobile(this); }
    private void sure(Syno s) { String id = store.currentId(); JSONObject o = s.proved() ? store.find(id) : null; if (o != null && !o.optBoolean("homeSure")) try { store.set(id, "homeSure", true); } catch (JSONException e) { } }
    private final AtomicBoolean looking = new AtomicBoolean(); private volatile String told = "";
    /** Lets the page know which way the requests go now. */
    private void tell(Syno s) { String v = s.via(); if (!v.equals(told)) { told = v; Seeker.note("\u043f\u0443\u0442\u044c: " + v); emit("route", JSONObject.quote(v)); } }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); take(i); }
    /** A picture was taken, deleted or finished by the camera while Polka is open. */
    private final android.database.ContentObserver gallery = new android.database.ContentObserver(new Handler(Looper.getMainLooper())) {
        private final Handler h = new Handler(Looper.getMainLooper()); private final Runnable say = new Runnable() { public void run() { emit("gallery", "1"); } };
        @Override public void onChange(boolean self) { h.removeCallbacks(say); h.postDelayed(say, 1200); }
    };
    @Override protected void onDestroy() { if (Transfers.ui == this) Doing.gone(getApplicationContext()); if (Transfers.ui == this) Transfers.ui = null; ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(net); if (below != null) ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(below); getContentResolver().unregisterContentObserver(gallery); new Thread("hush") { public void run() { hush(); } }.start(); pool.shutdown(); peek.close(); scene.close(); web.destroy(); super.onDestroy(); }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c); respeak();
        web.getSettings().setTextZoom(Math.round(100 * c.fontScale));
        emit("dark", String.valueOf(dark()));
    }
    /** The bar with "Copy" over marked text. Android leaves it on the screen when the text itself is gone. */
    private ActionMode mark;
    @Override public void onActionModeStarted(ActionMode m) { super.onActionModeStarted(m); mark = m; emit("marked", "true"); }
    @Override public void onActionModeFinished(ActionMode m) { super.onActionModeFinished(m); if (mark == m) { mark = null; emit("marked", "false"); } }
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.__polka?window.__polka.back():false", new ValueCallback<String>() {
            public void onReceiveValue(String v) { if (!"true".equals(v)) moveTaskToBack(true); }
        });
    }
    private boolean dark() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    /** Draw under transparent system bars; icons are dark on a light page. 0x2000 and 0x10 are the light-bar flags. */
    private void look(boolean light) {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | (light ? 0x2010 : 0));
    }
    private static void wipe(File dir, long before) {
        File[] l = dir.listFiles(); if (l == null) return;
        for (File f : l) { if (f.isDirectory()) wipe(f, before); if (f.lastModified() < before) f.delete(); }
    }

    // ---- native to UI

    private void js(final String code) {
        runOnUiThread(new Runnable() { public void run() { if (!dead && !isDestroyed()) web.evaluateJavascript(code, null); } });
    }
    /** While the page is out of sight the system slows its clock down, so the steps of a work are timed from here. */
    private boolean pulsing; private final Handler heart = new Handler(Looper.getMainLooper());
    private void pulse() { if (pulsing) return; pulsing = true; heart.postDelayed(new Runnable() { public void run() { if (!Doing.on || isDestroyed()) { pulsing = false; return; } emit("beat", "null"); heart.postDelayed(this, 1000); } }, 1000); }
    private void emit(String name, String json) { if (ready) js("__polka.ev(" + JSONObject.quote(name) + "," + json + ")"); }
    private void reply(int id, boolean ok, String json) { js("__polka.res(" + id + "," + ok + "," + json + ")"); }
    @Override public void music(String what) { emit("music", what == null ? MusicService.json() : JSONObject.quote(what)); }
    @Override public void changed() { try { emit("transfers", Transfers.json().toString()); emit("backup", Backup.json(this).toString()); emit("offline", Offline.json(this).toString()); emit("free", Free.json().toString()); emit("pairs", Pairs.json(this).toString()); } catch (JSONException e) { } }
    @Override public void ready(Transfers.T t) {
        try { emit("done", t.json().toString()); } catch (JSONException e) { }
        if (t.result != null && hasWindowFocus()) launch(t);
    }
    private void launch(Transfers.T t) {
        Uri u = OpenProvider.uri(this, t.result); String m = OpenProvider.mime(t.result.getName());
        Intent i;
        if (t.kind.equals("share")) {
            i = new Intent(Intent.ACTION_SEND).setType(m).putExtra(Intent.EXTRA_STREAM, u);
            i.setClipData(ClipData.newRawUri("", u));
            i = Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null);
        } else if (t.kind.equals("edit")) {
            i = new Intent(Intent.ACTION_EDIT).setDataAndType(u, m).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); try { startActivity(i); return; } catch (ActivityNotFoundException e) { i.setAction(Intent.ACTION_VIEW); } // most office apps edit what they are given to view
        } else i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, m);
        try { startActivity(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
        catch (ActivityNotFoundException e) { emit("noapp", JSONObject.quote(t.name)); }
    }

    // ---- UI to native

    private final class Bridge {
        @JavascriptInterface public void call(final int id, final String method, final String args) {
            pool.execute(new Runnable() { public void run() {
                try {
                    reply(id, true, ToPage.json(handle(method, new JSONObject(args))));
                } catch (Throwable e) { reply(id, false, JSONObject.quote(Errors.of(e))); }
            } });
        }
    }

    private Object handle(String m, JSONObject a) throws Exception {
        switch (m) {
            case "boot": {
                Doing.gone(getApplicationContext()); // a page that has just come up leads no work
                JSONObject o = new JSONObject().put("dark", dark()).put("transfers", Transfers.json()).put("tab", startTab).put("limit", Transfers.limit(this, new JSONObject())).put("players", Films.list(this));
                o.put("list", store.open()).put("current", store.currentId()).put("insets", new JSONArray(insets)).put("backup", Backup.json(this)).put("watch", WatchJob.json(this)).put("offline", Offline.json(this)).put("app", appState()).put("news", Fresh.json(this)).put("music", new JSONTokener(MusicService.json()).nextValue()).put("free", Free.json()).put("pairs", Pairs.json(this)).put("contacts", Contacts.json(this)).put("hinge", getPackageManager().hasSystemFeature("android.hardware.sensor.hinge_angle"));
                synchronized (incoming) { if (clip != null) o.put("clip", clip); clip = null; if (jump != null) o.put("jump", jump); jump = null; }
                synchronized (scanned) { o.put("scanned", new JSONArray(scanned)); scanned.clear(); }
                synchronized (incoming) { o.put("incoming", describe(incoming)); incoming.clear(); ready = true; }
                pool.execute(new Runnable() { public void run() { route(); } });
                return o;
            }
            case "login": {
                store.login(a.getString("url"), a.getString("user"), a.getString("pass"), a.optString("otp", ""), a.optBoolean("remember"), a.isNull("pin") ? null : a.getString("pin"));
                DocsProvider.changed(this); Transfers.signed(this, store.currentId()); looksee();
                return state();
            }
            case "anyPort": { JSONArray l = a.getJSONArray("ports"); int[] n = new int[l.length()]; for (int i = 0; i < n.length; i++) n[i] = l.getInt(i); return Any.port(a.getString("host"), n); } // ANY
            case "anyDo": { Syno s = need(); if (!(s instanceof Any)) throw new Syno.ApiError(102, "SSH"); return AnyOps.run((Any) s, a); } // ANY
            case "anyMay": store.sudo(store.currentId(), a.getBoolean("on")); return state(); // ANY
            case "pveDo": { Syno s = store.syno(a.getString("nas")); if (!(s instanceof Pve)) throw new Syno.ApiError(102, "PVE"); return ((Pve) s).run(a); } // ANY
            case "pveScreen": { // ANY: the screen or the console of a machine. False: this sign-in cannot open it, the browser can
                String id = a.getString("nas"), node = a.getString("node"), vm = a.getString("id"); boolean ct = a.getString("kind").equals("lxc"); Syno s = store.syno(id); if (!(s instanceof Pve) || !node.matches("[A-Za-z0-9-]{1,63}") || !vm.matches("\\d{3,9}")) throw new Syno.ApiError(102, "PVE");
                if (!((Pve) s).shows()) return false; ((Pve) s).fit(); final Intent i = new Intent(this, DsmActivity.class).putExtra("nas", id).putExtra("title", a.optString("title")).putExtra("pve", "console=" + (ct ? "lxc&xtermjs=1" : "kvm&novnc=1") + "&vmid=" + vm + "&vmname=" + java.net.URLEncoder.encode(a.optString("title"), "UTF-8") + "&node=" + node + "&resize=scale");
                runOnUiThread(new Runnable() { public void run() { startActivity(i); } }); return true; }
            case "pveLogin": { String host = a.getString("host"); store.pve(Pve.MARK + (host.indexOf(':') >= 0 ? "[" + host + "]" : host) + ":" + a.getInt("port"), a.getString("user"), a.has("from") ? store.passOf(a.getString("from")) : a.getString("pass"), a.isNull("pin") ? null : a.getString("pin"), a.optBoolean("remember")); DocsProvider.changed(this); Transfers.signed(this, store.currentId()); return state(); } // ANY
            case "anyLogin": { // ANY
                String host = a.getString("host"), key = a.isNull("trust") ? null : a.getString("trust");
                try { store.any(Any.MARK + (host.indexOf(':') >= 0 ? "[" + host + "]" : host) + ":" + a.getInt("port"), a.getString("user"), a.getString("pass"), key, a.optString("at"), a.optString("sys"), a.optBoolean("remember")); }
                catch (IOException e) { String s = Errors.of(e); if (s.startsWith("anykey:") || s.startsWith("anychanged:")) return new JSONObject().put("need", s.startsWith("anykey:") ? "key" : "changed").put("fp", s.substring(s.indexOf(':') + 1)); throw e; }
                DocsProvider.changed(this); Transfers.signed(this, store.currentId()); looksee(); return state();
            }
            case "switch": store.current(a.getString("id")); pool.execute(new Runnable() { public void run() { route(); } }); return state();
            case "name": for (Iterator<String> i = a.keys(); i.hasNext(); ) { String k = i.next(); if (k.equals("name") || k.equals("model") || k.equals("macs") || k.equals("wol")) store.set(a.getString("id"), k, a.get(k)); } return state();
            case "leave": { String id = a.getString("id"); int n = 0, k = 0; JSONArray l = Pairs.list(this); for (int i = 0; i < l.length(); i++) if (id.equals(l.optJSONObject(i).optString("nas"))) n++; l = Offline.list(this); for (int i = 0; i < l.length(); i++) if (id.equals(l.optJSONObject(i).optString("nas"))) k++; JSONObject no = store.find(id), cb = Contacts.json(this); return new JSONObject().put("photos", id.equals(Backup.prefs(this).getString("nas", "")) && Backup.prefs(this).getBoolean("on", false)).put("contacts", id.equals(cb.optString("nas")) && cb.optBoolean("on")).put("ssh", store.ownKey(id) != null).put("qbit", no != null && no.has("qb")).put("immich", no != null && no.has("im")).put("arr", no == null || no.optJSONArray("arr") == null ? 0 : no.optJSONArray("arr").length()).put("pairs", n).put("offline", k).put("edits", Edits.waiting(this, id)).put("transfers", Transfers.left(id)); }
            case "remove": case "logout": {
                String id = a.getString("id");
                if (id.equals(Backup.prefs(this).getString("nas", "")) && Backup.prefs(this).getBoolean("on", false)) Backup.configure(this, Backup.json(this).put("on", false), id);
                Offline.remove(this, id, null); Contacts.forget(this, id); Pairs.forget(this, id); Motion.forget(this, id); Past.file(getFilesDir(), id).delete(); Said.forget(Said.file(getFilesDir(), id)); Loader.forget(this, id);
                if (store.ownKey(id) != null) { final String n = id; final int port = a.optInt("port", 22); final Context c = getApplicationContext(); Thread t = new Thread() { public void run() { try { Shade.key(c, n, "drop", port, null, null); } catch (Exception e) { /* its line stays there, without the key it opens nothing */ } } }; t.start(); try { t.join(6000); } catch (InterruptedException e) { } } // takes the line of this phone off the NAS while it still can
                Syno s = store.forget(id); final Syno gone = s; runOnUiThread(new Runnable() { public void run() { if (gone != null && !MusicService.list.isEmpty() && MusicService.list.get(0).api == gone) MusicService.command("stop", 0); } }); if (m.equals("remove")) { store.remove(id); WatchJob.forget(this, id); }
                DocsProvider.changed(this); StatusWidget.draw(this);
                if (!Transfers.needs("/open/")) wipe(OpenProvider.root(this), Long.MAX_VALUE); wipe(new File(getCacheDir(), "full"), Long.MAX_VALUE); Cams.forget(); if (s != null) { Stream.drop(s); Cast.stop(); s.logout(); }
                return state();
            }
            case "has": return new JSONObject().put("yes", need().has(a.getString("api"))).put("max", need().max(a.getString("api"), a.optInt("want")));
            case "thumbTest": {
                File dir = new File(getCacheDir(), "thumbs"); String space = a.isNull("space") ? null : a.getString("space");
                return new JSONObject().put("bytes", Thumbs.get(need(), dir, space, a.getString("size"), a.getString("key"), a.getString("id")).length());
            }
            case "verify": check(); return null; // the finger of the owner, without changing anything
            case "phoneInfo": return Pics.about(getApplicationContext(), a.getLong("id"), a.getBoolean("video"));
            case "phoneDo": { boolean v = a.getBoolean("video"); Uri u = Pics.media(a.getLong("id"), v); String t = getContentResolver().getType(u); if (t == null) t = v ? "video/*" : "image/*"; Intent i = a.getString("how").equals("share") ? new Intent(Intent.ACTION_SEND).setType(t).putExtra(Intent.EXTRA_STREAM, u) : new Intent(Intent.ACTION_VIEW).setDataAndType(u, t); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.setClipData(ClipData.newRawUri("", u)); final Intent go = a.getString("how").equals("share") ? Intent.createChooser(i, null) : i; runOnUiThread(new Runnable() { public void run() { try { startActivity(go); } catch (ActivityNotFoundException e) { emit("noapp", Say.t("\"снимок\"")); } } }); return null; }
            case "phonePick": { JSONArray l = a.getJSONArray("items"); List<Integer> ids = new ArrayList<Integer>(); for (int i = 0; i < l.length(); i++) add(Pics.media(l.getJSONArray(i).getLong(0), l.getJSONArray(i).getBoolean(1)), ids); return describe(ids); }
            case "lock": { // turned on and off only after the check itself has passed
                final boolean on = a.getBoolean("on"); check();
                app().edit().putBoolean("lock", on).commit(); unlocked = true;
                runOnUiThread(new Runnable() { public void run() { secure(); } }); return appState();
            }
            case "docsTest": { Cursor c = getContentResolver().query(DocumentsContract.buildRootsUri(DocsProvider.AUTH), null, null, null, null); if (c == null) return 0; try { return c.getCount(); } finally { c.close(); } }
            case "lang": { // the page is made anew in the other language; transfers and music are in services and go on
                String l = a.getString("is"); if (l.length() > 0 && !l.equals(Say.OWN) && !App.have(this).contains(l)) throw new IOException("lang");
                App.choose(getApplicationContext(), l); runOnUiThread(new Runnable() { public void run() { respeak(); } }); return null;
            }
            case "docsOpen": { // the window of Android itself: file managers of the makers of phones do not show folders of other apps
                final String id = store.currentId(); final Uri at = DocumentsContract.buildDocumentUri(DocsProvider.AUTH, id + "|");
                final Intent[] ways = { new Intent(Intent.ACTION_VIEW).setDataAndType(DocumentsContract.buildRootUri(DocsProvider.AUTH, id), "vnd.android.document/root").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION), new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra("android.provider.extra.INITIAL_URI", at) };
                runOnUiThread(new Runnable() { public void run() { for (Intent i : ways) try { startActivity(i); return; } catch (RuntimeException e) { /* this phone has no such window: the next way */ } emit("nodocs", "null"); } }); return null;
            }
            case "news": Fresh.set(this, a.getBoolean("on"), a.optBoolean("push")); if (a.optBoolean("push")) askNotes(); return Fresh.json(this);
            case "newsLook": Fresh.schedule(this); Fresh.look(this, a.optBoolean("force") ? 0 : Math.max(10, a.optInt("gap", 1800)) * 1000L); return Fresh.json(this);
            case "threats": { // look: the person has agreed to take the list from GitHub
                java.io.File f = new java.io.File(getFilesDir(), "threats.json"); if (a.optBoolean("look")) { String got = Threats.ask().toString(); java.io.File t = new java.io.File(getFilesDir(), "threats.tmp"); java.io.FileOutputStream o = new java.io.FileOutputStream(t); try { o.write(got.getBytes("UTF-8")); } finally { o.close(); } if (!t.renameTo(f)) throw new java.io.IOException("BADLIST"); }
                return Threats.newer(text(getAssets().open("threats.json")), f.isFile() && f.length() <= Threats.MAX * 2 ? text(new java.io.FileInputStream(f)) : null); }
            case "outside": { ConnectivityManager.NetworkCallback[] hold = new ConnectivityManager.NetworkCallback[1]; try { return Outside.look(Links.cell(this, hold, 12000).getSocketFactory(), a.getString("ip"), a.getJSONArray("ports")); } finally { Links.drop(this, hold[0]); } }
            case "newsSeen": Fresh.seen(this, a.getString("ver")); return null;
            case "said": return Said.read(Said.file(getFilesDir(), store.currentId()));
            case "saidClear": Said.forget(Said.file(getFilesDir(), store.currentId())); return null;
            case "story": { Syno s = need(); IOException e = s.homeFault(); return s.story() + (e == null ? "" : ", дом: " + Errors.of(e).replaceAll("^cert:.*", "cert")); }
            case "docs": if (a.getBoolean("on") && app().getBoolean("lock", false)) check(); app().edit().putBoolean("docs", a.getBoolean("on")).commit(); DocsProvider.changed(this); return appState();
            case "offAdd": Offline.add(this, store.currentId(), a.getString("path")); askNotes(); Offline.inApp(getApplicationContext()); return Offline.json(this);
            case "offRemove": Offline.remove(this, store.currentId(), a.getString("path")); return Offline.json(this);
            case "offSync": Offline.inApp(getApplicationContext()); return Offline.json(this);
            case "offStop": Offline.stop = true; return null;
            case "offList": return Offline.browse(this, store.currentId(), a.getString("path"));
            case "offOpen": {
                File f = Offline.local(this, store.currentId(), a.getString("path")); if (f == null || !f.isFile()) throw new FileNotFoundException();
                final Transfers.T t = new Transfers.T(); t.kind = a.getString("how"); t.name = f.getName(); t.result = f;
                runOnUiThread(new Runnable() { public void run() { launch(t); } }); return null;
            }
            case "scanShoot": {
                final File f = new File(OpenProvider.scans(this), UUID.randomUUID() + ".shot"); f.getParentFile().mkdirs(); f.createNewFile(); app().edit().putString("shot", f.getName()).commit();
                Uri u = OpenProvider.uri(this, f); final Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); i.setClipData(ClipData.newRawUri("", u));
                runOnUiThread(new Runnable() { public void run() { try { startActivityForResult(i, SHOT); } catch (ActivityNotFoundException e) { emit("nocamera", "null"); } } }); return null;
            }
            case "scanPick": pick("pages"); return null;
            case "scanDrop": new File(OpenProvider.scans(this), new File(a.getString("id")).getName()).delete(); return null;
            case "scanSave": {
                JSONArray l = a.getJSONArray("pages"); List<Scan.Page> pages = new ArrayList<Scan.Page>();
                for (int i = 0; i < l.length(); i++) { Scan.Page p = new Scan.Page(); Bitmap b = flat(l.getJSONObject(i).getString("id"), l.getJSONObject(i).getJSONArray("corners"), l.getJSONObject(i).getString("mode"), 2200); p.w = b.getWidth(); p.h = b.getHeight(); p.jpeg = jpeg(b, "bw".equals(l.getJSONObject(i).getString("mode")) ? 60 : 78); b.recycle(); pages.add(p); }
                File f = new File(new File(OpenProvider.out(this), String.valueOf(System.nanoTime())), Transfers.clean(a.getString("name"))); f.getParentFile().mkdirs();
                OutputStream o = new BufferedOutputStream(new FileOutputStream(f)); try { Scan.pdf(pages, o); } finally { o.close(); }
                for (int i = 0; i < l.length(); i++) new File(OpenProvider.scans(this), new File(l.getJSONObject(i).getString("id")).getName()).delete();
                List<Integer> ids = new ArrayList<Integer>(); put(OpenProvider.uri(this, f), f.getName(), "", f.length(), System.currentTimeMillis(), "application/pdf", ids); return describe(ids);
            }
            case "watch": {
                WatchJob.configure(this, a); if (a.optBoolean("on")) askNotes();
                return WatchJob.json(this);
            }
            case "textGet": {
                Syno s = need(); String p = a.getString("path"); long mt = Edits.mtime(s, p); final ByteArrayOutputStream o = new ByteArrayOutputStream();
                s.download(p, o, new Syno.Progress() { public void at(long d) throws IOException { if (d > 2000000) throw new IOException("BIGTEXT"); } }); return Text.read(o.toByteArray()).put("mtime", mt);
            }
            case "textPut": { // mtime: what the file was like when it was opened; 0 for a new file, -1 to write over anything
                Syno s = need(); String p = a.getString("path"); long mt = a.getLong("mtime"); final byte[] b = Text.write(a.getString("text"), a.getString("enc"), a.optBoolean("bom"), a.optBoolean("crlf"));
                if (mt >= 0) { long is = 0; try { is = Edits.mtime(s, p); } catch (Syno.ApiError e) { if (e.code != 408) throw e; if (mt > 0) is = mt; } if (is != mt) { if (is > 0 && s.same(p, Twin.md5(new Syno.Source() { public InputStream open() { return new ByteArrayInputStream(b); } }, b.length, new Syno.Progress() { public void at(long d) { } }))) return new JSONObject().put("mtime", is); throw new IOException("CLASH"); } }
                int cut = p.lastIndexOf('/'); s.upload(p.substring(0, cut), p.substring(cut + 1), b.length, 0, true, new Syno.Source() { public InputStream open() { return new ByteArrayInputStream(b); } }, new Syno.Progress() { public void at(long d) { } }); return new JSONObject().put("mtime", Edits.mtime(s, p));
            }
            case "music": {
                JSONArray l = a.getJSONArray("items"); final List<MusicService.Track> t = new ArrayList<MusicService.Track>(); Syno s = need(); for (int i = 0; i < l.length(); i++) { MusicService.Track x = new MusicService.Track(); x.api = s; x.path = l.getJSONObject(i).getString("path"); x.name = l.getJSONObject(i).getString("name"); t.add(x); }
                final int from = a.getInt("at"); final boolean mix = a.optBoolean("shuffle"); askNotes(); runOnUiThread(new Runnable() { public void run() { MusicService.start(getApplicationContext(), t, from, mix); } }); return null;
            }
            case "musicDo": { final String c = a.getString("cmd"); final int v = a.optInt("v"); runOnUiThread(new Runnable() { public void run() { MusicService.command(c, v); } }); return null; }
            case "musicList": { final JSONArray o = new JSONArray(); final CountDownLatch w = new CountDownLatch(1); runOnUiThread(new Runnable() { public void run() { for (MusicService.Track t : MusicService.list) o.put(Mix.label(t.name)); w.countDown(); } }); w.await(3, TimeUnit.SECONDS); return o; }
            case "pin": { // a shortcut on the home screen
                Object sm = getSystemService("shortcut"); Class<?> C = Class.forName("android.content.pm.ShortcutInfo"), M = sm.getClass(); if (!Boolean.TRUE.equals(M.getMethod("isRequestPinShortcutSupported").invoke(sm))) return false;
                return M.getMethod("requestPinShortcut", C, android.content.IntentSender.class).invoke(sm, shortcut(a), null);
            }
            case "pins": { // the list under a long press on the app icon
                Object sm = getSystemService("shortcut"); JSONArray l = a.getJSONArray("items"); List<Object> s = new ArrayList<Object>(); for (int i = 0; i < l.length() && i < 4; i++) s.add(shortcut(l.getJSONObject(i))); sm.getClass().getMethod("setDynamicShortcuts", List.class).invoke(sm, s); return null;
            }
            case "players": return Films.list(this);
            case "live": return Status.live(this);
            case "liveDemo": askNotes(); Status.demo(this); return null;
            case "liveOpen": runOnUiThread(new Runnable() { public void run() { Status.settings(MainActivity.this); } }); return null;
            case "watchNow": { JSONObject r = WatchJob.now(this); return r.put("found", r.getInt("found") + Herald.sweep(this)); }
            case "insideProbe": return Inside.probe(need());
            case "inside": { // a console in a container, through DSM itself
                hush(); final Semaphore room = new Semaphore(8); ttyRoom = room;
                Ssh.Out to = new Ssh.Out() {
                    public void text(String t) throws InterruptedException { room.tryAcquire(5, TimeUnit.SECONDS); emit("tty", JSONObject.quote(t)); }
                    public void closed(String why) { if (ttyRoom == room) emit("ttyEnd", JSONObject.quote(why)); }
                };
                if (a.has("pve")) { Syno s = store.syno(a.getJSONObject("pve").getString("nas")); if (!(s instanceof Pve)) throw new Syno.ApiError(102, "PVE"); inside = ((Pve) s).console(a.getJSONObject("pve"), a.getInt("cols"), a.getInt("rows"), to); } // ANY
                else inside = new Inside(need(), a.getString("name"), a.getInt("cols"), a.getInt("rows"), to);
                return null;
            }
            case "ssh": {
                hush();
                Syno s = need(); if (s.relayed()) throw new IOException("QUICK ssh"); String id = store.currentId(); JSONObject o = store.find(id); final Semaphore room = new Semaphore(8); ttyRoom = room;
                String known = a.isNull("trust") ? o.optString("sshKey", null) : a.getString("trust"), pw = a.isNull("pass") ? store.password(id) : a.getString("pass");
                Own key = store.ownKey(id); if (pw == null && key == null) return new JSONObject().put("need", "pass");
                try {
                    ssh = new Ssh(Ssh.pick(s.hosts(), a.getInt("port"), known), a.getInt("port"), o.getString("user"), pw, key, known, a.getInt("cols"), a.getInt("rows"), new Ssh.Out() {
                        public void text(String t) throws InterruptedException { room.tryAcquire(5, TimeUnit.SECONDS); emit("tty", JSONObject.quote(t)); } // waits until the page has drawn enough
                        public void closed(String why) { if (ttyRoom == room) emit("ttyEnd", JSONObject.quote(why)); }
                    });
                } catch (Ssh.KeyError e) { return new JSONObject().put("need", e.changed ? "changed" : "key").put("fp", e.fp).put("type", e.type); }
                catch (Ssh.AuthError e) { return new JSONObject().put("need", "pass").put("wrong", pw != null); }
                if (!a.isNull("trust")) store.set(id, "sshKey", a.getString("trust"));
                return new JSONObject();
            }
            case "sshProbe": { Syno s = need(); if (s.relayed()) throw new IOException("QUICK ssh"); final String kept = store.find(store.currentId()).optString("sshKey", ""); return Ssh.probe(Ssh.pick(s.hosts(), a.getInt("port"), kept), a.getInt("port")); }
            case "ttyIn": { Ssh t = ssh; Tty i = inside; if (i != null) i.write(a.getString("s")); else if (t != null) t.write(a.getString("s")); return null; }
            case "ttyAck": { Semaphore r = ttyRoom; if (r != null) r.release(); return null; }
            case "ttySize": { Ssh t = ssh; Tty i = inside; if (i != null) i.size(a.getInt("cols"), a.getInt("rows")); else if (t != null) t.size(a.getInt("cols"), a.getInt("rows")); return null; }
            case "sshEnd": { ttyRoom = null; hush(); return null; }
            case "home": { // a new home address: kept only if it answers as the same NAS
                Syno s = need(); String id = store.currentId(), url = a.isNull("url") ? null : a.getString("url"), pin = a.isNull("pin") ? null : a.getString("pin"), old = store.find(id).optString("home", null), oldPin = store.find(id).optString("homePin", null);
                s.home(url, pin);
                try { s.checkHome(); } catch (IOException e) { s.home(old, oldPin); throw e; }
                store.home(id, url, pin); route(); return state().put("sure", s.proved());
            }
            case "main": { // another main address: kept only if the same NAS answers there. Folders that are kept in step hang on this entry, another NAS in its place could cost files.
                String id = store.currentId(), url = a.getString("url"), pin = a.isNull("pin") ? null : a.getString("pin"); Syno was = need(); JSONObject me = store.find(id); JSONArray l = store.list(); for (int i = 0; i < l.length(); i++) { JSONObject x = l.getJSONObject(i); if (!x.optString("id").equals(id) && x.optString("url").equals(url) && x.optString("user").equals(me.optString("user"))) throw new IOException("MAINDUP"); }
                Syno s = was.twin(url, pin); s.login(a.optString("otp", "")); boolean ok = false; try { if (!Syno.same(was, s)) throw new IOException("MAINOTHER"); ok = true; } catch (IOException e) { if ("MAINOTHER".equals(e.getMessage())) throw e; if (!a.optBoolean("force")) throw new IOException("MAINBLIND"); ok = true; } finally { if (!ok) s.logout(); }
                s.adopt(was); store.main(id, url, pin, s); Transfers.signed(this, id); DocsProvider.changed(this); route(); return state();
            }
            case "quick": { // a QuickConnect ID as a reserve: kept only if the NAS is found through it
                String id = store.currentId(), q = a.isNull("id") ? null : Quick.id(a.getString("id")), was = store.find(id).optString("qc", null); Syno s = need(); if (!a.isNull("id") && q == null) throw new IOException("QUICK noid");
                s.quick(q); boolean relay = false; if (q != null) try { relay = s.seekNow(); } catch (IOException e) { s.quick(was); throw e; }
                store.quick(id, q); tell(s); return state().put("relay", relay);
            }
            case "links": return Links.say(this) + ". " + Seeker.story();
            case "reroute": { route(); return need().via(); }
            case "alive": return Lan.alive(a.getString("url"));
            case "look": return Where.look(a.getString("url"));
            case "where": return Where.find(a.getString("host"), 5001, 443);
            case "scan": { List<String> l = Lan.scan(); return new JSONArray(l); }
            case "wake": return Wol.send(this, Wol.list(a.getJSONArray("macs"))); case "nasUp": return store.syno(a.getString("id")).alive();
            case "peekOff": { final int n = a.getInt("id"); synchronized (this) { if (n != peekNo) return null; Stream.unpeek(); } runOnUiThread(new Runnable() { public void run() { if (n == peekNo) peek.close(); } }); return null; } // a late goodbye must not close the next one
            case "peekDo": { final String d = a.getString("do"); final int to = a.optInt("to"), no = a.optInt("n"); runOnUiThread(new Runnable() { public void run() { peek.act(no, d, to); } }); return null; }
            case "sceneOpen": { final int n = a.getInt("id"); runOnUiThread(new Runnable() { public void run() { if (!isDestroyed()) scene.open(n); } }); return null; }
            case "sceneOff": { final int n = a.getInt("id"); runOnUiThread(new Runnable() { public void run() { scene.close(n); } }); return null; }
            case "sceneAt": { final int n = a.getInt("id"), no = a.optInt("n"); JSONArray l = a.getJSONArray("r"); final int[] to = new int[12]; for (int i = 0; i < 12; i++) to[i] = l.getInt(i); runOnUiThread(new Runnable() { public void run() { scene.move(n, no, to); } }); return null; }
            case "peekAt": { final int n = a.getInt("id"), no = a.optInt("n"); JSONArray l = a.getJSONArray("r"); final int[] to = new int[8]; for (int i = 0; i < 8; i++) to[i] = l.getInt(i); runOnUiThread(new Runnable() { public void run() { peek.move(n, no, to); } }); return null; }
            case "peek": case "play": {
                JSONObject o = a.getJSONObject("item"); Stream.Entry e = new Stream.Entry(); e.api = need(); e.mime = OpenProvider.mime(o.getString("name")); e.size = o.optLong("size"); e.ver = 2;
                if (o.has("rec")) { e.name = Cams.REC; e.ver = 6; e.method = "Stream"; e.params = Cams.play(o.getJSONObject("rec")); }
                else if (o.has("space")) { e.name = o.getString("space") + ".Download"; e.ver = 1; if (Immich.SPACE.equals(o.getString("space")) && !a.optBoolean("orig")) { e.name = "IMMICH.Play"; e.mime = "video/mp4"; e.size = 0; } e.params = Syno.photoParams(o.optString("unit"), o.optString("key")); }
                else { e.name = "SYNO.FileStation.Download"; e.params = Syno.fileParams(o.getString("path")); }
                if (m.equals("peek")) { final String u; final Stream.Entry it = e; synchronized (this) { int no = a.getInt("id"); if (no < peekNo) throw new IOException("OLD"); peekNo = no; u = Stream.peek(e, Transfers.clean(o.getString("name"))); } final int n = a.getInt("id"), from = a.optInt("at"); final boolean film = a.optBoolean("film"), phone = a.optBoolean("phone"), soft = a.optBoolean("soft");
                    runOnUiThread(new Runnable() { public void run() { if (isDestroyed() || n != peekNo) return; if (phone) peek.open(n, it, film, from, soft); else peek.close(); } }); return u; }
                final long at = a.optLong("at");
                final String by = a.optString("player"); e.away = Films.has(this, by); if (!e.away && by.length() > 0) emit("noplayer", JSONObject.quote(by)); final String url = Stream.add(e, Transfers.clean(o.getString("name"))), title = o.getString("name");
                if (e.away) { runOnUiThread(new Runnable() { public void run() { Stream.seen = System.currentTimeMillis(); TransferService.start(MainActivity.this); try { startActivity(Films.open(by, url, title, at)); } catch (ActivityNotFoundException x) { Stream.seen = 0; emit("noplayer", JSONObject.quote(by)); startActivity(new Intent(MainActivity.this, PlayerActivity.class).putExtra("url", url).putExtra("at", (int) at)); } } }); return null; }
                final Intent i = new Intent(this, PlayerActivity.class).putExtra("url", url).putExtra("at", (int) at);
                runOnUiThread(new Runnable() { public void run() { startActivity(i); } });
                return null;
            }
            case "backup": Backup.configure(this, a, store.currentId()); if (a.getBoolean("on")) { askNotes(); Backup.inApp(getApplicationContext(), false); } return Backup.json(this);
            case "backupDirs": return Backup.folders(this);
            case "backupNow": askNotes(); Backup.inApp(getApplicationContext(), true); return null;
            case "battery": runOnUiThread(new Runnable() { public void run() { for (Intent i : new Intent[] { new Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", Uri.parse("package:" + getPackageName())), new Intent("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS") }) try { startActivity(i); return; } catch (RuntimeException e) { } } }); return null;
            case "backupGet": return Backup.json(this);
            case "backupStop": Backup.halt(); return null;
            case "media": {
                final String[] p = Build.VERSION.SDK_INT >= 33 ? new String[] { "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.ACCESS_MEDIA_LOCATION", Build.VERSION.SDK_INT >= 34 ? "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" : "android.permission.ACCESS_MEDIA_LOCATION" }
                    : new String[] { "android.permission.READ_EXTERNAL_STORAGE", "android.permission.ACCESS_MEDIA_LOCATION" };
                runOnUiThread(new Runnable() { public void run() { requestPermissions(p, 8); } });
                return null;
            }
            case "buzz": { final int k = a.optString("k").equals("step") ? Build.VERSION.SDK_INT >= 34 ? 27 /* SEGMENT_FREQUENT_TICK */ : HapticFeedbackConstants.CLOCK_TICK : !a.optString("k").equals("tick") ? HapticFeedbackConstants.LONG_PRESS : Build.VERSION.SDK_INT >= 34 ? 23 /* GESTURE_THRESHOLD_ACTIVATE */ : 6 /* CONTEXT_CLICK */; runOnUiThread(new Runnable() { public void run() { web.performHapticFeedback(k); } }); return null; }
            case "ping": { // while the page has no connection it asks every few seconds
                Syno s = need(); List<HttpURLConnection> old = s.underWay(); if (!s.alive()) return false; sure(s); tell(s);
                if (a.optBoolean("down")) { s.drop(old); Transfers.revive(getApplicationContext()); } return true;
            }
            case "api": {
                Map<String, String> p = new LinkedHashMap<String, String>();
                JSONObject q = a.getJSONObject("params");
                for (Iterator<String> i = q.keys(); i.hasNext(); ) { String k = i.next(); p.put(k, q.getString(k)); }
                Syno s = need(); JSONObject r; try { r = a.optBoolean("secret") ? s.callSafe(a.getString("api"), a.getInt("version"), a.getString("method"), p) : s.call(a.getString("api"), a.getInt("version"), a.getString("method"), p); } finally { tell(s); }
                if (s.due() && looking.compareAndSet(false, true)) pool.execute(new Runnable() { public void run() { try { route(); } finally { looking.set(false); } } });
                if (a.getString("api").equals("SYNO.Storage.CGI.Storage")) StatusWidget.report(this, store.currentId(), r); else if (a.getString("api").startsWith("SYNO.Core.ExternalDevice.")) StatusWidget.heard(this, store.currentId(), a.getString("api"), r);
                return r;
            }
            case "text": { // DSM answers some long jobs with their output instead of JSON
                Map<String, String> p = new LinkedHashMap<String, String>(); JSONObject q = a.getJSONObject("params"); for (Iterator<String> i = q.keys(); i.hasNext(); ) { String k = i.next(); p.put(k, q.getString(k)); } return new JSONObject().put("text", need().text(a.getString("api"), a.getInt("version"), a.getString("method"), p));
            }
            case "free": Free.scan(getApplicationContext(), need(), a.getInt("days"), a.getBoolean("camera"), "im".equals(a.optString("in"))); askNotes(); return Free.json();
            case "freeStop": Free.stop = true; return null;
            case "freeDelete": {
                final android.app.PendingIntent p = Free.request(this, a.getBoolean("trash")); if (p == null) return Free.json();
                runOnUiThread(new Runnable() { public void run() { try { startIntentSenderForResult(p.getIntentSender(), FREED, null, 0, 0, 0); } catch (IntentSender.SendIntentException e) { emit("freed", "null"); } } }); return null;
            }
            case "contacts": Contacts.configure(this, a.getBoolean("on"), store.currentId(), a.getString("dir")); return Contacts.json(this);
            case "contactsAsk": runOnUiThread(new Runnable() { public void run() { requestPermissions(new String[] { "android.permission.READ_CONTACTS" }, 9); } }); return null;
            case "contactsNow": Contacts.configure(this, Contacts.json(this).getBoolean("on"), store.currentId(), a.getString("dir")); Contacts.save(this, need(), a.getString("dir")); return Contacts.json(this);
            case "shareText": { final Intent i = Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, a.getString("title")).putExtra(Intent.EXTRA_TEXT, a.getString("text")), null); runOnUiThread(new Runnable() { public void run() { startActivity(i); } }); return null; }
            case "browse": {
                Uri u = Uri.parse(a.getString("url")); String k = String.valueOf(u.getScheme()).toLowerCase(Locale.ROOT); if (!k.equals("http") && !k.equals("https") && !k.equals("mailto") && !k.equals("tel")) return null;
                final Intent i = new Intent(k.equals("tel") ? Intent.ACTION_DIAL : k.equals("mailto") ? Intent.ACTION_SENDTO : Intent.ACTION_VIEW, u); runOnUiThread(new Runnable() { public void run() { try { startActivity(i); } catch (ActivityNotFoundException e) { emit("noapp", JSONObject.quote(Say.t("ссылку"))); } } }); return null;
            }
            case "noteAttach": {
                JSONObject src = picked.get(a.getInt("item")); if (src == null) throw new FileNotFoundException(); String mime = src.optString("mime");
                return need().noteAttach(a.getJSONObject("data"), src.getString("name"), mime.length() > 0 ? mime : "application/octet-stream", bytes(a.getInt("item"), 40 << 20), a.isNull("ref") ? null : a.getString("ref"));
            }
            case "noteOpen": {
                Transfers.T t = new Transfers.T(); t.kind = a.getString("how"); t.api = need(); t.note = a.getString("note"); t.key = a.getString("file"); t.name = a.getString("name"); t.path = Say.t("Заметка"); t.size = a.optLong("size", -1); askNotes(); Transfers.add(this, t); return null;
            }
            case "qbSet": store.qbit(store.currentId(), a.isNull("url") ? null : a.getString("url"), a.optString("user"), a.optString("pass"), a.isNull("pin") ? null : a.getString("pin")); return state();
            case "qb": { Qbit q = store.qbit(store.currentId()); String what = a.getString("m");
                if (what.equals("list")) return q.list(); if (what.equals("link")) q.add(a.getString("url"), null, null, a.optString("dir")); else if (what.equals("file")) q.add(null, picked.get(a.getInt("item")).getString("name"), bytes(a.getInt("item"), 10 << 20), a.optString("dir")); else q.act(what, a.getString("hash"), a.optBoolean("files")); return null; }
            case "im": return need().im().call(a.getString("m"), a.getString("p"), a.optJSONObject("q"), a.isNull("b") ? null : a.get("b"));
            case "imSet": { String url = a.getString("url"), home = a.optString("home"), pin = a.isNull("pin") ? null : a.getString("pin"), homePin = a.isNull("homePin") ? null : a.getString("homePin"), key = a.isNull("key") ? null : a.getString("key"); JSONObject was = store.find(store.currentId()).optJSONObject("im"); // the same address keeps the certificate that was agreed to
                if (was != null) { if (pin == null && was.has("pin") && Immich.clean(url).equals(was.optString("url"))) pin = was.getString("pin"); if (homePin == null && was.has("homePin") && home.length() > 0 && Immich.clean(home).equals(was.optString("home"))) homePin = was.getString("homePin"); }
                try { Immich.greet(url, pin); } catch (Syno.CertError e) { return new JSONObject().put("cert", "pin").put("fp", e.fp); } if (home.length() > 0) try { Immich.greet(home, homePin); } catch (Syno.CertError e) { return new JSONObject().put("cert", "homePin").put("fp", e.fp); }
                if (a.optString("mail").length() > 0) key = Immich.keyFor(url, pin, need(), a.getString("mail"), a.getString("pass")); JSONObject who; try { who = store.immich(store.currentId(), url, home, key, pin, homePin); } catch (IOException e) { if (a.optString("mail").length() == 0 || home.length() == 0) throw e; store.immich(store.currentId(), url, "", key, pin, null); return state().put("bad", Errors.of(e)); /* the key is made already: the second address can be mended later */ } return state().put("who", who); }
            case "imDrop": { String id = store.currentId(); if (id.equals(Backup.prefs(this).getString("nas", "")) && !"ds".equals(Backup.prefs(this).getString("where", "ds"))) { JSONObject b = Backup.json(this); boolean both = "both".equals(b.optString("where")); Backup.configure(this, b.put("where", "ds").put("on", both && b.optBoolean("on")), id); } store.immichDrop(id); return state(); }
            case "arr": return store.arr(store.currentId(), a.getString("id")).call(a.getString("m"), a.getString("p"), a.optJSONObject("q"), a.isNull("b") ? null : a.get("b"));
            case "arrSet": { String url = a.getString("url"), key = a.isNull("key") ? null : a.getString("key"), kind = a.getString("kind"), from = a.optString("from");
                if (from.length() > 0) { final ByteArrayOutputStream o = new ByteArrayOutputStream(); need().download(from + (kind.equals("seerr") ? "/settings.json" : "/config.xml"), o, new Syno.Progress() { public void at(long d) throws IOException { if (d > 1 << 20) throw new IOException("ARR nokey"); } }); String[] k = Arr.keyOf(kind, new String(o.toByteArray(), "UTF-8")); key = k[0]; if (new java.net.URL(url).getPath().length() < 2) url = url.replaceAll("/+$", "") + k[1]; }
                JSONObject who = store.arrSet(store.currentId(), a.isNull("id") ? null : a.getString("id"), kind, a.getString("name"), url, key, a.optString("user"), a.isNull("pass") ? null : a.getString("pass"), a.optBoolean("jelly"), a.isNull("pin") ? null : a.getString("pin")); return state().put("who", who); }
            case "arrFile": return store.arr(store.currentId(), a.getString("id")).upload(picked.get(a.getInt("item")).getString("name"), bytes(a.getInt("item"), 10 << 20));
            case "arrPlay": { final String url = store.arr(store.currentId(), a.getString("id")).film(a.getString("hash"), a.getInt("index")), title = a.optString("name"); final boolean list = a.getInt("index") == 0; final String by = list ? Films.VLC : a.optString("player"); final boolean in = Films.has(this, by); if (!in && !list && by.length() > 0) emit("noplayer", JSONObject.quote(by));
                if (list && !in) throw new IOException("ARR vlc"); final Intent i = in ? list ? new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "audio/x-mpegurl").setPackage(by).putExtra("title", title) : Films.open(by, url, title, 0) : new Intent(this, PlayerActivity.class).putExtra("url", url);
                runOnUiThread(new Runnable() { public void run() { try { startActivity(i); } catch (ActivityNotFoundException e) { startActivity(new Intent(MainActivity.this, PlayerActivity.class).putExtra("url", url)); } } }); return null; }
            case "arrName": store.arrName(store.currentId(), a.getString("id"), a.getString("name")); return state();
            case "arrDrop": store.arrDrop(store.currentId(), a.getString("id")); return state();
            case "arrRing": return new JSONObject().put("on", Arr.rings(a.getString("kind"), a.getString("host"), a.getInt("port")));
            case "torrent": {
                Map<String, String> f = new LinkedHashMap<String, String>(); if (a.optString("dest").length() > 0) f.put("destination", a.getString("dest"));
                need().form("SYNO.DownloadStation.Task", 3, "create", false, f, new Syno.Part("file", picked.get(a.getInt("item")).getString("name"), "application/x-bittorrent", bytes(a.getInt("item"), 10 << 20))); return null;
            }
            case "set": return need().data(a.getString("api"), a.getInt("version"), a.getString("method"), a.getJSONObject("data"), a.optBoolean("secret"));
            case "certImport": need().importCert(small(a.getInt("key")), small(a.getInt("cert")), a.isNull("inter") ? null : small(a.getInt("inter")), a.optString("id"), a.optString("desc"), a.optBoolean("def")); return null;
            case "dsm": {
                Syno s = need(); s.call("SYNO.DSM.Network", 1, "list", new LinkedHashMap<String, String>()); // makes sure the session is alive
                final String desk = s.desk(); s.ready(desk); final Intent i = new Intent(this, DsmActivity.class).putExtra("nas", store.currentId()).putExtra("at", desk); if (a.has("arc")) i.putExtra("arc", a.getString("arc")).putExtra("dark", a.optBoolean("dark", true));
                runOnUiThread(new Runnable() { public void run() { startActivity(i); } }); return null;
            }
            case "pick": pick(a.getString("kind")); return null;
            case "doing": if (!a.has("good") && !Doing.on) askNotes(); Doing.told(getApplicationContext(), store.currentId(), a); runOnUiThread(new Runnable() { public void run() { if (Doing.on) pulse(); } }); return null;
            case "restart": runOnUiThread(new Runnable() { public void run() { if (!isFinishing()) { ready = false; recreate(); } } }); return null;
            case "setsSave": case "setsLoad": { final boolean out = m.equals("setsSave"); if (out) { setsText = a.getString("text"); if (setsText.length() > 1 << 20) throw new IOException("BIGKEY"); }
                final Intent i = new Intent(out ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(out ? "application/json" : "*/*"); if (out) i.putExtra(Intent.EXTRA_TITLE, a.getString("name"));
                runOnUiThread(new Runnable() { public void run() { try { startActivityForResult(i, out ? SETSOUT : SETSIN); } catch (ActivityNotFoundException e) { emit("nopicker", "null"); } } }); return null; }
            case "upload": {
                JSONArray l = a.getJSONArray("items"); askNotes();
                for (int i = 0; i < l.length(); i++) {
                    JSONObject o = l.getJSONObject(i), src = picked.get(o.getInt("id"));
                    if (src == null) continue;
                    Transfers.T t = new Transfers.T();
                    t.kind = "up"; t.api = need(); t.uri = src.getString("uri"); t.size = src.getLong("size"); t.mtime = src.getLong("mtime");
                    t.name = o.getString("name"); t.path = o.optString("dest"); t.overwrite = o.optBoolean("overwrite");
                    if (o.has("space")) { t.space = o.getString("space"); t.dup = o.getString("dup"); }
                    Transfers.add(this, t);
                }
                return null;
            }
            case "download": case "open": case "share": case "edit": {
                JSONArray l = a.getJSONArray("items"); askNotes();
                for (int i = 0; i < l.length(); i++) {
                    JSONObject o = l.getJSONObject(i); Transfers.T t = new Transfers.T();
                    t.kind = m.equals("download") ? "down" : m; t.api = need(); t.name = o.getString("name"); t.path = o.optString("path"); t.nas = store.currentId();
                    if (o.has("space")) { t.space = o.getString("space"); t.unit = o.optString("unit"); t.key = o.optString("key"); }
                    t.dir = o.optBoolean("dir"); t.size = t.dir ? -1 : o.optLong("size", -1);
                    Transfers.add(this, t);
                }
                return null;
            }
            case "pause": Transfers.pause(a.getInt("id")); return null;
            case "resume": Transfers.resume(this, a.getInt("id")); return null;
            case "limit": return Transfers.limit(this, a);
            case "cancel": Transfers.cancel(a.getInt("id")); return null;
            case "retry": Transfers.retry(this, a.getInt("id")); return null;
            case "clear": Transfers.clear(); return null;
            case "reopen": {
                final Transfers.T t = Transfers.find(a.getInt("id"));
                if (t == null || t.result == null || !t.result.exists()) throw new FileNotFoundException();
                runOnUiThread(new Runnable() { public void run() { launch(t); } }); return null;
            }
            case "send": {
                final Intent i = Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, a.getString("text")), null);
                runOnUiThread(new Runnable() { public void run() { startActivity(i); } });
                return null;
            }
            case "unmark": runOnUiThread(new Runnable() { public void run() { ActionMode m = mark; mark = null; if (m != null) m.finish(); } }); return null;
            case "paste": { ClipData d = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip(); CharSequence t = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(this); return t == null ? "" : t.length() > 100000 ? t.subSequence(0, 100000).toString() : t.toString(); }
            case "kbd": { final boolean on = a.getBoolean("on"); runOnUiThread(new Runnable() { public void run() { android.view.inputmethod.InputMethodManager k = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (on) { web.requestFocus(); k.showSoftInput(web, 0); } else k.hideSoftInputFromWindow(web.getWindowToken(), 0); } }); return null; }
            case "copy":
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("link", a.getString("text")));
                return null;
            case "bars": {
                final int col = Color.parseColor(a.getString("color")); final boolean light = a.getBoolean("light");
                runOnUiThread(new Runnable() { public void run() { root.setBackgroundColor(col); web.setBackgroundColor(col); look(light); } });
                return null;
            }
        }
        if (m.startsWith("pair") && !m.equals("pairs") || m.equals("arcSave") || m.equals("rr") && a.optString("op").equals("update") || m.equals("arc") && a.optString("path").matches("loaderUpdate\\.cgi\\?action=(update|rebuild|both).*")) askNotes();
        Object r = Plus.call(getApplicationContext(), store, m.startsWith("pair") && !m.equals("pairAdd") || m.equals("arcLook") || m.equals("shade") || m.equals("past") || m.equals("tvs") || m.equals("castStop") ? null : need(), m, a); if (r != Plus.NO) return r;
        throw new IllegalArgumentException(m);
    }
    /** Shortcuts came in API 25, the compile-time SDK is 23. The picture is drawn by the page. */
    private Object shortcut(JSONObject o) throws Exception {
        String g = o.getJSONObject("goto").toString(), label = o.getString("label"); byte[] p = android.util.Base64.decode(o.getString("icon"), android.util.Base64.DEFAULT); Bitmap b = BitmapFactory.decodeByteArray(p, 0, p.length); Class<?> B = Class.forName("android.content.pm.ShortcutInfo$Builder");
        Object icon = android.graphics.drawable.Icon.class.getMethod("createWithAdaptiveBitmap", Bitmap.class).invoke(null, b), s = B.getConstructor(Context.class, String.class).newInstance(this, "p" + Integer.toHexString(g.hashCode()) + label.length()); if (label.length() > 40) label = label.substring(0, 40);
        B.getMethod("setShortLabel", CharSequence.class).invoke(s, label); B.getMethod("setIcon", android.graphics.drawable.Icon.class).invoke(s, icon); B.getMethod("setIntent", Intent.class).invoke(s, new Intent(Intent.ACTION_VIEW).setClass(this, MainActivity.class).putExtra("goto", g).putExtra("key", key())); return B.getMethod("build").invoke(s);
    }
    private JSONObject state() throws JSONException { return new JSONObject().put("list", store.open()).put("current", store.currentId()); }
    private Syno need() throws IOException { return store.syno(store.currentId()); }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { if (code == NAMES) { pick("photos"); return; } if (code == 8) emit("media", String.valueOf(Backup.allowed(this))); if (code == 9) emit("contacts", String.valueOf(Contacts.allowed(this))); }
    private void askNotes() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            runOnUiThread(new Runnable() { public void run() { requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 9); } });
    }

    // ---- document scanner

    private static final List<String> scanned = new ArrayList<String>();
    /** Turns a camera shot or a chosen picture into a page of sane size, upright, with its corners found. */
    private void page(Uri u, File shot) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            InputStream i = getContentResolver().openInputStream(u); try { BitmapFactory.decodeStream(i, null, o); } finally { i.close(); }
            o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / 2600))); o.inJustDecodeBounds = false;
            i = getContentResolver().openInputStream(u); Bitmap b; try { b = BitmapFactory.decodeStream(i, null, o); } finally { i.close(); }
            if (b == null) throw new IOException("NOT_IMAGE");
            File copy = File.createTempFile("exif", null, getCacheDir()); int r = 0;
            try { i = getContentResolver().openInputStream(u); try { OutputStream w = new FileOutputStream(copy); try { byte[] x = new byte[65536]; int n; while ((n = i.read(x)) > 0) w.write(x, 0, n); } finally { w.close(); } } finally { i.close(); } int x = new android.media.ExifInterface(copy.getPath()).getAttributeInt("Orientation", 1); r = x == 6 ? 90 : x == 3 ? 180 : x == 8 ? 270 : 0; }
            catch (IOException e) { } finally { copy.delete(); }
            float k = Math.min(1, 3200f / Math.max(b.getWidth(), b.getHeight())); Matrix m = new Matrix(); m.postScale(k, k); if (r != 0 && "image/jpeg".equals(o.outMimeType)) m.postRotate(r);
            b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            int w = 200, h = Math.max(1, Math.round(200f * b.getHeight() / b.getWidth())); int[] px = new int[w * h]; Bitmap.createScaledBitmap(b, w, h, true).getPixels(px, 0, w, 0, 0, w, h); float[] c = Scan.corners(px, w, h);
            File f = new File(OpenProvider.scans(this), UUID.randomUUID() + ".jpg"); f.getParentFile().mkdirs(); OutputStream out = new FileOutputStream(f); try { out.write(jpeg(b, 90)); } finally { out.close(); }
            JSONArray cs = new JSONArray(); for (float v : c) cs.put(v);
            String j = new JSONObject().put("id", f.getName()).put("w", b.getWidth()).put("h", b.getHeight()).put("corners", cs).toString();
            synchronized (incoming) { if (!ready) { synchronized (scanned) { scanned.add(j); } return; } } emit("scanPage", j);
        } catch (Exception e) { emit("scanFail", JSONObject.quote(Errors.of(e))); } catch (OutOfMemoryError e) { emit("scanFail", "\"other:memory\""); }
        finally { if (shot != null) shot.delete(); }
    }
    private static byte[] jpeg(Bitmap b, int q) { ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o); return o.toByteArray(); }
    /** Cuts the sheet out along its corners and straightens the perspective. */
    private Bitmap flat(String id, JSONArray c, String mode, int max) throws Exception {
        File f = new File(OpenProvider.scans(this), new File(id).getName()); BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / max))); o.inJustDecodeBounds = false; Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) throw new FileNotFoundException();
        float[] s = new float[8]; for (int i = 0; i < 8; i++) s[i] = (float) c.getDouble(i) * (i % 2 == 0 ? b.getWidth() : b.getHeight());
        double w = Math.max(Math.hypot(s[2] - s[0], s[3] - s[1]), Math.hypot(s[4] - s[6], s[5] - s[7])), h = Math.max(Math.hypot(s[6] - s[0], s[7] - s[1]), Math.hypot(s[4] - s[2], s[5] - s[3])), k = Math.min(1, max / Math.max(w, h));
        int W = Math.max(16, (int) (w * k)), H = Math.max(16, (int) (h * k)); Matrix m = new Matrix(); if (!m.setPolyToPoly(s, 0, new float[] { 0, 0, W, 0, W, H, 0, H }, 0, 4)) throw new IOException("NOT_IMAGE");
        Bitmap r = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); new Canvas(r).drawBitmap(b, m, new Paint(Paint.FILTER_BITMAP_FLAG)); b.recycle();
        if (!mode.equals("photo")) { int[] px = new int[W * H]; r.getPixels(px, 0, W, 0, 0, W, H); Scan.clean(px, W, H, mode.equals("bw")); r.setPixels(px, 0, W, 0, 0, W, H); }
        return r;
    }

    // ---- lock

    private interface Answer { void done(String err); }
    private static final class Refused extends IOException { Refused(String m) { super(m); } }
    private static boolean unlocked; private static long leftAt; private boolean asking, askNow; private View cover;
    private SharedPreferences app() { return getSharedPreferences("app", MODE_PRIVATE); }
    private final String spoke = Say.lang();
    private void respeak() { if (!spoke.equals(Say.lang()) && !isFinishing()) { ready = false; recreate(); } }
    private JSONObject appState() throws JSONException { return new JSONObject().put("lang", new JSONObject().put("is", App.saved(this)).put("have", new JSONArray(App.have(this)))).put("lock", app().getBoolean("lock", false)).put("docs", app().getBoolean("docs", false)); }
    /** With the lock on, the app is blank in the list of recent apps and cannot be captured. */
    private void secure() { if (app().getBoolean("lock", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE); }
    private void ask(final Answer to) {
        android.hardware.biometrics.BiometricPrompt.Builder b = new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Polka");
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(0xFF | 0x8000); else b.setDeviceCredentialAllowed(true); // fingerprint or face, else the PIN of the phone
        b.build().authenticate(new CancellationSignal(), new Executor() { public void execute(Runnable r) { runOnUiThread(r); } }, new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) { to.done(""); }
            @Override public void onAuthenticationError(int code, CharSequence t) { to.done(code == 14 || code == 11 || code == 12 ? "nolock" : "lock"); }
        });
    }
    private void check() throws Exception {
        final SynchronousQueue<String> q = new SynchronousQueue<String>();
        runOnUiThread(new Runnable() { public void run() { ask(new Answer() { public void done(final String err) { pool.execute(new Runnable() { public void run() { try { q.offer(err, 5, TimeUnit.SECONDS); } catch (InterruptedException e) { } } }); } }); } });
        String err = q.poll(3, TimeUnit.MINUTES); if (err == null) err = "lock"; if (err.length() > 0) throw new Refused(err);
    }
    private JSONObject after;
    /** Locked, or about to be locked: this is asked before onStart as well. */
    private boolean shut() { return app().getBoolean("lock", false) && (cover != null || !unlocked || !Status.front && SystemClock.elapsedRealtime() - leftAt >= 60000); }
    private void go(JSONObject o) { synchronized (incoming) { if (!ready) { jump = o; return; } } emit("jump", o.toString()); }
    private void unlock() {
        if (asking || cover == null) return; asking = true;
        ask(new Answer() { public void done(String err) { asking = false;
            if (err.equals("nolock")) app().edit().putBoolean("lock", false).commit(); // the phone itself has no lock any more, there is nothing to check against
            else if (err.length() > 0) return;
            unlocked = true; leftAt = SystemClock.elapsedRealtime(); if (cover != null) root.removeView(cover); cover = null; web.setVisibility(View.VISIBLE); peek.cover(false); scene.cover(false); secure(); JSONObject o = after; after = null; if (o != null) go(o);
        } });
    }
    @Override protected void onStart() {
        super.onStart(); Status.front = true; guard(); Stream.back(); Backup.schedule(this); Watcher.keep(this); Backup.auto(getApplicationContext()); secure();
        if (!app().getBoolean("lock", false) || asking || (unlocked && SystemClock.elapsedRealtime() - leftAt < 60000)) return;
        unlocked = false; web.setVisibility(View.INVISIBLE); peek.cover(true); scene.cover(true); askNow = true; if (cover != null) return;
        android.widget.Button b = new android.widget.Button(this); b.setText(Say.t("Открыть Polka")); b.setAllCaps(false); b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { unlock(); } });
        cover = b; root.addView(b, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }
    @Override protected void onStop() { super.onStop(); guards.incrementAndGet(); peek.pause(); Status.front = false; if (unlocked) leftAt = SystemClock.elapsedRealtime(); }

    // ---- choosing files on the phone

    /** A key or a certificate the user chose; anything larger is some other file. */
    private byte[] small(int id) throws Exception { return bytes(id, 131072); }
    private byte[] bytes(int id, int max) throws Exception {
        JSONObject o = picked.get(id); if (o == null) throw new FileNotFoundException();
        InputStream in = getContentResolver().openInputStream(Uri.parse(o.getString("uri"))); if (in == null) throw new FileNotFoundException();
        ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] t = new byte[8192]; int n;
        try { while ((n = in.read(t)) > 0) { b.write(t, 0, n); if (b.size() > max) throw new IOException("BIGKEY"); } } finally { in.close(); }
        return b.toByteArray();
    }
    private static final int NAMES = 10;
    private void askNames() {
        final String[] p = Build.VERSION.SDK_INT >= 34 ? new String[] { "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.ACCESS_MEDIA_LOCATION", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" } : new String[] { "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.ACCESS_MEDIA_LOCATION" };
        runOnUiThread(new Runnable() { public void run() { requestPermissions(p, NAMES); } });
    }
    private void pick(final String kind) {
        // Without access to the photos the picker tells only numbers instead of names. Asked for once, the choice opens whatever the answer is.
        if (kind.equals("photos") && Build.VERSION.SDK_INT >= 33 && !Backup.allowed(this) && !app().getBoolean("askednames", false)) { app().edit().putBoolean("askednames", true).apply(); try { askNames(); return; } catch (RuntimeException e) { } }
        final Intent i; final int code;
        if (kind.equals("folder")) { i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE); code = FOLDER; } else if (kind.equals("tree")) { i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); code = TREE; }
        else {
            code = kind.equals("pages") ? PAGES : kind.equals("again") ? AGAIN : FILES;
            if ((kind.equals("photos") || kind.equals("pages")) && Build.VERSION.SDK_INT >= 33)
                i = new Intent("android.provider.action.PICK_IMAGES").putExtra("android.provider.extra.PICK_IMAGES_MAX", 100);
            else if (kind.equals("other")) {
                // GET_CONTENT with a chooser lists every installed file manager.
                Intent g = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                i = Intent.createChooser(g, Say.t("Чем выбрать файлы"));
            } else {
                i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                if (kind.equals("photos")) i.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "image/*", "video/*" });
            }
        }
        runOnUiThread(new Runnable() { public void run() {
            try { startActivityForResult(i, code); } catch (ActivityNotFoundException e) { emit("nopicker", "null"); }
        } });
    }
    @Override protected void onActivityResult(final int code, int res, final Intent d) {
        super.onActivityResult(code, res, d);
        if (code == SHOT) {
            final File f = new File(OpenProvider.scans(this), new File(app().getString("shot", "none")).getName());
            if (res != RESULT_OK || f.length() == 0) { f.delete(); return; }
            pool.execute(new Runnable() { public void run() { page(Uri.fromFile(f), f); } }); return;
        }
        if (code == SETSOUT || code == SETSIN) { final Uri u = res == RESULT_OK && d != null ? d.getData() : null; final String t = setsText; setsText = null; if (u == null || !"content".equals(u.getScheme())) return;
            pool.execute(new Runnable() { public void run() { try {
                if (code == SETSOUT) { if (t == null) throw new IOException(); OutputStream o = getContentResolver().openOutputStream(u, "wt"); if (o == null) throw new FileNotFoundException(); try { o.write(t.getBytes("UTF-8")); } finally { o.close(); } emit("setsOut", "true"); return; }
                InputStream in = getContentResolver().openInputStream(u); if (in == null) throw new FileNotFoundException(); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] q = new byte[8192]; int n; try { while ((n = in.read(q)) > 0) { b.write(q, 0, n); if (b.size() > 1 << 20) throw new IOException("BIGKEY"); } } finally { in.close(); } emit("setsIn", JSONObject.quote(new String(b.toByteArray(), "UTF-8")));
            } catch (Exception e) { emit(code == SETSOUT ? "setsOut" : "setsIn", "null"); } } }); return; }
        if (code == FREED) { try { emit("freed", res == RESULT_OK ? Free.removed().toString() : "null"); } catch (JSONException e) { } return; }
        if (code == TREE) { if (res != RESULT_OK || d == null || d.getData() == null) return; final Uri t = d.getData(); try { getContentResolver().takePersistableUriPermission(t, 3); } catch (SecurityException e) { emit("treefail", "null"); return; } pool.execute(new Runnable() { public void run() { String n = Say.t("Папка"); try { n = title(DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))); } catch (RuntimeException e) { } try { emit("tree", new JSONObject().put("uri", t.toString()).put("name", n).toString()); } catch (JSONException e) { } } }); return; }
        if (res != RESULT_OK || d == null) { if (code == FILES || code == FOLDER) emit("picknone", "null"); return; }
        if (code == PAGES) { pool.execute(new Runnable() { public void run() { for (Uri u : uris(d)) if ("content".equals(u.getScheme())) page(u, null); } }); return; }
        emit("picking", "null");
        pool.execute(new Runnable() { public void run() {
            List<Integer> ids = new ArrayList<Integer>();
            try {
                if (code == AGAIN) { int n = 0, of = 0; for (Uri u : uris(d)) { of++; ids.clear(); add(u, ids); if (ids.isEmpty()) continue; JSONObject s = picked.remove(ids.get(0)); if (Transfers.found(MainActivity.this, s.getString("uri"), s.getString("name"), s.getLong("size"), s.getLong("mtime"))) n++; } emit("again", new JSONObject().put("n", n).put("of", of).toString()); return; }
                if (code == FOLDER) {
                    Uri tree = d.getData(); try { getContentResolver().takePersistableUriPermission(tree, 1); } catch (RuntimeException e) { } String root = DocumentsContract.getTreeDocumentId(tree);
                    walk(tree, root, title(DocumentsContract.buildDocumentUriUsingTree(tree, root)), ids);
                } else for (Uri u : uris(d)) add(u, ids);
            } catch (Exception e) { emit("pickfail", JSONObject.quote(Errors.of(e))); }
            deliver(ids, "picked");
        } });
    }
    private static List<Uri> uris(Intent d) {
        List<Uri> l = new ArrayList<Uri>(); ClipData c = d.getClipData();
        if (c != null) for (int i = 0; i < c.getItemCount(); i++) { if (c.getItemAt(i).getUri() != null) l.add(c.getItemAt(i).getUri()); }
        else if (d.getData() != null) l.add(d.getData());
        return l;
    }
    /** Any app may open this screen, so a jump without this word, which only our own shortcuts carry, never runs a command unasked. */
    private String key() { SharedPreferences p = getSharedPreferences("key", MODE_PRIVATE); synchronized (MainActivity.class) { String k = p.getString("k", null); if (k == null) { byte[] b = new byte[16]; new java.security.SecureRandom().nextBytes(b); k = android.util.Base64.encodeToString(b, 11); p.edit().putString("k", k).commit(); } return k; } }
    /** Files shared to the app from other apps, and taps on the notification. */
    private void take(final Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        if (i.hasExtra("tab")) { String to = i.getStringExtra("tab"); startTab = Arrays.asList("nas", "files", "photos", "notes").contains(to) ? to : "transfers"; emit("tab", JSONObject.quote(startTab)); }
        if (i.hasExtra("goto")) { try { JSONObject o = new JSONObject(i.getStringExtra("goto")); if (!key().equals(i.getStringExtra("key"))) o.put("ask", true); else o.remove("ask"); if (shut()) { after = o; return; } go(o); } catch (Exception e) { } return; }
        String a = i.getAction(); if (a == null) return;
        final List<Uri> l = new ArrayList<Uri>();
        try { // a link or a piece of text: the page asks what to do with it
            String t = a.equals(Intent.ACTION_VIEW) && i.getData() != null && "magnet".equals(i.getData().getScheme()) ? i.getDataString() : a.equals(Intent.ACTION_SEND) && !i.hasExtra(Intent.EXTRA_STREAM) ? i.getStringExtra(Intent.EXTRA_TEXT) : null;
            if (t != null && t.length() > 0) { String h = i.getStringExtra(Intent.EXTRA_SUBJECT); JSONObject o = new JSONObject().put("text", t.length() > 200000 ? t.substring(0, 200000) : t).put("title", h == null ? "" : h); synchronized (incoming) { if (!ready) { clip = o; return; } } emit("clip", o.toString()); return; }
        } catch (JSONException e) { return; } catch (RuntimeException e) { return; }
        try {
            if (a.equals(Intent.ACTION_SEND)) { Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM); if (u != null) l.add(u); }
            else if (a.equals(Intent.ACTION_SEND_MULTIPLE)) { List<Uri> m = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (m != null) l.addAll(m); }
        } catch (RuntimeException e) { return; }
        if (l.isEmpty()) return;
        pool.execute(new Runnable() { public void run() {
            List<Integer> ids = new ArrayList<Integer>();
            for (Uri u : l) try { add(u, ids); } catch (Exception e) { }
            deliver(ids, "shared");
        } });
    }
    private void deliver(List<Integer> ids, String how) {
        try { synchronized (incoming) { if (!ready) { incoming.addAll(ids); return; } } emit(how, describe(ids).toString()); }
        catch (JSONException e) { }
    }
    private static JSONArray describe(List<Integer> ids) throws JSONException {
        JSONArray a = new JSONArray();
        for (int id : ids) {
            JSONObject s = picked.get(id);
            if (s != null) a.put(new JSONObject().put("id", id).put("name", s.getString("name")).put("rel", s.getString("rel"))
                .put("size", s.getLong("size")).put("mtime", s.getLong("mtime")).put("mime", s.optString("mime")));
        }
        return a;
    }
    private static void put(Uri u, String name, String rel, long size, long mtime, String mime, List<Integer> ids) throws JSONException {
        int id; synchronized (picked) { id = nextPick++; }
        picked.put(id, new JSONObject().put("uri", u.toString()).put("name", Transfers.clean(name)).put("rel", rel)
            .put("size", size).put("mtime", mtime).put("mime", mime == null ? "" : mime));
        ids.add(id);
    }
    private String title(Uri u) {
        Cursor c = getContentResolver().query(u, new String[] { "_display_name" }, null, null, null);
        try { return c != null && c.moveToFirst() && c.getString(0) != null ? Transfers.clean(c.getString(0)) : "folder"; } finally { if (c != null) c.close(); }
    }
    /** The same file in the phone's own list, which knows its name and its place on the map; null when the app may not look there or it is another file. */
    private Uri original(Uri u, long id, boolean video) {
        Uri r = Pics.media(id, video); Cursor a = null, b = null;
        try { a = getContentResolver().query(r, new String[] { "_size" }, null, null, null); b = getContentResolver().query(u, new String[] { "_size" }, null, null, null); return a != null && a.moveToFirst() && b != null && b.moveToFirst() && a.getLong(0) == b.getLong(0) ? r : null; }
        catch (RuntimeException e) { return null; } finally { if (a != null) a.close(); if (b != null) b.close(); }
    }
    private void add(Uri u, List<Integer> ids) throws Exception {
        // Only content:// is accepted: a file:// from another app could point into this app's own storage.
        if (!"content".equals(u.getScheme()) || "ru.polka.nas.open".equals(u.getAuthority())) return;
        String kind = getContentResolver().getType(u); boolean film = kind != null && kind.startsWith("video/"), picked = "media".equals(u.getAuthority()) && String.valueOf(u.getPath()).startsWith("/picker");
        long own = Dirs.picked(u.getAuthority(), u.getPath()); if (own >= 0) { Uri real = original(u, own, film); if (real != null) { u = real; picked = false; } }
        String name = null; long size = -1, mtime = 0;
        Cursor c = getContentResolver().query(u, null, null, null, null);
        if (c != null) try {
            if (c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), z = c.getColumnIndex(OpenableColumns.SIZE);
                int lm = c.getColumnIndex("last_modified"), dt = c.getColumnIndex("datetaken"), dm = c.getColumnIndex("date_modified");
                if (n >= 0) name = c.getString(n);
                if (z >= 0 && !c.isNull(z)) size = c.getLong(z);
                if (lm >= 0) mtime = c.getLong(lm); else if (dt >= 0) mtime = c.getLong(dt); else if (dm >= 0) mtime = c.getLong(dm) * 1000;
            }
        } finally { c.close(); }
        if (name == null) name = u.getLastPathSegment() == null ? "file" : u.getLastPathSegment();
        if (picked) name = Dirs.dated(name, mtime, film, TimeZone.getDefault());
        if (size == 0) size = -1; // many providers say 0 when they mean "unknown"
        put(u, name, "", size, mtime, kind, ids);
    }
    private void walk(Uri tree, String doc, String rel, List<Integer> ids) throws JSONException {
        Cursor c = getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, doc),
            new String[] { "document_id", "_display_name", "mime_type", "_size", "last_modified" }, null, null, null);
        if (c == null) return;
        try {
            while (c.moveToNext()) {
                String n = Transfers.clean(String.valueOf(c.getString(1)));
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))) walk(tree, c.getString(0), rel + "/" + n, ids);
                else put(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), n, rel, c.isNull(3) ? -1 : c.getLong(3), c.getLong(4), c.getString(2), ids);
            }
        } finally { c.close(); }
    }

    // ---- pages and pictures for the WebView; nothing here reaches the network except thumbnails from the NAS

    private static WebResourceResponse res(String mime, InputStream in) { return new WebResourceResponse(mime, mime.startsWith("text") ? "utf-8" : null, in); }
    /** What a camera sees is kept nowhere, not even in the memory of the page. */
    private static WebResourceResponse fresh(byte[] b) { Map<String, String> h = new HashMap<String, String>(); h.put("Cache-Control", "no-store"); return new WebResourceResponse("image/jpeg", null, 200, "OK", h, new ByteArrayInputStream(b)); }
    private WebResourceResponse serve(Uri u) {
        WebResourceResponse none = new WebResourceResponse("text/plain", "utf-8", 404, "Not found", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
        if (Stream.ours(u.toString())) return null; // the preview reads from the relay of this very app
        if (!u.toString().startsWith(ORIGIN)) return none;
        try {
            String p = u.getPath();
            if (p.equals("/thumb") || p.equals("/photo")) return res("image/jpeg", thumb(u, p.equals("/photo")));
            if (p.equals("/arr")) return cover(u);
            if (p.equals("/full")) { Object[] o = Full.whole(getApplicationContext(), u.getQueryParameter("n")); return res((String) o[0], (InputStream) o[1]); }
            if (p.equals("/part")) return fresh(Full.part(getApplicationContext(), u.getQueryParameter("n"), Integer.parseInt(u.getQueryParameter("x")), Integer.parseInt(u.getQueryParameter("y")), Integer.parseInt(u.getQueryParameter("w")), Integer.parseInt(u.getQueryParameter("h")), Integer.parseInt(u.getQueryParameter("o"))));
            if (p.equals("/cam")) return fresh(Cams.shot(need(), Integer.parseInt(u.getQueryParameter("id")), "small".equals(u.getQueryParameter("s")) ? 2 : 1));
            if (p.equals("/recpic")) return fresh(Cams.past(need(), Integer.parseInt(u.getQueryParameter("id")), Long.parseLong(u.getQueryParameter("t")), Integer.parseInt(u.getQueryParameter("a")), Integer.parseInt(u.getQueryParameter("m"))));
            if (p.equals("/live")) return fresh(Cams.Live.next(need(), Integer.parseInt(u.getQueryParameter("id")), u.getQueryParameter("q") == null ? 0 : Integer.parseInt(u.getQueryParameter("q"))));
            if (p.equals("/pdf")) return res("image/jpeg", new FileInputStream(Pics.pdf(getApplicationContext(), need(), new File(getCacheDir(), "thumbs"), u.getQueryParameter("p"), u.getQueryParameter("t"), Long.parseLong(u.getQueryParameter("n")), "large".equals(u.getQueryParameter("s")))));
            if (p.equals("/phone")) return res("image/jpeg", new ByteArrayInputStream(Pics.phone(getApplicationContext(), Long.parseLong(u.getQueryParameter("id")), "1".equals(u.getQueryParameter("v")), "xl".equals(u.getQueryParameter("s")) ? 1920 : 384)));
            if (p.equals("/note")) { // a picture inside a note
                File f = new File(new File(getCacheDir(), "thumbs"), "note_" + Thumbs.hash(store.currentId() + "|" + u.getQueryParameter("id") + "|" + u.getQueryParameter("file")));
                if (!f.exists()) { f.getParentFile().mkdirs(); File t = File.createTempFile("note", null, getCacheDir()); boolean ok = false; try { OutputStream o = new FileOutputStream(t); try { need().noteFile(u.getQueryParameter("id"), u.getQueryParameter("file"), o, new Syno.Progress() { public void at(long d) throws IOException { if (d > 40000000L) throw new IOException("BIG"); } }); } finally { o.close(); } ok = t.renameTo(f); } finally { if (!ok) t.delete(); } }
                return res("image/jpeg", new FileInputStream(f));
            }
            if (p.equals("/cover")) { byte[] b = MusicService.cover(); return b == null ? none : res("image/jpeg", new ByteArrayInputStream(b)); }
            if (p.equals("/tile")) return res("image/png", new FileInputStream(Tiles.get(new File(getCacheDir(), "tiles"), Integer.parseInt(u.getQueryParameter("z")), Integer.parseInt(u.getQueryParameter("x")), Integer.parseInt(u.getQueryParameter("y")))));
            if (p.equals("/scan")) return res("image/jpeg", new FileInputStream(new File(OpenProvider.scans(this), new File(u.getQueryParameter("id")).getName())));
            if (p.equals("/flat")) { Bitmap b = flat(u.getQueryParameter("id"), new JSONArray(u.getQueryParameter("c")), u.getQueryParameter("m"), 1100); return res("image/jpeg", new ByteArrayInputStream(jpeg(b, 80))); }
            if (p.equals("/local")) return res("image/jpeg", local(Integer.parseInt(u.getQueryParameter("id"))));
            if (p.equals("/dict.js") && App.page() != null) return res("text/javascript", new ByteArrayInputStream(App.page().getBytes("UTF-8")));
            String mime = p.endsWith(".html") ? "text/html" : p.endsWith(".js") ? "text/javascript" : p.endsWith(".css") ? "text/css" : "font/woff2";
            return res(mime, getAssets().open(p.substring(1)));
        } catch (Exception e) { return none; }
    }
    /** A poster from Sonarr and the like, kept in the cache by the service and its address there. */
    private WebResourceResponse cover(Uri u) throws Exception {
        String sv = u.getQueryParameter("i"), at = u.getQueryParameter("p"), far = u.getQueryParameter("f"); boolean big = "large".equals(u.getQueryParameter("s")); Arr a = store.arr(store.currentId(), sv);
        File f = new File(new File(getCacheDir(), "thumbs"), "arr_" + Arr.mark(sv, at == null ? "" : at, far == null ? "" : far, big ? "1" : "0")); byte[] b;
        if (f.exists()) { f.setLastModified(System.currentTimeMillis()); InputStream in = new FileInputStream(f); try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] t = new byte[32768]; int n; while ((n = in.read(t)) > 0) o.write(t, 0, n); b = o.toByteArray(); } finally { in.close(); } }
        else { b = a.picture(at == null ? "" : at, far, big); f.getParentFile().mkdirs(); File t = File.createTempFile("arr", null, getCacheDir()); boolean ok = false; try { OutputStream o = new FileOutputStream(t); try { o.write(b); } finally { o.close(); } ok = t.renameTo(f); } finally { if (!ok) t.delete(); } }
        return res(Arr.image(b), new ByteArrayInputStream(b));
    }
    private InputStream thumb(Uri u, boolean photo) throws Exception {
        String size = u.getQueryParameter("s"), id = u.getQueryParameter("p"), key = u.getQueryParameter("t"); // for photos: id is the unit, key the cache key
        String space = !photo ? null : "im".equals(u.getQueryParameter("x")) ? Immich.SPACE : "team".equals(u.getQueryParameter("x")) ? "SYNO.FotoTeam" : "SYNO.Foto";
        Syno nas = need(); File dir = new File(getCacheDir(), "thumbs");
        try { return new FileInputStream(Immich.SPACE.equals(space) && size.equals("m") ? Pics.mid(nas, dir, space, key, id) : Thumbs.get(nas, dir, space, size, key, id)); }
        catch (IOException e) {
            if ((!size.equals("large") && !size.equals("xl")) || u.getQueryParameter("v") != null) throw e; // never pull a whole video for its preview
            return new FileInputStream(original(nas, dir, space, size, key, id)); // full-screen view: make the picture on the phone
        }
    }
    private File original(Syno nas, File dir, String space, String size, String key, String id) throws IOException {
        File f = Thumbs.file(nas, dir, space, size, key, id), t = File.createTempFile("orig", null, getCacheDir());
        try {
            OutputStream o = new FileOutputStream(t);
            Syno.Progress max = new Syno.Progress() { public void at(long d) throws IOException { if (d > 80000000L) throw new IOException("BIG"); } };
            try { if (space == null) nas.download(id, o, max); else nas.downloadPhoto(space, id, key, o, max); } finally { o.close(); }
            BitmapFactory.Options b = new BitmapFactory.Options(); b.inJustDecodeBounds = true; BitmapFactory.decodeFile(t.getPath(), b);
            b.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(b.outWidth, b.outHeight) / 2048))); b.inJustDecodeBounds = false;
            Bitmap m = BitmapFactory.decodeFile(t.getPath(), b); if (m == null) throw new IOException("NOT_IMAGE");
            int r = 0;
            try { int x = new android.media.ExifInterface(t.getPath()).getAttributeInt("Orientation", 1); r = x == 6 ? 90 : x == 3 ? 180 : x == 8 ? 270 : 0; } catch (IOException e) { }
            // HEIF pictures come out of the decoder already turned
            if (r != 0 && "image/jpeg".equals(b.outMimeType)) { Matrix x = new Matrix(); x.postRotate(r); m = Bitmap.createBitmap(m, 0, 0, m.getWidth(), m.getHeight(), x, true); }
            ByteArrayOutputStream j = new ByteArrayOutputStream(); m.compress(Bitmap.CompressFormat.JPEG, 88, j);
            dir.mkdirs(); Thumbs.write(f, new ByteArrayInputStream(j.toByteArray())); return f;
        } finally { t.delete(); }
    }
    private InputStream local(int id) throws Exception {
        JSONObject s = picked.get(id); if (s == null) throw new FileNotFoundException();
        Uri u = Uri.parse(s.getString("uri")); Bitmap b = null;
        try {
            Class<?> sz = Class.forName("android.util.Size");
            b = (Bitmap) ContentResolver.class.getMethod("loadThumbnail", Uri.class, sz, CancellationSignal.class)
                .invoke(getContentResolver(), u, sz.getConstructor(int.class, int.class).newInstance(256, 256), null);
        } catch (Exception e) { /* provider has no thumbnails */ }
        if (b == null) {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            InputStream i = getContentResolver().openInputStream(u); try { BitmapFactory.decodeStream(i, null, o); } finally { i.close(); }
            o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.min(o.outWidth, o.outHeight) / 256))); o.inJustDecodeBounds = false;
            i = getContentResolver().openInputStream(u); try { b = BitmapFactory.decodeStream(i, null, o); } finally { i.close(); }
        }
        if (b == null) throw new FileNotFoundException();
        ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 82, o);
        return new ByteArrayInputStream(o.toByteArray());
    }
}
