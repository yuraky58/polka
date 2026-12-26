package ru.polka.nas;

import java.io.*;
import java.lang.reflect.Field;
import java.util.*;

/** Tests Stage 2 security fixes: qBittorrent foreign-Wi-Fi guard, credential wiping in RAM, and offline storage migration. */
public class SecTest {
    static int fails;
    static void ok(boolean c, String n) { System.out.println((c ? "PASS " : "FAIL ") + n); if (!c) fails++; }
    static String err(Qbit q) { try { q.version(); return "none"; } catch (Exception e) { return Errors.of(e); } }

    public static void main(String[] a) throws Exception {
        // 1. qBittorrent plain-HTTP guard when NAS is not proved at home
        Syno awayHome = new Syno("https://nas.example.com:5001", "u", "secret", null, null);
        awayHome.home("https://127.0.0.1:1", null); // unreachable home address -> not atHome()
        Qbit q1 = new Qbit("http://127.0.0.1:1", "admin", "qbpass", null);
        q1.bind(awayHome);
        ok(err(q1).equals("qb:away"), "Qbit blocks plain http when NAS home address on same host is not confirmed");

        Syno awayBase = new Syno("https://127.0.0.1:1", "u", "secret", null, null); // no separate home, https base unreachable
        Qbit q2 = new Qbit("http://127.0.0.1:1", "admin", "qbpass", null);
        q2.bind(awayBase);
        ok(err(q2).equals("qb:away"), "Qbit blocks plain http when NAS https base on same host fails TLS check");

        // HTTPS qBittorrent or different host (e.g. VPN) is not blocked by checkSafe
        boolean httpsAllowed = true;
        try { Qbit.checkSafe("https://127.0.0.1:8443", awayHome); } catch (IOException e) { httpsAllowed = false; }
        ok(httpsAllowed, "Qbit.checkSafe allows https qBittorrent");

        boolean otherHostAllowed = true;
        try { Qbit.checkSafe("http://10.9.0.5:8080", awayHome); } catch (IOException e) { otherHostAllowed = false; }
        ok(otherHostAllowed, "Qbit.checkSafe does not block unrelated host");

        // 2. Credential wiping in RAM for Syno and Qbit
        Syno s = new Syno("https://127.0.0.1:1", "u", "MySecretPass!", "dev-token", null);
        s.wipe();
        Field sp = Syno.class.getDeclaredField("pass"); sp.setAccessible(true);
        char[] sc = (char[]) sp.get(s);
        boolean synoZeroed = sc != null && sc.length > 0;
        for (int i = 0; sc != null && i < sc.length; i++) if (sc[i] != '\0') synoZeroed = false;
        String loginAfterWipe = "none";
        try { s.login(""); } catch (Exception e) { loginAfterWipe = Errors.of(e); }
        ok(synoZeroed && loginAfterWipe.equals("auth:400"), "Syno.wipe zeros pass char[] and refuses further login");

        Qbit q = new Qbit("http://127.0.0.1:1", "admin", "QbSecret!", null);
        q.wipe();
        Field qp = Qbit.class.getDeclaredField("pass"); qp.setAccessible(true);
        char[] qc = (char[]) qp.get(q);
        boolean qbitZeroed = qc != null && qc.length > 0;
        for (int i = 0; qc != null && i < qc.length; i++) if (qc[i] != '\0') qbitZeroed = false;
        ok(qbitZeroed && err(q).equals("qb:unset"), "Qbit.wipe zeros pass char[] and refuses further calls");

        // 3. Mirror.migrate moves legacy external files to private internal dir without overwriting existing ones
        File tmp = new File(System.getProperty("java.io.tmpdir"), "polkamig-" + System.nanoTime());
        File from = new File(tmp, "ext"), to = new File(tmp, "int");
        try {
            new File(from, "folder/sub").mkdirs();
            write(new File(from, "folder/sub/a.txt"), "old-a");
            write(new File(from, "folder/keep.txt"), "old-keep");
            write(new File(from, "idx.json"), "{}");
            new File(to, "folder").mkdirs();
            write(new File(to, "folder/keep.txt"), "new-keep");

            Mirror.migrate(from, to);
            ok(!from.exists()
                && read(new File(to, "folder/sub/a.txt")).equals("old-a")
                && read(new File(to, "folder/keep.txt")).equals("new-keep")
                && read(new File(to, "idx.json")).equals("{}"),
                "Mirror.migrate moves legacy files, keeps newer target files, and cleans source");

            // No-op on missing / same dir
            Mirror.migrate(null, to);
            Mirror.migrate(to, to);
            ok(read(new File(to, "folder/keep.txt")).equals("new-keep"), "Mirror.migrate handles null and same-dir safely");
        } finally {
            Mirror.wipe(tmp);
        }

        System.exit(fails == 0 ? 0 : 1);
    }

    private static void write(File f, String s) throws IOException {
        FileOutputStream o = new FileOutputStream(f); try { o.write(s.getBytes("UTF-8")); } finally { o.close(); }
    }
    private static String read(File f) throws IOException {
        FileInputStream i = new FileInputStream(f); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[1024]; int n;
        try { while ((n = i.read(b)) > 0) o.write(b, 0, n); } finally { i.close(); }
        return new String(o.toByteArray(), "UTF-8");
    }
}
