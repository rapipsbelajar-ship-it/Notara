package com.notara.app.sync;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * v2.4: kriptografi sinkron laptop (enkripsi end-to-end). Java murni tanpa library
 * luar, supaya sama persis dengan versi JavaScript di halaman laptop (assets/sync):
 * - X25519 (RFC 7748) untuk tukar kunci: port dari TweetNaCl (domain publik).
 * - HKDF-SHA256 (RFC 5869) untuk menurunkan kunci dari hasil tukar kunci + kode 6 angka.
 * - ChaCha20-Poly1305 (RFC 8439) untuk mengenkripsi setiap permintaan & jawaban.
 * Diuji dengan vektor uji RFC di unit test.
 */
public final class SyncCrypto {

    private SyncCrypto() {}

    private static final SecureRandom RANDOM = new SecureRandom();

    public static byte[] random(int n) {
        byte[] b = new byte[n];
        RANDOM.nextBytes(b);
        return b;
    }

    // ------------------------------------------------------------------ X25519

    private static final long[] C121665 = {0xDB41, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    private static void car25519(long[] o, int off) {
        for (int i = 0; i < 16; i++) {
            o[off + i] += (1L << 16);
            long c = o[off + i] >> 16;
            o[off + (i + 1) * (i < 15 ? 1 : 0)] += c - 1 + 37 * (c - 1) * (i == 15 ? 1 : 0);
            o[off + i] -= c << 16;
        }
    }

    private static void sel25519(long[] p, long[] q, int b) {
        long c = ~(b - 1);
        for (int i = 0; i < 16; i++) {
            long t = c & (p[i] ^ q[i]);
            p[i] ^= t;
            q[i] ^= t;
        }
    }

    private static void pack25519(byte[] o, long[] n, int nOff) {
        long[] m = new long[16];
        long[] t = new long[16];
        System.arraycopy(n, nOff, t, 0, 16);
        car25519(t, 0);
        car25519(t, 0);
        car25519(t, 0);
        for (int j = 0; j < 2; j++) {
            m[0] = t[0] - 0xffed;
            for (int i = 1; i < 15; i++) {
                m[i] = t[i] - 0xffff - ((m[i - 1] >> 16) & 1);
                m[i - 1] &= 0xffff;
            }
            m[15] = t[15] - 0x7fff - ((m[14] >> 16) & 1);
            int b = (int) ((m[15] >> 16) & 1);
            m[14] &= 0xffff;
            sel25519(t, m, 1 - b);
        }
        for (int i = 0; i < 16; i++) {
            o[2 * i] = (byte) (t[i] & 0xff);
            o[2 * i + 1] = (byte) ((t[i] >> 8) & 0xff);
        }
    }

    private static void unpack25519(long[] o, byte[] n) {
        for (int i = 0; i < 16; i++) o[i] = (n[2 * i] & 0xff) + ((long) (n[2 * i + 1] & 0xff) << 8);
        o[15] &= 0x7fff;
    }

    private static void add(long[] o, long[] a, long[] b) {
        for (int i = 0; i < 16; i++) o[i] = a[i] + b[i];
    }

    private static void sub(long[] o, long[] a, long[] b) {
        for (int i = 0; i < 16; i++) o[i] = a[i] - b[i];
    }

    private static void mul(long[] o, long[] a, long[] b) {
        long[] t = new long[31];
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) t[i + j] += a[i] * b[j];
        for (int i = 0; i < 15; i++) t[i] += 38 * t[i + 16];
        System.arraycopy(t, 0, o, 0, 16);
        car25519(o, 0);
        car25519(o, 0);
    }

    private static void sq(long[] o, long[] a) {
        mul(o, a, a);
    }

    private static void inv25519(long[] o, long[] in) {
        long[] c = in.clone();
        for (int a = 253; a >= 0; a--) {
            sq(c, c);
            if (a != 2 && a != 4) mul(c, c, in);
        }
        System.arraycopy(c, 0, o, 0, 16);
    }

    /** X25519(scalar, point): 32 byte. */
    public static byte[] x25519(byte[] scalar, byte[] point) {
        if (scalar.length != 32 || point.length != 32) throw new IllegalArgumentException("Panjang kunci salah");
        byte[] z = scalar.clone();
        z[31] = (byte) ((z[31] & 127) | 64);
        z[0] &= (byte) 248;
        long[] x = new long[16];
        unpack25519(x, point);
        long[] a = new long[16], b = x.clone(), c = new long[16], d = new long[16], e = new long[16], f = new long[16];
        a[0] = d[0] = 1;
        for (int i = 254; i >= 0; --i) {
            int r = ((z[i >>> 3] & 0xff) >>> (i & 7)) & 1;
            sel25519(a, b, r);
            sel25519(c, d, r);
            add(e, a, c);
            sub(a, a, c);
            add(c, b, d);
            sub(b, b, d);
            sq(d, e);
            sq(f, a);
            mul(a, c, a);
            mul(c, b, e);
            add(e, a, c);
            sub(a, a, c);
            sq(b, a);
            sub(c, d, f);
            mul(a, c, C121665);
            add(a, a, d);
            mul(c, c, a);
            mul(a, d, f);
            mul(d, b, x);
            sq(b, e);
            sel25519(a, b, r);
            sel25519(c, d, r);
        }
        long[] inv = new long[16];
        inv25519(inv, c);
        mul(a, a, inv);
        byte[] out = new byte[32];
        pack25519(out, a, 0);
        return out;
    }

