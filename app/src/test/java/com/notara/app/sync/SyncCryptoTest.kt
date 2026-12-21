package com.notara.app.sync

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.4: kripto sinkron laptop. Vektor RFC + vektor dari halaman laptop (assets/sync). */
class SyncCryptoTest {

    private fun h(s: String) = ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    @Test
    fun x25519Rfc7748() {
        val a = h("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val b = h("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        assertEquals("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a", hex(SyncCrypto.x25519Base(a)))
        assertEquals("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f", hex(SyncCrypto.x25519Base(b)))
        assertEquals("4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742", hex(SyncCrypto.x25519(a, SyncCrypto.x25519Base(b))))
    }

    @Test
    fun chachaPolyRfc8439() {
        val key = h("808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f")
        val nonce = h("070000004041424344454647")
        val aad = h("50515253c0c1c2c3c4c5c6c7")
        val pt = "Ladies and Gentlemen of the class of '99: If I could offer you only one tip for the future, sunscreen would be it.".toByteArray()
        val sealed = SyncCrypto.seal(key, nonce, aad, pt)
        assertEquals(
            "d31a8d34648e60db7b86afbc53ef7ec2a4aded51296e08fea9e2b5a736ee62d63dbea45e8ca9671282fafb69da92728b1a71de0a9e060b2905d6a5b67ecd3b3692ddbd7f2d778b8c9803aee328091b58fab324e4fad675945585808b4831d7bc3ff4def08e4b7a9de576d26586cec64b61161ae10b594f09e26a7e902ecbd0600691",
            hex(sealed)
        )
        assertArrayEquals(pt, SyncCrypto.open(key, nonce, aad, sealed))
        sealed[5] = (sealed[5].toInt() xor 1).toByte()
        assertNull(SyncCrypto.open(key, nonce, aad, sealed))
    }

    @Test
    fun hkdfRfc5869() {
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            hex(SyncCrypto.hkdf(h("000102030405060708090a0b0c"), h("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"), h("f0f1f2f3f4f5f6f7f8f9"), 42))
        )
    }

    @Test
    fun base64RoundTrip() {
        for (n in 0..40) {
            val b = ByteArray(n) { (it * 37 + n).toByte() }
            assertArrayEquals(b, SyncCrypto.unb64(SyncCrypto.b64(b)))
        }
        assertNull(SyncCrypto.unb64("abc"))
        assertNull(SyncCrypto.unb64("ab#="))
    }

    /** Dibuat oleh kode JavaScript di assets/sync/index.html (dicek juga dengan pustaka Python). */
    @Test
    fun matchesLaptopPage() {
        val lpub = h("07a37cbc142093c8b755dc1b10e86cb426374ad16aa853ed0bdfc0b2b86d1c7c")
        val pp = ByteArray(32) { (200 - it).toByte() }
        val ppub = SyncCrypto.x25519Base(pp)
        assertEquals("8dafcfeeae9045ee9a78d78a99fcf32e7781e441eb073096c342b8e2dcc3b612", hex(ppub))
        val shared = SyncCrypto.x25519(pp, lpub)
        assertEquals("c59a3caae04422419f688043a6520cc5037ebcdb95e4bdada713b0cd291a2773", hex(shared))
        val keys = SyncChannel.deriveKeys(shared, "123456", lpub, ppub)
        assertEquals("ZeTyYO8gmrFVDSOy7quLfHYDUDqg63PwBROwnhol2MA=", SyncCrypto.b64(SyncCrypto.hmac(keys.auth, SyncChannel.LAPTOP_LABEL)))
        val sid = "00112233445566778899aabbccddeeff"
        val plain = SyncCrypto.open(
            keys.enc, SyncCrypto.nonce(1, 1), sid.toByteArray(),
            SyncCrypto.unb64("H8SOxAuAnaisbd26YLs+SLlNmH4TAgPJ/IlieFy1v1tVHWdE3tMfuO/3DwKSxGV1gC1DHfnkVg==")
        )
        assertEquals("""{"m":"GET","p":"notes?q=kopi","b":null}""", String(plain!!))
    }
}

