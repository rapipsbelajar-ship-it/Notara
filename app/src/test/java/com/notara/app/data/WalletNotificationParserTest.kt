package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WalletNotificationParserTest {

    private fun parse(title: String, text: String, wallet: String = "GoPay") =
        WalletNotificationParser.parse(wallet, title, text)

    @Test
    fun amountFormats() {
        val p = WalletNotificationParser
        assertEquals(25_000L, p.parseAmount("Bayar Rp25.000 berhasil"))
        assertEquals(25_000L, p.parseAmount("Bayar Rp 25.000 berhasil"))
        assertEquals(1_500_000L, p.parseAmount("Rp1.500.000,00 masuk"))
        assertEquals(25_000L, p.parseAmount("IDR 25,000 paid"))
        assertEquals(25_000L, p.parseAmount("Total Rp25.000."))
        assertEquals(500L, p.parseAmount("Rp500 masuk"))
        assertEquals(12_500L, p.parseAmount("Rp. 12.500"))
        assertNull(p.parseAmount("tanpa angka"))
    }

    @Test
    fun balanceAmountIsSkipped() {
        assertEquals(
            30_000L,
            WalletNotificationParser.parseAmount("Saldo kamu Rp100.000. Pembayaran Rp30.000 berhasil")
        )
    }

    @Test
    fun paymentAtMerchant() {
        val tx = parse("Pembayaran berhasil", "Kamu berhasil bayar Rp25.000 ke KOPI KENANGAN pakai GoPay.")
        assertNotNull(tx)
        tx!!
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals(25_000L, tx.amount)
        assertEquals("GoPay", tx.wallet)
        assertEquals("KOPI KENANGAN", tx.counterpart)
        assertEquals("Makan & minum", tx.category)
    }

    @Test
    fun paymentWithDi() {
        val tx = parse("DANA", "Pembayaran Rp15.000 di Indomaret Cikini berhasil", "DANA")!!
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals("Indomaret Cikini", tx.counterpart)
        assertEquals("Belanja", tx.category)
    }

    @Test
    fun incomingTransfer() {
        val tx = parse("Uang masuk", "Kamu menerima Rp50.000 dari Budi Santoso", "OVO")!!
        assertEquals(TxType.INCOME, tx.type)
        assertEquals(50_000L, tx.amount)
        assertEquals("Budi Santoso", tx.counterpart)
        assertEquals("Terima uang", tx.category)
    }

    @Test
    fun outgoingTransfer() {
        val tx = parse("Transfer berhasil", "Rp100.000 berhasil dikirim ke Siti")!!
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals("Siti", tx.counterpart)
        assertEquals("Kirim uang", tx.category)
    }

    @Test
    fun topUpIsTransfer() {
        val tx = parse("Top Up Berhasil", "Top up GoPay Rp200.000 dari BCA berhasil")!!
        assertEquals(TxType.TRANSFER, tx.type)
        assertEquals(200_000L, tx.amount)
        assertEquals("Top up", tx.category)
    }

    @Test
    fun refundAndCashback() {
        assertEquals("Refund", parse("Refund", "Dana Rp12.000 telah dikembalikan ke saldo kamu")!!.category)
        val cb = parse("Cashback", "Cashback Rp2.500 sudah masuk ke saldo ShopeePay kamu", "ShopeePay")!!
        assertEquals(TxType.INCOME, cb.type)
        assertEquals("Cashback", cb.category)
    }

    @Test
    fun billCategory() {
        val tx = parse("Pembayaran berhasil", "Pembayaran token PLN Rp100.000 berhasil")!!
        assertEquals("Tagihan", tx.category)
    }

    @Test
    fun promoIsIgnored() {
        assertNull(parse("Diskon GoFood", "Hemat s.d. Rp20.000 pakai kode MAKAN. Yuk bayar pakai GoPay!"))
        assertNull(parse("Promo", "Dapatkan cashback hingga Rp10.000 untuk pembayaran QRIS"))
    }

    @Test
    fun otpIsIgnored() {
        assertNull(parse("Kode OTP", "Kode verifikasi 123456 untuk pembayaran Rp50.000. Jangan berikan ke siapa pun"))
        assertNull(parse("DANA", "JANGAN BERIKAN kode ini. Transaksi Rp10.000"))
    }

    @Test
    fun failedOrUnpaidIsIgnored() {
        assertNull(parse("Pembayaran gagal", "Pembayaran Rp25.000 ke Toko A gagal"))
        assertNull(parse("Menunggu pembayaran", "Segera bayar Rp45.000 sebelum 23.59"))
    }

    @Test
    fun noAmountOrUnrelatedIsIgnored() {
        assertNull(parse("Driver kamu sudah dekat", "Pak Joko sedang menuju lokasi"))
        assertNull(parse("Halo", "Saldo kamu Rp100.000"))
    }

    @Test
    fun sensitiveDetection() {
        assertEquals(true, WalletNotificationParser.isSensitive("Masukkan PIN kamu"))
        assertEquals(false, WalletNotificationParser.isSensitive("Pembayaran berhasil"))
    }

    @Test
    fun categoryUsesWholeWords() {
        assertEquals("Lainnya", WalletNotificationParser.guessExpenseCategory("tolong bayar ke andi"))
        assertEquals("Transportasi", WalletNotificationParser.guessExpenseCategory("bayar tol cipularang"))
    }

    @Test
    fun dedupKeyStable() {
        val a = WalletNotificationParser.dedupKey("GoPay", 1, "A", "b  c")
        assertEquals(a, WalletNotificationParser.dedupKey("GoPay", 1, "a", "B c"))
        assertNotEquals(a, WalletNotificationParser.dedupKey("GoPay", 2, "a", "b c"))
    }

    @Test
    fun sourcesByPackage() {
        assertEquals("GoPay", WalletNotificationParser.sourceFor("com.gojek.gopay")?.wallet)
        assertEquals("DANA", WalletNotificationParser.sourceFor("id.dana")?.wallet)
        assertNull(WalletNotificationParser.sourceFor("com.whatsapp"))
    }
}
