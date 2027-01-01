// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.net.http.*;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.security.cert.*;

/** The whole DSM desktop in a window of the app, for settings that have no screen of their own. */
public class DsmActivity extends Activity {
    private WebView web; private ValueCallback<Uri[]> chooser; private boolean picking; private Uri door;
    private static int port(Uri u) { return u.getPort() > 0 ? u.getPort() : "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80; }
    /** The same address to the port: a page of the same host over plain http, or of another service there, is not this DSM. */
    private boolean ours(Uri a) { return door.getHost() != null && door.getHost().equalsIgnoreCase(a.getHost()) && String.valueOf(door.getScheme()).equalsIgnoreCase(a.getScheme()) && port(door) == port(a); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getSharedPreferences("app", MODE_PRIVATE).getBoolean("lock", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        final Syno s; try { s = new Store(this).syno(getIntent().getStringExtra("nas")); } catch (Exception e) { finish(); return; }
        final Pve pve = s instanceof Pve ? (Pve) s : null; final String see = getIntent().getStringExtra("pve"); if (pve != null && see == null) { finish(); return; } /* ANY */ final String arc = getIntent().getStringExtra("arc"); final String at = pve != null ? pve.door() : getIntent().getStringExtra("at") != null ? getIntent().getStringExtra("at") : s.at(), sid = pve != null ? null : s.session(at); door = Uri.parse(at);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setBackgroundColor(0xFF14171F); l.setFitsSystemWindows(true);
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this); t.setText(pve != null ? getIntent().getStringExtra("title") : arc != null ? "ARC Control" : Say.t("DSM целиком")); t.setTextColor(0xFFF3F4FA); t.setTextSize(17); int d = Math.round(getResources().getDisplayMetrics().density * 16); t.setPadding(d, 0, d, 0);
        Button x = new Button(this, null, android.R.attr.borderlessButtonStyle); x.setText(Say.t("Закрыть")); x.setAllCaps(false); x.setTextColor(0xFFA98BFF);
        x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); bar.addView(x); l.addView(bar);
        web = new WebView(this); l.addView(web, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(l);
        WebSettings w = web.getSettings(); w.setJavaScriptEnabled(true); w.setDomStorageEnabled(true); w.setAllowFileAccess(false); w.setAllowContentAccess(false); w.setGeolocationEnabled(false);
        w.setUseWideViewPort(true); w.setLoadWithOverviewMode(true); w.setSupportZoom(true); w.setBuiltInZoomControls(true); w.setDisplayZoomControls(false);
        if (arc == null && pve == null) w.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"); // the phone page of DSM has no control panel
        if (!at.startsWith("https:")) Toast.makeText(this, Say.t("NAS открыт без шифрования. Не вводите здесь пароли."), Toast.LENGTH_LONG).show();
        web.setWebViewClient(new WebViewClient() {
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { finish(); return true; }
            /** The page of ARC Control takes the token of the session from the DSM desktop around it; here there is no desktop, so the token is put in by hand. */
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri a = r.getUrl(); if (arc == null || !r.isForMainFrame() || !(ours(a) && "/webman/3rdparty/arc-control/ui/index.html".equals(a.getPath()))) return null;
                try { String h = new String(s.arcPage(), "UTF-8"); int i = h.indexOf("<head>"); if (i < 0) return null; String js = "<script>window.SYNO={SDS:{Session:{SynoToken:" + (s.token() == null ? "null" : org.json.JSONObject.quote(s.token()).replace("</", "<\\/")) + "}}};try{if(localStorage.getItem('darkMode')===null)localStorage.setItem('darkMode','" + getIntent().getBooleanExtra("dark", true) + "')}catch(e){}</script>"; return new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream((h.substring(0, i + 6) + js + h.substring(i + 6)).getBytes("UTF-8"))); }
                catch (Exception e) { return new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream(("<meta name=viewport content='width=device-width'><body style='font:17px sans-serif;padding:24px;background:#14171F;color:#fff'>" + Say.t("ARC Control не открылся")).getBytes())); }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, String u) {
                Uri a = Uri.parse(u); if (ours(a)) return false;
                if ("https".equals(a.getScheme()) || "http".equals(a.getScheme())) try { startActivity(new Intent(Intent.ACTION_VIEW, a)); } catch (ActivityNotFoundException e) { }
                return true;
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                boolean ok = false;
                try { // the same certificate the user has already accepted for this NAS, and no other
                    byte[] c = SslCertificate.saveState(e.getCertificate()).getByteArray("x509-certificate");
                    X509Certificate k = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(c));
                    ok = ours(Uri.parse(e.getUrl())) && (pve != null ? pve.trusts(k, e.getPrimaryError() == SslError.SSL_IDMISMATCH) : s.known(k, e.getPrimaryError() == SslError.SSL_IDMISMATCH));
                } catch (Exception z) { }
                if (ok) h.proceed(); else { h.cancel(); Toast.makeText(DsmActivity.this, Say.t("Сертификат NAS не тот, что сохранён в Polka"), Toast.LENGTH_LONG).show(); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> c, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null); chooser = c;
                try { picking = true; startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE), 1); return true; }
                catch (ActivityNotFoundException e) { picking = false; chooser = null; return false; }
            }
        });
        web.setDownloadListener(new DownloadListener() { public void onDownloadStart(String u, String a, String c, String m, long n) { Toast.makeText(DsmActivity.this, Say.t("Скачивание отсюда не работает. Скачайте файл на вкладке «Файлы»."), Toast.LENGTH_LONG).show(); } });
        final CookieManager c = CookieManager.getInstance(); c.setAcceptCookie(true);
        c.removeAllCookies(new ValueCallback<Boolean>() { public void onReceiveValue(Boolean z) { // after the old ones are gone
            if (web == null) return;
            if (pve != null) { try { c.setCookie(at, pve.cookie()); } catch (java.io.IOException e) { finish(); return; } web.loadUrl(at + "/?" + see); return; }
            if (s.relayed()) c.setCookie(at, "type=tunnel; path=/; Secure"); if (sid != null) c.setCookie(at, "id=" + sid + "; path=/; HttpOnly" + (at.startsWith("https") ? "; Secure" : ""));
            web.loadUrl(at + (arc != null ? "/webman/3rdparty/arc-control/ui/index.html?tab=" + arc.replaceAll("[^a-z]", "") : "/"));
        } });
    }
    @Override protected void onActivityResult(int code, int res, Intent d) {
        super.onActivityResult(code, res, d); picking = false; if (chooser == null) return;
        Uri[] u = null; ClipData c = res == RESULT_OK && d != null ? d.getClipData() : null;
        if (c != null) { u = new Uri[c.getItemCount()]; for (int i = 0; i < u.length; i++) u[i] = c.getItemAt(i).getUri(); }
        else if (res == RESULT_OK && d != null && d.getData() != null) u = new Uri[] { d.getData() };
        chooser.onReceiveValue(u); chooser = null;
    }
    /** With the lock on, an administrator's desktop is not left open behind another app. */
    @Override protected void onStop() { super.onStop(); if (!picking && !isChangingConfigurations() && getSharedPreferences("app", MODE_PRIVATE).getBoolean("lock", false)) finish(); }
    @Override protected void onDestroy() {
        super.onDestroy(); if (web == null) return;
        ((ViewGroup) web.getParent()).removeView(web); web.destroy(); web = null; CookieManager.getInstance().removeAllCookies(null);
    }
}
