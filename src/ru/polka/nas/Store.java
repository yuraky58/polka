// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.IOException;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

/** Saved NAS list. Passwords and 2FA device tokens are encrypted with a key that never leaves Android Keystore. */
final class Store {
    private static final String ALIAS = "polka";
    private static final Map<String, Syno> live = new ConcurrentHashMap<String, Syno>();
    /** Every screen and background job makes a Store of its own, so they share one lock: two changes at once must not undo each other. */
    private static final Object LOCK = new Object();
    private final SharedPreferences p;

    Store(Context c) {
        p = c.getSharedPreferences("conn", Context.MODE_PRIVATE); final SharedPreferences w = WatchJob.prefs(c.getApplicationContext());
        if (Syno.sink == null) Syno.sink = new Syno.Sink() { public void signed(long at) { synchronized (LOCK) { StringBuilder b = new StringBuilder(); for (String s : w.getString("own", "").split(",")) if (s.length() > 0 && at - Long.parseLong(s) < 2 * 86400000L) b.append(s).append(','); w.edit().putString("own", b.toString() + at).commit(); } } };
        if (p.contains("url")) try { // version 1.0 kept a single NAS in separate fields
            JSONObject o = new JSONObject().put("id", UUID.randomUUID().toString());
            for (String k : new String[] { "url", "user", "pass", "device", "pin" }) if (p.contains(k)) o.put(k, p.getString(k, null));
            p.edit().clear().putString("list", new JSONArray().put(o).toString()).putString("current", o.getString("id")).commit();
        } catch (JSONException e) { }
    }
    JSONArray list() { try { return new JSONArray(p.getString("list", "[]")); } catch (JSONException e) { return new JSONArray(); } }
    JSONObject find(String id) {
        JSONArray a = list();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(id)) return a.optJSONObject(i);
        return null;
    }
    /** ANY: Proxmox stands by itself only while there is no NAS; next to one it is a service of it and never the current one. */
    String currentId() { String id = p.getString("current", ""); JSONObject o = id.length() == 0 ? null : find(id); String n = o != null && Pve.is(o.optString("url")) ? firstNas() : null; return n == null ? id : n; }
    private String firstNas() { JSONArray a = list(); for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x != null && !Pve.is(x.optString("url"))) return x.optString("id"); } return null; }
    void current(String id) { p.edit().putString("current", id).apply(); }
    private void put(JSONObject o, boolean remove) throws JSONException { synchronized (LOCK) {
        JSONArray a = list(), b = new JSONArray(); boolean done = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            if (!x.optString("id").equals(o.optString("id"))) b.put(x); else if (!remove) { b.put(o); done = true; }
        }
        if (!done && !remove) b.put(o);
        p.edit().putString("list", b.toString()).commit();
    } }
    void set(String id, String key, Object v) throws JSONException { synchronized (LOCK) { JSONObject o = find(id); if (o != null) put(o.put(key, v), false); } }
    void home(String id, String url, String pin) throws JSONException { synchronized (LOCK) {
        JSONObject o = find(id); if (o == null) return; o.remove("home"); o.remove("homePin"); o.remove("homeSure");
        if (url != null) { o.put("home", url); if (pin != null) o.put("homePin", pin); } put(o, false);
    } }
    /** Another main address for the same NAS and account: everything that hangs on its id stays. */
    void main(String id, String url, String pin, Syno s) throws Exception { synchronized (LOCK) { JSONObject o = find(id); if (o == null) return; o.put("url", url); o.remove("pin"); if (pin != null) o.put("pin", pin); o.remove("qc"); if (s.quickId() != null) o.put("qc", s.quickId()); if (o.has("home") && s.homePin() != null) o.put("homePin", s.homePin());
        String dev = s.device(); if (o.has("pass") && dev != null) o.put("device", seal(dev)); put(o, false); s.im = null; link(o, s); live.put(id, s); Qbit q = bits.get(id); if (q != null) q.nas = s; } }
    void quick(String id, String qc) throws JSONException { synchronized (LOCK) { JSONObject o = find(id); if (o == null) return; o.remove("qc"); if (qc != null) o.put("qc", qc); put(o, false); } }
    /** qBittorrent of this NAS; its password is sealed like the one of DSM. */
    private static final Map<String, Qbit> bits = new ConcurrentHashMap<String, Qbit>();
    void qbit(String id, String url, String user, String pass, String pin) throws Exception { Qbit q = null; JSONObject b = null; if (url != null) { q = new Qbit(url, user, pass, pin); q.nas = live.get(id); q.version(); b = new JSONObject().put("url", url).put("user", user).put("pass", seal(pass)); if (pin != null) b.put("pin", pin); }
        synchronized (LOCK) { JSONObject o = find(id); if (o == null) return; if (b == null) { o.remove("qb"); bits.remove(id); } else { o.put("qb", b); bits.put(id, q); } put(o, false); } }
    Qbit qbit(String id) throws IOException { synchronized (LOCK) { Qbit q = bits.get(id); if (q != null) { q.nas = live.get(id); return q; } JSONObject o = find(id), b = o == null ? null : o.optJSONObject("qb"); String pw = b == null ? null : unseal(b.optString("pass")); if (pw == null) throw new IOException("QB unset"); q = new Qbit(b.optString("url"), b.optString("user"), pw, b.has("pin") ? b.optString("pin") : null); q.nas = live.get(id); bits.put(id, q); return q; } }
    /** Immich of this NAS: two addresses and a key, which is sealed like the password of DSM. */
    private static Immich imMake(JSONObject b) throws IOException { String k = b == null ? null : unseal(b.optString("key")); if (k == null) return null; return new Immich(b.optString("url"), b.optString("home"), k, b.has("pin") ? b.optString("pin") : null, b.has("homePin") ? b.optString("homePin") : null); }
    private static Syno link(JSONObject o, Syno s) { if (s != null && s.im == null && o != null && o.has("im")) try { Immich i = imMake(o.optJSONObject("im")); if (i != null) { i.nas = s; s.im = i; } } catch (IOException e) { } return s; }
    /** Kept only when it has answered by every address as one and the same account. key null: the one that is there. */
    JSONObject immich(String id, String url, String home, String key, String pin, String homePin) throws Exception {
        Syno s = syno(id); JSONObject old = find(id) == null ? null : find(id).optJSONObject("im"); if (key == null) { key = old == null ? null : unseal(old.optString("key")); if (key == null) throw new IOException("IM key"); }
        Immich a = new Immich(url, null, key, pin, null); a.nas = s; JSONObject who = a.who(); String at = "";
        if (home != null && home.length() > 0) { Immich b = new Immich(home, null, key, homePin, null); b.nas = s; at = b.base; if (!b.who().getString("id").equals(who.getString("id"))) throw new IOException("IM other"); }
        JSONObject b = new JSONObject().put("url", a.base).put("home", at).put("key", seal(key)).put("user", who.optString("name")).put("uid", who.getString("id")).put("version", who.optString("version")); if (pin != null) b.put("pin", pin); if (homePin != null) b.put("homePin", homePin);
        synchronized (LOCK) { JSONObject o = find(id); if (o == null) return who; put(o.put("im", b), false); s.im = null; link(o, s); } return who;
    }
    void immichDrop(String id) throws JSONException { synchronized (LOCK) { JSONObject o = find(id); if (o == null) return; o.remove("im"); put(o, false); Syno s = live.get(id); if (s != null) s.im = null; } }
    /** Sonarr, Radarr, Lidarr and Seerr of this NAS: any number, each with an id of its own. Keys and passwords are sealed like the one of DSM. */
    private static final Map<String, Arr> arrs = new ConcurrentHashMap<String, Arr>();
    private static JSONObject arrOf(JSONObject o, String sv) { JSONArray l = o == null ? null : o.optJSONArray("arr"); for (int i = 0; l != null && i < l.length(); i++) if (l.optJSONObject(i).optString("id").equals(sv)) return l.optJSONObject(i); return null; }
    private static Arr arrMake(JSONObject b) throws IOException { String k = b.has("key") ? unseal(b.optString("key")) : "", pw = b.has("pass") ? unseal(b.optString("pass")) : ""; if (k == null || pw == null) throw new IOException("ARR unset"); return new Arr(b.optString("kind"), b.optString("url"), k, b.optString("user"), pw, b.optBoolean("jelly"), b.has("pin") ? b.optString("pin") : null); }
    /** Tries the service first and keeps it only when it has answered as what it is said to be. sv: null for a new one. key and pass null: as before. */
    JSONObject arrSet(String id, String sv, String kind, String name, String url, String key, String user, String pass, boolean jelly, String pin) throws Exception {
        JSONObject was = arrOf(find(id), sv), b = new JSONObject().put("id", was == null ? UUID.randomUUID().toString() : sv).put("kind", kind).put("name", name).put("url", url).put("user", user).put("jelly", jelly); if (pin != null) b.put("pin", pin);
        if (key != null && key.length() > 0) b.put("key", seal(key)); else if (key == null && was != null && was.has("key")) b.put("key", was.get("key")); if (pass != null && pass.length() > 0) b.put("pass", seal(pass)); else if (pass == null && was != null && was.has("pass")) b.put("pass", was.get("pass"));
        if (pin == null && was != null && was.has("pin") && was.optString("url").equals(url)) b.put("pin", was.get("pin")); Arr a = arrMake(b); a.nas = live.get(id); JSONObject who = a.who(); b.put("version", who.optString("version"));
        synchronized (LOCK) { JSONObject o = find(id); if (o == null) return who; JSONArray l = o.optJSONArray("arr"), n = new JSONArray(); boolean done = false; for (int i = 0; l != null && i < l.length(); i++) if (l.getJSONObject(i).optString("id").equals(b.getString("id"))) { n.put(b); done = true; } else n.put(l.get(i)); if (!done) n.put(b); put(o.put("arr", n), false); arrs.put(id + b.getString("id"), a); }
        return who.put("id", b.getString("id"));
    }
    void arrName(String id, String sv, String name) throws JSONException { synchronized (LOCK) { JSONObject o = find(id), b = arrOf(o, sv); if (b != null) { b.put("name", name); put(o, false); } } }
    void arrDrop(String id, String sv) throws JSONException { Arr old = arrs.get(id + sv); if (old != null) old.bye(); synchronized (LOCK) { arrs.remove(id + sv); JSONObject o = find(id); JSONArray l = o == null ? null : o.optJSONArray("arr"), n = new JSONArray(); if (l == null) return; for (int i = 0; i < l.length(); i++) if (!l.getJSONObject(i).optString("id").equals(sv)) n.put(l.get(i)); if (n.length() > 0) o.put("arr", n); else o.remove("arr"); put(o, false); } }
    Arr arr(String id, String sv) throws IOException { synchronized (LOCK) { Arr a = arrs.get(id + sv); if (a == null) { JSONObject b = arrOf(find(id), sv); if (b == null) throw new IOException("ARR unset"); a = arrMake(b); arrs.put(id + sv, a); } a.nas = live.get(id); return a; } }
    private static void arrGone(String id) { for (String k : new ArrayList<String>(arrs.keySet())) if (k.startsWith(id)) arrs.remove(k); }
    private static JSONArray arrOpen(JSONObject x) throws JSONException { JSONArray l = x.optJSONArray("arr"), n = new JSONArray(); for (int i = 0; l != null && i < l.length(); i++) { JSONObject b = l.getJSONObject(i); n.put(new JSONObject().put("id", b.optString("id")).put("kind", b.optString("kind")).put("name", b.optString("name")).put("url", b.optString("url")).put("user", b.optString("user")).put("jelly", b.optBoolean("jelly")).put("byKey", b.has("key")).put("version", b.optString("version"))); } return n; }
    String password(String id) { JSONObject o = find(id); return o == null || !o.has("pass") ? null : unseal(o.optString("pass")); }
    void remove(String id) throws JSONException {
        put(new JSONObject().put("id", id), true); live.remove(id); bits.remove(id); arrGone(id);
        JSONArray a = list(); if (id.equals(currentId())) current(a.length() > 0 ? a.getJSONObject(0).getString("id") : "");
    }
    /** What the UI may know: no secrets. */
    JSONArray open() throws JSONException {
        JSONArray a = list(), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            b.put(new JSONObject().put("id", x.getString("id")).put("url", x.getString("url")).put("user", x.getString("user")).put("name", x.optString("name")).put("at", x.optString("at")).put("sys", x.optString("sys")).put("sudo", x.optBoolean("sudo"))
                .put("model", x.optString("model")).put("macs", x.optJSONArray("macs")).put("wol", x.optJSONObject("wol")).put("home", x.optString("home")).put("qc", x.optString("qc")).put("qb", x.has("qb") ? new JSONObject().put("url", x.getJSONObject("qb").optString("url")).put("user", x.getJSONObject("qb").optString("user")) : JSONObject.NULL).put("arr", arrOpen(x)).put("im", x.has("im") ? new JSONObject().put("url", x.getJSONObject("im").optString("url")).put("home", x.getJSONObject("im").optString("home")).put("user", x.getJSONObject("im").optString("user")).put("version", x.getJSONObject("im").optString("version")) : JSONObject.NULL).put("signed", live.containsKey(x.getString("id")) || x.has("pass")));
        }
        return b;
    }
    String login(String url, String user, String pass, String otp, boolean keep, String pin) throws Exception {
        JSONObject o = null; JSONArray a = list();
        for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); if (x.optString("url").equals(url) && x.optString("user").equals(user)) o = x; }
        if (o == null) o = new JSONObject().put("id", UUID.randomUUID().toString()).put("url", url).put("user", user);
        if (pin == null && o.has("pin")) pin = o.getString("pin");
        Syno s = new Syno(url, user, pass, o.has("device") ? unseal(o.getString("device")) : null, pin);
        if (o.has("home")) { s.home(o.getString("home"), o.optString("homePin", null)); s.demand(o.optBoolean("homeSure")); } if (o.has("qc")) s.quick(o.getString("qc"));
        String dev = s.login(otp); JSONObject now = find(o.getString("id")); if (now != null) o = now; // something may have been saved while the NAS was answering
        o.remove("pass"); o.remove("device"); if (pin != null) o.put("pin", pin);
        if (keep) { o.put("pass", seal(pass)); if (dev != null) o.put("device", seal(dev)); }
        String id = o.getString("id"); put(o, false); link(o, s); live.put(id, s); current(id);
        return id;
    }
    private static Other other(JSONObject o, String pw) throws IOException { if (Pve.is(o.optString("url"))) return new Pve(o.optString("url"), o.optString("user"), pw, o.has("pin") ? o.optString("pin") : null); return any(o, pw); }
    private static Any any(JSONObject o, String pw) throws IOException { Any a = new Any(o.optString("url"), o.optString("user"), pw, o.has("sshKey") ? o.optString("sshKey") : null, o.optString("at")); a.sudo = o.optBoolean("sudo"); return a.as(o.optString("sys")); }
    /** ANY: signs in to a NAS that is not Synology. It is kept only when it has let us in. */
    void any(String url, String user, String pass, String key, String at, String sys, boolean keep) throws Exception {
        JSONObject o = null; JSONArray a = list(); for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); if (x.optString("url").equals(url) && x.optString("user").equals(user)) o = x; } if (o == null) o = new JSONObject().put("id", UUID.randomUUID().toString()).put("url", url).put("user", user);
        if (key != null) o.put("sshKey", key); o.put("at", at).put("sys", sys); Any s = any(o, pass); s.login(""); JSONObject now = find(o.getString("id")); if (now != null) o = now; if (key != null) o.put("sshKey", key); o.put("sys", sys); o.put("at", s.shown()); o.put("model", s.kind().length() > 0 ? s.kind() : "Linux"); o.remove("pass"); if (keep) o.put("pass", seal(pass));
        String id = o.getString("id"); put(o, false); Syno old = live.put(id, s); link(o, s); if (old != null && old != s) old.logout(); current(id);
    }
    /** ANY: Proxmox, in the same way. pin: the certificate that the person has confirmed. */
    void pve(String url, String user, String pass, String pin, boolean keep) throws Exception {
        JSONObject o = null; JSONArray a = list(); for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); if (x.optString("url").equals(url) && x.optString("user").equals(user)) o = x; } if (o == null) o = new JSONObject().put("id", UUID.randomUUID().toString()).put("url", url).put("user", user);
        if (pin != null) o.put("pin", pin); Pve s = new Pve(url, user, pass, o.has("pin") ? o.optString("pin") : null); s.login(""); JSONObject now = find(o.getString("id")); if (now != null) o = now; if (pin != null) o.put("pin", pin); o.put("model", "Proxmox VE"); o.remove("pass"); if (keep) o.put("pass", seal(pass));
        String id = o.getString("id"); put(o, false); Syno old = live.put(id, s); link(o, s); if (old != null && old != s) old.logout(); if (firstNas() == null) current(id);
    }
    /** ANY: the rights of an administrator on this NAS, given or taken back by the person. */
    void sudo(String id, boolean on) throws JSONException { set(id, "sudo", on); Syno s = live.get(id); if (s instanceof Any) ((Any) s).sudo = on; }
    /** An address and an account stay in the list, the password goes away. */
    Syno forget(String id) throws JSONException { dropKey(id); synchronized (LOCK) { JSONObject o = find(id); if (o != null) { o.remove("pass"); o.remove("device"); o.remove("qb"); o.remove("arr"); o.remove("im"); put(o, false); } bits.remove(id); arrGone(id); return live.remove(id); } }

    Syno syno(String id) throws IOException { synchronized (LOCK) {
        Syno s = live.get(id); if (s != null) return s;
        JSONObject o = find(id); String pw = o == null || !o.has("pass") ? null : unseal(o.optString("pass"));
        if (pw == null) throw new Syno.ApiError(400, "SYNO.API.Auth");
        s = Other.is(o.optString("url")) ? other(o, pw) : /* ANY */ new Syno(o.optString("url"), o.optString("user"), pw, o.has("device") ? unseal(o.optString("device")) : null, o.has("pin") ? o.optString("pin") : null);
        if (o.has("home")) { s.home(o.optString("home"), o.optString("homePin", null)); s.demand(o.optBoolean("homeSure")); } if (o.has("qc")) s.quick(o.optString("qc"));
        link(o, s); live.put(id, s); return s;
    } }

    private static String unseal(String s) {
        try {
            byte[] b = Base64.decode(s, Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, b, 0, 12));
            return new String(c.doFinal(b, 12, b.length - 12), "UTF-8");
        } catch (Exception e) { return null; }
    }
    private static String seal(String v) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = c.getIV(), d = c.doFinal(v.getBytes("UTF-8")), o = new byte[12 + d.length];
        System.arraycopy(iv, 0, o, 0, 12); System.arraycopy(d, 0, o, 12, d.length);
        return Base64.encodeToString(o, Base64.NO_WRAP);
    }
    // ---- the key for SSH: one per NAS, made in the keystore and never leaving it
    private static KeyStore vault() throws Exception { KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null); return k; }
    synchronized Own key(String id, boolean make) throws Exception {
        String at = "ssh-" + id; KeyStore k = vault();
        if (!k.containsAlias(at)) { if (!make) return null; java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("EC", "AndroidKeyStore"); g.initialize(new KeyGenParameterSpec.Builder(at, KeyProperties.PURPOSE_SIGN).setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build()); g.generateKeyPair(); k = vault(); }
        return new Own((java.security.PrivateKey) k.getKey(at, null), k.getCertificate(at).getPublicKey());
    }
    /** The key, if the NAS has let the phone in with it before. */
    Own ownKey(String id) { JSONObject o = find(id); if (o == null || !o.optBoolean("sshOwn")) return null; try { return key(id, false); } catch (Exception e) { return null; } }
    void dropKey(String id) { try { set(id, "sshOwn", false); } catch (JSONException e) { } try { vault().deleteEntry("ssh-" + id); } catch (Exception e) { } }
    private static synchronized SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        SecretKey k = (SecretKey) ks.getKey(ALIAS, null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
}
