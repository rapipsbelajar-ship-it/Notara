package com.notara.app.sync

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.security.auth.x500.X500Principal

/** Identitas TLS lokal khusus sinkron. Kunci privat tidak pernah keluar dari Android Keystore. */
internal class SyncTls(private val key: PrivateKey, private val certificate: X509Certificate) {
    val fingerprint: String = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        .joinToString(":") { "%02X".format(it.toInt() and 255) }

    private val manager = object : X509ExtendedKeyManager() {
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = null
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?) = null
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?) =
            if (type == "EC") ALIAS else null
        override fun chooseEngineServerAlias(type: String?, issuers: Array<out Principal>?, engine: javax.net.ssl.SSLEngine?) =
            chooseServerAlias(type, issuers, null)
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?) =
            if (type == "EC") arrayOf(ALIAS) else null
        override fun getPrivateKey(alias: String?) = key.takeIf { alias == ALIAS }
        override fun getCertificateChain(alias: String?) = if (alias == ALIAS) arrayOf(certificate) else null
    }

    private val factory = SSLContext.getInstance("TLS").apply {
        init(arrayOf(manager), null, null)
    }.serverSocketFactory

    fun socket(): SSLServerSocket = (factory.createServerSocket() as SSLServerSocket).apply {
        useClientMode = false
        enabledProtocols = supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
    }

    companion object {
        private const val ALIAS = "notara_sync_tls_v1"

        fun load(): SyncTls {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!store.containsAlias(ALIAS)) {
                val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                    .setCertificateSubject(X500Principal("CN=Notara Local Sync"))
                    .build()
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                    initialize(spec)
                    generateKeyPair()
                }
            }
            val cert = store.getCertificate(ALIAS) as X509Certificate
            cert.checkValidity()
            cert.verify(cert.publicKey)
            return SyncTls(store.getKey(ALIAS, null) as PrivateKey, cert)
        }
    }
}