    private static final byte[] BASE = new byte[32];
    static { BASE[0] = 9; }

    public static byte[] x25519Base(byte[] scalar) {
        return x25519(scalar, BASE);
    }

    // ------------------------------------------------------------------ HMAC / HKDF

    public static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.length == 0 ? new byte[32] : key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** HKDF-SHA256 (RFC 5869). Garam kosong = 32 byte nol. */
    public static byte[] hkdf(byte[] salt, byte[] ikm, byte[] info, int length) {
        byte[] prk = hmac(salt == null || salt.length == 0 ? new byte[32] : salt, ikm);
        byte[] out = new byte[length];
        byte[] t = new byte[0];
        int pos = 0;
        for (int i = 1; pos < length; i++) {
            byte[] input = new byte[t.length + info.length + 1];
            System.arraycopy(t, 0, input, 0, t.length);
            System.arraycopy(info, 0, input, t.length, info.length);
            input[input.length - 1] = (byte) i;
            t = hmac(prk, input);
            int n = Math.min(t.length, length - pos);
            System.arraycopy(t, 0, out, pos, n);
            pos += n;
        }
        return out;
    }

    public static boolean equal(byte[] a, byte[] b) {
        return MessageDigest.isEqual(a, b);
    }

    // ------------------------------------------------------------------ ChaCha20-Poly1305

    private static int rotl(int v, int c) {
        return (v << c) | (v >>> (32 - c));
    }

