// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import android.app.job.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Saves the address book to the NAS as a vCard file, by hand or once a week. */
public class Contacts extends JobService {
    private static final int JOB = 10;
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("contacts", MODE_PRIVATE); }
    static boolean allowed(Context c) { return c.checkSelfPermission("android.permission.READ_CONTACTS") == 0; }
    static JSONObject json(Context c) throws JSONException {
        SharedPreferences p = prefs(c); return new JSONObject().put("on", p.getBoolean("on", false)).put("nas", p.getString("nas", "")).put("dir", p.getString("dir", Say.t("/home/Polka/Контакты"))).put("last", p.getLong("last", 0)).put("count", p.getInt("count", 0)).put("error", p.getString("error", "")).put("allowed", allowed(c));
    }
    static void configure(Context c, boolean on, String nas, String dir) {
        SharedPreferences.Editor e = prefs(c).edit(); if (!nas.equals(prefs(c).getString("nas", ""))) e.clear(); e.putBoolean("on", on).putString("nas", nas).putString("dir", dir).commit();
        JobScheduler js = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE); js.cancel(JOB);
        if (on) js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, Contacts.class)).setPeriodic(7 * 86400000L).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).build());
    }
    static void forget(Context c, String nas) { if (nas.equals(prefs(c).getString("nas", ""))) { configure(c, false, nas, Say.t("/home/Polka/Контакты")); prefs(c).edit().clear().commit(); } }

    /** Returns how many contacts were written. */
    static synchronized int save(Context c, Syno s, String dir) throws IOException {
        if (!allowed(c)) throw new IOException("PERMISSION");
        List<String> keys = new ArrayList<String>(); ContentResolver r = c.getContentResolver();
        Cursor q = r.query(ContactsContract.Contacts.CONTENT_URI, new String[] { "lookup" }, null, null, null);
        try { while (q != null && q.moveToNext()) if (q.getString(0) != null) keys.add(q.getString(0)); } finally { if (q != null) q.close(); }
        if (keys.isEmpty()) return 0;
        final File f = File.createTempFile("contacts", null, c.getCacheDir());
        try {
            OutputStream o = new BufferedOutputStream(new FileOutputStream(f));
            try { for (int i = 0; i < keys.size(); i += 50) { // the keys travel in one address, so not all at once
                StringBuilder k = new StringBuilder(); for (String x : keys.subList(i, Math.min(keys.size(), i + 50))) k.append(k.length() > 0 ? ":" : "").append(x);
                InputStream in = r.openInputStream(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, Uri.encode(k.toString()))); if (in == null) throw new FileNotFoundException();
                try { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { in.close(); }
            } } finally { o.close(); }
            if (f.length() == 0) throw new IOException("STORAGE");
            s.upload(dir, Say.t("Контакты {0}.vcf", new SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.ROOT).format(new Date())), f.length(), System.currentTimeMillis(), true, new Syno.Source() { public InputStream open() throws IOException { return new FileInputStream(f); } }, new Syno.Progress() { public void at(long d) { } });
            prefs(c).edit().putLong("last", System.currentTimeMillis()).putInt("count", keys.size()).putString("error", "").commit(); return keys.size();
        } finally { f.delete(); }
    }
    @Override public boolean onStartJob(final JobParameters p) {
        new Thread() { public void run() { SharedPreferences f = prefs(Contacts.this);
            try { Syno s = new Store(Contacts.this).syno(f.getString("nas", "")); try { s.checkHome(); } catch (IOException e) { /* not at home */ } save(Contacts.this, s, f.getString("dir", Say.t("/home/Polka/Контакты"))); }
            catch (Exception e) { f.edit().putString("error", "PERMISSION".equals(e.getMessage()) ? "permission" : Errors.of(e)).commit(); }
            jobFinished(p, false);
        } }.start(); return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
}
