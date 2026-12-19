package com.notara.app.finance

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.notara.app.data.WalletNotificationParser
import com.notara.app.data.WalletSource

/**
 * v1.7: pintasan membuka aplikasi e-wallet dari tab Keuangan.
 *
 * E-wallet Indonesia tidak punya API untuk pengguna pribadi, jadi Notara
 * tidak membaca saldo atau mengirim uang. Yang dilakukan hanya membuka
 * aplikasinya (launch intent) bila terpasang. Daftar paket ada di
 * WalletNotificationParser.SOURCES dan di <queries> AndroidManifest
 * (wajib sejak Android 11 agar aplikasi lain "terlihat").
 */
object WalletApps {
    val sources: List<WalletSource> get() = WalletNotificationParser.SOURCES

    /** Paket pertama dari [source] yang terpasang dan bisa dibuka, atau null. */
    fun launchablePackage(context: Context, source: WalletSource): String? {
        val pm = context.packageManager
        return source.packages.firstOrNull { pkg ->
            runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
        }
    }

    /** Buka aplikasi e-wallet. False bila tidak terpasang / gagal dibuka. */
    fun open(context: Context, source: WalletSource): Boolean {
        val pkg = launchablePackage(context, source) ?: return false
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    /** Buka halaman aplikasinya di Play Store (atau browser bila Play Store tak ada). */
    fun openStore(context: Context, source: WalletSource): Boolean {
        val pkg = source.packages.firstOrNull() ?: return false
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for (intent in listOf(market, web)) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    /** Teks pendek di lingkaran ikon (bukan logo merek). */
    fun badgeText(source: WalletSource): String = when (source.id) {
        "gopay" -> "GP"
        "ovo" -> "OVO"
        "dana" -> "DANA"
        "shopeepay" -> "SP"
        "linkaja" -> "LA"
        else -> source.wallet.take(2).uppercase()
    }
}
