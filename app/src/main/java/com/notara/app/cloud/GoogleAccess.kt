package com.notara.app.cloud

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.notara.app.R
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * v3.0: masuk dengan Google (Credential Manager) dan izin Drive (AuthorizationClient). Keduanya terpisah:
 * masuk hanya memberi nama dan alamat email, sedangkan Drive baru diminta saat backup Drive dinyalakan.
 *
 * Client ID web diisi di res/values/google.xml dan bukan rahasia. Selama kosong, [configured] false dan
 * seluruh pilihan Google tidak ditawarkan.
 */
object GoogleAccess {
    class Person(val email: String, val name: String)

    /** Pengguna menutup jendelanya sendiri: bukan galat. */
    class Cancelled : Exception()

    sealed interface Grant {
        class Token(val value: String) : Grant
        /** Google perlu menampilkan layar persetujuannya. */
        class Ask(val intent: PendingIntent) : Grant
    }

    /** Hanya diisi tes. */
    internal var testClientId: String? = null
    fun clientId(context: Context): String = testClientId ?: context.getString(R.string.google_web_client_id).trim()
    fun configured(context: Context): Boolean = clientId(context).endsWith(".apps.googleusercontent.com")

    suspend fun signIn(activity: Activity): Person {
        val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }.let { Base64.encodeToString(it, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING) }
        val option = GetSignInWithGoogleOption.Builder(clientId(activity)).setNonce(nonce).build()
        val result = try {
            CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        } catch (e: GetCredentialCancellationException) { throw Cancelled() } catch (e: NoCredentialException) {
            error("Belum ada akun Google di HP ini. Tambahkan dulu di Pengaturan HP")
        } catch (e: GetCredentialException) { throw IllegalStateException("Google menolak permintaan masuk (${e.type.substringAfterLast('.')}). Cek pengaturan Client ID", e) }
        val c = result.credential
        check(c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Jawaban Google tidak dikenal" }
        val g = GoogleIdTokenCredential.createFrom(c.data)
        return Person(g.id, g.givenName ?: g.displayName.orEmpty())
    }

    /** Minta token Drive (berlaku sekitar sejam). Berat: panggil dari thread latar. */
    fun authorize(context: Context, email: String): Grant {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DriveApi.SCOPE))).setAccount(Account(email, "com.google")).build()
        val r = Tasks.await(Identity.getAuthorizationClient(context).authorize(request), 40, TimeUnit.SECONDS)
        r.pendingIntent?.takeIf { r.hasResolution() }?.let { return Grant.Ask(it) }
        return Grant.Token(r.accessToken ?: error("Google tidak memberi izin Drive"))
    }

    /** Hasil layar persetujuan; null = ditolak. */
    fun granted(context: Context, data: Intent?): String? = runCatching {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).takeIf { r -> r.grantedScopes.any { it.toString() == DriveApi.SCOPE } }?.accessToken
    }.getOrNull()

    /** Token basi dibuang dari simpanan HP supaya permintaan berikutnya mendapat yang baru. */
    fun forgetToken(context: Context, token: String) { runCatching { com.google.android.gms.auth.GoogleAuthUtil.clearToken(context, token) } }

    /** Cabut izin Notara di akun Google, lalu lupakan akunnya di HP ini. */
    suspend fun leave(context: Context, token: String?) {
        if (token != null) runCatching {
            val c = URL("https://oauth2.googleapis.com/revoke?token=" + URLEncoder.encode(token, "UTF-8")).openConnection() as HttpURLConnection
            try { c.requestMethod = "POST"; c.connectTimeout = 10_000; c.readTimeout = 10_000; c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); c.doOutput = true; c.setFixedLengthStreamingMode(0); c.outputStream.close(); c.responseCode } finally { c.disconnect() }
            forgetToken(context, token)
        }
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