    private static int le32(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8) | ((b[off + 2] & 0xff) << 16) | ((b[off + 3] & 0xff) << 24);
    }

    private static void chachaBlock(int[] key, int counter, int[] nonce, byte[] out) {
        int[] s = new int[16];
        s[0] = 0x61707865; s[1] = 0x3320646e; s[2] = 0x79622d32; s[3] = 0x6b206574;
        System.arraycopy(key, 0, s, 4, 8);
        s[12] = counter;
        s[13] = nonce[0]; s[14] = nonce[1]; s[15] = nonce[2];
        int[] x = s.clone();
        for (int i = 0; i < 10; i++) {
            qr(x, 0, 4, 8, 12); qr(x, 1, 5, 9, 13); qr(x, 2, 6, 10, 14); qr(x, 3, 7, 11, 15);
            qr(x, 0, 5, 10, 15); qr(x, 1, 6, 11, 12); qr(x, 2, 7, 8, 13); qr(x, 3, 4, 9, 14);
        }
        for (int i = 0; i < 16; i++) {
            int v = x[i] + s[i];
            out[4 * i] = (byte) v;
            out[4 * i + 1] = (byte) (v >>> 8);
            out[4 * i + 2] = (byte) (v >>> 16);
            out[4 * i + 3] = (byte) (v >>> 24);
        }
    }

    private static void qr(int[] x, int a, int b, int c, int d) {
        x[a] += x[b]; x[d] = rotl(x[d] ^ x[a], 16);
        x[c] += x[d]; x[b] = rotl(x[b] ^ x[c], 12);
        x[a] += x[b]; x[d] = rotl(x[d] ^ x[a], 8);
        x[c] += x[d]; x[b] = rotl(x[b] ^ x[c], 7);
    }

    private static int[] words(byte[] b, int n) {
        int[] w = new int[n];
        for (int i = 0; i < n; i++) w[i] = le32(b, 4 * i);
        return w;
    }

    /** ChaCha20 (RFC 8439) dimulai dari [counter]. */
    public static byte[] chacha20(byte[] key, byte[] nonce, int counter, byte[] in) {
        int[] k = words(key, 8);
        int[] n = words(nonce, 3);
        byte[] out = new byte[in.length];
        byte[] block = new byte[64];
        for (int pos = 0; pos < in.length; pos += 64, counter++) {
            chachaBlock(k, counter, n, block);
            int len = Math.min(64, in.length - pos);
            for (int i = 0; i < len; i++) out[pos + i] = (byte) (in[pos + i] ^ block[i]);
        }
        return out;
    }

    private static final BigInteger P1305 = BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5));

    private static BigInteger leNum(byte[] b, int off, int len) {
        byte[] be = new byte[len + 1];
        for (int i = 0; i < len; i++) be[len - i] = b[off + i];
        return new BigInteger(be);
    }

    /** Poly1305 (RFC 8439). */
    public static byte[] poly1305(byte[] key, byte[] msg) {
        byte[] rb = Arrays.copyOf(key, 16);
        rb[3] &= 15; rb[7] &= 15; rb[11] &= 15; rb[15] &= 15;
        rb[4] &= (byte) 252; rb[8] &= (byte) 252; rb[12] &= (byte) 252;
        BigInteger r = leNum(rb, 0, 16);
        BigInteger s = leNum(key, 16, 16);
        BigInteger acc = BigInteger.ZERO;
        for (int pos = 0; pos < msg.length; pos += 16) {
            int len = Math.min(16, msg.length - pos);
            BigInteger n = leNum(msg, pos, len).setBit(8 * len);
            acc = acc.add(n).multiply(r).mod(P1305);
        }
        acc = acc.add(s);
        byte[] be = acc.toByteArray();
        byte[] tag = new byte[16];
        for (int i = 0; i < 16 && i < be.length; i++) tag[i] = be[be.length - 1 - i];
        return tag;
    }

    private static byte[] macData(byte[] aad, byte[] ct) {
        int aadPad = (16 - aad.length % 16) % 16;
        int ctPad = (16 - ct.length % 16) % 16;
        byte[] m = new byte[aad.length + aadPad + ct.length + ctPad + 16];
        System.arraycopy(aad, 0, m, 0, aad.length);
        System.arraycopy(ct, 0, m, aad.length + aadPad, ct.length);
        int off = aad.length + aadPad + ct.length + ctPad;
        long a = aad.length, c = ct.length;
        for (int i = 0; i < 8; i++) {
            m[off + i] = (byte) (a >>> (8 * i));
            m[off + 8 + i] = (byte) (c >>> (8 * i));
        }
        return m;
    }

    /** Enkripsi AEAD: hasil = ciphertext || tag (16 byte). */
    public static byte[] seal(byte[] key, byte[] nonce, byte[] aad, byte[] plaintext) {
        byte[] polyKey = Arrays.copyOf(chacha20(key, nonce, 0, new byte[64]), 32);
        byte[] ct = chacha20(key, nonce, 1, plaintext);
        byte[] tag = poly1305(polyKey, macData(aad, ct));
        byte[] out = Arrays.copyOf(ct, ct.length + 16);
        System.arraycopy(tag, 0, out, ct.length, 16);
        return out;
    }

    /** Dekripsi AEAD; null bila tag salah (data diubah / kunci salah). */
    public static byte[] open(byte[] key, byte[] nonce, byte[] aad, byte[] sealed) {
        if (sealed.length < 16) return null;
        byte[] ct = Arrays.copyOf(sealed, sealed.length - 16);
        byte[] tag = Arrays.copyOfRange(sealed, sealed.length - 16, sealed.length);
        byte[] polyKey = Arrays.copyOf(chacha20(key, nonce, 0, new byte[64]), 32);
        if (!equal(tag, poly1305(polyKey, macData(aad, ct)))) return null;
        return chacha20(key, nonce, 1, ct);
    }

    /** Nonce 12 byte: arah (4 byte, 1 = laptop->HP, 2 = HP->laptop) + penghitung 8 byte big-endian. */
    public static byte[] nonce(int direction, long counter) {
        byte[] n = new byte[12];
        n[3] = (byte) direction;
        for (int i = 0; i < 8; i++) n[11 - i] = (byte) (counter >>> (8 * i));
        return n;
    }

    // ------------------------------------------------------------------ Base64 (standar, dengan padding)

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    public static String b64(byte[] in) {
        StringBuilder sb = new StringBuilder((in.length + 2) / 3 * 4);
        for (int i = 0; i < in.length; i += 3) {
            int b0 = in[i] & 0xff;
            int b1 = i + 1 < in.length ? in[i + 1] & 0xff : 0;
            int b2 = i + 2 < in.length ? in[i + 2] & 0xff : 0;
            sb.append(B64[b0 >> 2]).append(B64[((b0 & 3) << 4) | (b1 >> 4)]);
            sb.append(i + 1 < in.length ? B64[((b1 & 15) << 2) | (b2 >> 6)] : '=');
            sb.append(i + 2 < in.length ? B64[b2 & 63] : '=');
        }
        return sb.toString();
    }

    /** Dekode Base64; null bila bukan Base64 yang sah. */
    public static byte[] unb64(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.length() % 4 != 0) return null;
        int pad = t.endsWith("==") ? 2 : t.endsWith("=") ? 1 : 0;
        byte[] out = new byte[t.length() / 4 * 3 - pad];
        int o = 0;
        for (int i = 0; i < t.length(); i += 4) {
            int[] v = new int[4];
            for (int j = 0; j < 4; j++) {
                char ch = t.charAt(i + j);
                if (ch == '=') { if (i + j < t.length() - pad) return null; v[j] = 0; continue; }
                int x = ch >= 'A' && ch <= 'Z' ? ch - 'A' : ch >= 'a' && ch <= 'z' ? ch - 'a' + 26
                    : ch >= '0' && ch <= '9' ? ch - '0' + 52 : ch == '+' ? 62 : ch == '/' ? 63 : -1;
                if (x < 0) return null;
                v[j] = x;
            }
            int n = (v[0] << 18) | (v[1] << 12) | (v[2] << 6) | v[3];
            if (o < out.length) out[o++] = (byte) (n >> 16);
            if (o < out.length) out[o++] = (byte) (n >> 8);
            if (o < out.length) out[o++] = (byte) n;
        }
        return out;
    }
}
