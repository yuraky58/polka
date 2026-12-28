// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
package ru.polka.nas;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.*;
import java.util.Arrays;

/** Curve25519 for SSH (RFC 7748 and 8032): Android offers it only since version 13, and the NAS may accept nothing else. */
public final class Curve {
    private static final BigInteger ONE = BigInteger.ONE, ZERO = BigInteger.ZERO, TWO = BigInteger.valueOf(2), P = ONE.shiftLeft(255).subtract(BigInteger.valueOf(19)),
        L = ONE.shiftLeft(252).add(new BigInteger("27742317777372353535851937790883648493")), D = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P), I = TWO.modPow(P.subtract(ONE).shiftRight(2), P);
    private static BigInteger m(BigInteger a, BigInteger b) { return a.multiply(b).mod(P); }
    private static BigInteger num(byte[] le) { byte[] b = new byte[le.length]; for (int i = 0; i < b.length; i++) b[i] = le[b.length - 1 - i]; return new BigInteger(1, b); }
    private static byte[] le(BigInteger n) { byte[] b = n.toByteArray(), r = new byte[32]; for (int i = 0; i < b.length && i < 32; i++) r[i] = b[b.length - 1 - i]; return r; }

    /** The u coordinate of k times the point u. */
    static byte[] mult(byte[] key, byte[] point) {
        byte[] k = key.clone(), q = point.clone(); k[0] &= 248; k[31] &= 127; k[31] |= 64; q[31] &= 127; BigInteger x1 = num(q).mod(P), x2 = ONE, z2 = ZERO, x3 = x1, z3 = ONE; boolean swap = false;
        for (int t = 254; t >= 0; t--) {
            boolean bit = (k[t >> 3] >> (t & 7) & 1) == 1; if (swap != bit) { BigInteger s = x2; x2 = x3; x3 = s; s = z2; z2 = z3; z3 = s; } swap = bit;
            BigInteger a = x2.add(z2), aa = m(a, a), b = x2.subtract(z2), bb = m(b, b), e = aa.subtract(bb), da = m(x3.subtract(z3), a), cb = m(x3.add(z3), b), s = da.add(cb), d = da.subtract(cb);
            x3 = m(s, s); z3 = m(x1, m(d, d)); x2 = m(aa, bb); z2 = m(e, aa.add(BigInteger.valueOf(121665).multiply(e)));
        }
        if (swap) { BigInteger s = x2; x2 = x3; x3 = s; s = z2; z2 = z3; z3 = s; } return le(m(x2, z2.modPow(P.subtract(TWO), P)));
    }

    public static final class X implements ru.polka.jsch.XDH {
        private byte[] key, pub;
        public void init(String name, int len) throws Exception { if (len != 32) throw new NoSuchAlgorithmException(name); key = new byte[32]; new SecureRandom().nextBytes(key); byte[] nine = new byte[32]; nine[0] = 9; pub = mult(key, nine); }
        public byte[] getQ() { return pub; }
        public byte[] getSecret(byte[] q) throws Exception { byte[] s = mult(key, q); if (Arrays.equals(s, new byte[32])) throw new InvalidKeyException(); return s; } // RFC 8731: all zeros must be refused
        public boolean validate(byte[] q) { return q.length == 32; }
    }

    /* Points of the Edwards curve as X, Y, Z, T. Only public data goes through here: a signature is checked, never made. */
    private static BigInteger[] add(BigInteger[] p, BigInteger[] q) {
        BigInteger a = m(p[1].subtract(p[0]), q[1].subtract(q[0])), b = m(p[1].add(p[0]), q[1].add(q[0])), c = m(m(p[3], q[3]), D.shiftLeft(1)), d = m(p[2], q[2]).shiftLeft(1), e = b.subtract(a), f = d.subtract(c), g = d.add(c), h = b.add(a);
        return new BigInteger[] { m(e, f), m(g, h), m(f, g), m(e, h) };
    }
    private static BigInteger[] times(BigInteger n, BigInteger[] p) { BigInteger[] r = { ZERO, ONE, ONE, ZERO }; for (int i = n.bitLength() - 1; i >= 0; i--) { r = add(r, r); if (n.testBit(i)) r = add(r, p); } return r; }
    private static BigInteger[] point(byte[] b) throws SignatureException {
        byte[] c = b.clone(); boolean odd = c[31] < 0; c[31] &= 127; BigInteger y = num(c); if (y.compareTo(P) >= 0) throw new SignatureException();
        BigInteger yy = m(y, y), xx = m(yy.subtract(ONE), m(D, yy).add(ONE).modPow(P.subtract(TWO), P)), x = xx.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P);
        if (!m(x, x).equals(xx)) x = m(x, I); if (!m(x, x).equals(xx) || x.signum() == 0 && odd) throw new SignatureException(); if (x.testBit(0) != odd) x = P.subtract(x); return new BigInteger[] { x, y, ONE, m(x, y) };
    }
    private static final byte[] BASE = le(BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P));
    static boolean check(byte[] pub, byte[] msg, byte[] sig) {
        try {
            if (pub.length != 32 || sig.length != 64) return false; byte[] r = Arrays.copyOf(sig, 32); BigInteger s = num(Arrays.copyOfRange(sig, 32, 64)); if (s.compareTo(L) >= 0) return false;
            MessageDigest h = MessageDigest.getInstance("SHA-512"); h.update(r); h.update(pub); h.update(msg); BigInteger[] a = times(s, point(BASE)), b = add(point(r), times(num(h.digest()).mod(L), point(pub)));
            return m(a[0], b[2]).equals(m(b[0], a[2])) && m(a[1], b[2]).equals(m(b[1], a[2]));
        } catch (GeneralSecurityException e) { return false; }
    }

    public static final class Ed implements ru.polka.jsch.SignatureEdDSA {
        private byte[] pub; private final ByteArrayOutputStream msg = new ByteArrayOutputStream();
        public void init() { msg.reset(); }
        public void setPubKey(byte[] y) { pub = y.clone(); }
        public void setPrvKey(byte[] b) { throw new UnsupportedOperationException(); }
        public byte[] sign() { throw new UnsupportedOperationException(); }
        public void update(byte[] b) { msg.write(b, 0, b.length); }
        public boolean verify(byte[] sig) { // with the name of the algorithm in front, or bare
            if (sig.length == 83) sig = Arrays.copyOfRange(sig, 19, 83); return check(pub, msg.toByteArray(), sig);
        }
    }
}