class SyncChannelTest {

    private class Laptop {
        val priv = SyncCrypto.random(32)
        val pub = SyncCrypto.x25519Base(priv)
        var sid = ""
        var keys: SyncChannel.Keys? = null
        var n = 0L

        fun hello(ch: SyncChannel) {
            val r = ch.hello(JSONObject().put("pub", SyncCrypto.b64(pub))) as SyncChannel.Result.Ok
            sid = r.json.getString("sid")
            phonePub = SyncCrypto.unb64(r.json.getString("pub"))!!
        }
        lateinit var phonePub: ByteArray

        fun pair(ch: SyncChannel, code: String): SyncChannel.Result {
            val k = SyncChannel.deriveKeys(SyncCrypto.x25519(priv, phonePub), code, pub, phonePub)
            val r = ch.pair(JSONObject().put("sid", sid).put("proof", SyncCrypto.b64(SyncCrypto.hmac(k.auth, SyncChannel.LAPTOP_LABEL))))
            if (r is SyncChannel.Result.Ok) {
                assertTrue(SyncCrypto.equal(SyncCrypto.unb64(r.json.getString("proof")), SyncCrypto.hmac(k.auth, SyncChannel.PHONE_LABEL)))
                keys = k
            }
            return r
        }

        fun request(text: String, seq: Long = ++n): JSONObject =
            JSONObject().put("sid", sid).put("n", seq)
                .put("c", SyncCrypto.b64(SyncCrypto.seal(keys!!.enc, SyncCrypto.nonce(1, seq), sid.toByteArray(), text.toByteArray())))
    }

    @Test
    fun fullHandshakeAndRequest() {
        val auth = SyncAuth()
        val ch = SyncChannel(auth)
        val lap = Laptop()
        lap.hello(ch)
        // Kode salah ditolak, kode benar diterima (sesi yang sama boleh mencoba lagi).
        assertTrue((lap.pair(ch, "000000".takeIf { it != auth.code } ?: "111111") as SyncChannel.Result.Fail).status == 401)
        assertTrue(lap.pair(ch, auth.code) is SyncChannel.Result.Ok)
        assertEquals(1, ch.count())

        val req = lap.request("""{"m":"GET","p":"today"}""")
        val opened = ch.open(req)!!
        assertEquals("""{"m":"GET","p":"today"}""", String(opened.plaintext))
        // Diputar ulang = ditolak.
        assertNull(ch.open(req))
        val reply = ch.seal(opened, "jawaban".toByteArray())!!
        val back = SyncCrypto.open(lap.keys!!.enc, SyncCrypto.nonce(2, opened.seq), lap.sid.toByteArray(), SyncCrypto.unb64(reply))
        assertEquals("jawaban", String(back!!))
        // Isi yang diubah = ditolak.
        val tampered = lap.request("x")
        val c = SyncCrypto.unb64(tampered.getString("c"))!!
        c[0] = (c[0].toInt() xor 1).toByte()
        assertNull(ch.open(tampered.put("c", SyncCrypto.b64(c))))
        ch.revokeAll()
        assertNull(ch.open(lap.request("x")))
    }

    @Test
    fun wrongCodesLockOut() {
        val auth = SyncAuth()
        val ch = SyncChannel(auth)
        val lap = Laptop()
        lap.hello(ch)
        val wrong = if (auth.code == "999999") "999998" else "999999"
        repeat(SyncAuth.MAX_FAILURES - 1) { assertEquals(401, (lap.pair(ch, wrong) as SyncChannel.Result.Fail).status) }
        assertEquals(429, (lap.pair(ch, wrong) as SyncChannel.Result.Fail).status)
        assertEquals(0, ch.count())
    }

    @Test
    fun badKeyRejected() {
        val ch = SyncChannel(SyncAuth())
        assertTrue(ch.hello(JSONObject().put("pub", SyncCrypto.b64(ByteArray(31)))) is SyncChannel.Result.Fail)
        assertTrue(ch.hello(JSONObject().put("pub", SyncCrypto.b64(ByteArray(32)))) is SyncChannel.Result.Fail)
    }
}
