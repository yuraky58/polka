// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.*;
import java.math.BigInteger;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.util.*;

/** The key this phone signs in to SSH with: ECDSA P-256. The private half may live in the Android keystore, which signs with it but never gives it out. No Android classes here. */
final class Own implements ru.polka.jsch.Identity {
    static final String KIND = "ecdsa-sha2-nistp256";
    private final PrivateKey secret; private final byte[] blob;
    Own(PrivateKey secret, PublicKey open) { this.secret = secret; this.blob = blob((ECPublicKey) open); }

    private static void put(ByteArrayOutputStream o, byte[] b) { int n = b.length; o.write(n >>> 24); o.write(n >>> 16); o.write(n >>> 8); o.write(n); o.write(b, 0, n); }
    private static byte[] bytes(String s) { byte[] b = new byte[s.length()]; for (int i = 0; i < b.length; i++) b[i] = (byte) s.charAt(i); return b; }
    private static void fixed(BigInteger v, byte[] to, int at) { byte[] b = v.toByteArray(); int n = Math.min(32, b.length); System.arraycopy(b, b.length - n, to, at + 32 - n, n); }
    /** RFC 5656, 3.1: the kind, the curve and the point without compression. */
    static byte[] blob(ECPublicKey k) {
        byte[] q = new byte[65]; q[0] = 4; fixed(k.getW().getAffineX(), q, 1); fixed(k.getW().getAffineY(), q, 33);
        ByteArrayOutputStream o = new ByteArrayOutputStream(); put(o, bytes(KIND)); put(o, bytes("nistp256")); put(o, q); return o.toByteArray();
    }
    /** RFC 5656, 3.1.2: Java gives the two numbers in DER, SSH wants them as mpint. */
    static byte[] ssh(byte[] der) {
        int p = 2; if ((der[1] & 255) > 127) p += der[1] & 127; ByteArrayOutputStream rs = new ByteArrayOutputStream();
        for (int i = 0; i < 2; i++) { int n = der[p + 1] & 255; put(rs, new BigInteger(Arrays.copyOfRange(der, p + 2, p + 2 + n)).toByteArray()); p += 2 + n; }
        ByteArrayOutputStream o = new ByteArrayOutputStream(); put(o, bytes(KIND)); put(o, rs.toByteArray()); return o.toByteArray();
    }
    /** The line for authorized_keys. */
    static String line(byte[] blob) {
        String abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder b = new StringBuilder(KIND).append(' ');
        for (int i = 0; i < blob.length; i += 3) { int left = blob.length - i, v = (blob[i] & 255) << 16 | (left > 1 ? (blob[i + 1] & 255) << 8 : 0) | (left > 2 ? blob[i + 2] & 255 : 0); b.append(abc.charAt(v >> 18)).append(abc.charAt(v >> 12 & 63)).append(left > 1 ? abc.charAt(v >> 6 & 63) : '=').append(left > 2 ? abc.charAt(v & 63) : '='); }
        return b.append(" polka-android").toString();
    }
    String line() { return line(blob); }
    /** Adds the key for the user who runs it. 11: this account has no home folder, 12: it cannot be written to. */
    static String install(String line) { return "umask 077; [ -n \"$HOME\" ] && [ \"$HOME\" != / ] && cd \"$HOME\" 2>/dev/null || exit 11; mkdir -p .ssh && chmod 700 .ssh && touch .ssh/authorized_keys || exit 12; k=" + Ssh.quote(line) + "; f=.ssh/authorized_keys; if ! grep -qxF \"$k\" $f; then [ -s $f ] && [ -n \"$(tail -c1 $f)\" ] && echo >> $f; echo \"$k\" >> $f || exit 12; fi; chmod 600 $f"; }
    /** Takes the key off again and leaves the other lines as they are. */
    static String uninstall(String line) { return "f=\"$HOME/.ssh/authorized_keys\"; [ -f \"$f\" ] || exit 0; umask 077; grep -vxF " + Ssh.quote(line) + " \"$f\" > \"$f.polka\"; [ $? -lt 2 ] && cat \"$f.polka\" > \"$f\"; r=$?; rm -f \"$f.polka\"; exit $r"; }

    public boolean setPassphrase(byte[] p) { return true; }
    public byte[] getPublicKeyBlob() { return blob; }
    public byte[] getSignature(byte[] data) { return getSignature(data, KIND); }
    public byte[] getSignature(byte[] data, String alg) { try { java.security.Signature s = java.security.Signature.getInstance("SHA256withECDSA"); s.initSign(secret); s.update(data); return ssh(s.sign()); } catch (GeneralSecurityException e) { return null; } }
    @SuppressWarnings("deprecation") public boolean decrypt() { return true; }
    public String getAlgName() { return KIND; }
    public String getName() { return "polka"; }
    public boolean isEncrypted() { return false; }
    public void clear() { }
}
