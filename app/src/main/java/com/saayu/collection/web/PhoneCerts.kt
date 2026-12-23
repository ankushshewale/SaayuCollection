package com.saayu.collection.web

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec

/**
 * This phone's certificates. Both private keys are made inside the Android keystore and can never be read out,
 * copied or backed up; only the authority's public certificate is kept as a file, to be given to the laptop.
 */
class PhoneCerts(context: Context) {
    private val file = File(context.filesDir, "laptop_tls/authority.crt")
    private val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
    private var server: ServerIdentity? = null
    private var address: String? = null
    private var issued = 0

    /** The authority the laptop must trust, made on first use. */
    @Synchronized fun authority(): X509Certificate {
        val saved = runCatching { file.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate } }.getOrNull()
        // Kept only while it still belongs to the key in the keystore and has not run out.
        if (saved != null && saved.publicKey == store.getCertificate(AUTHORITY_KEY)?.publicKey && saved.notAfter.time > System.currentTimeMillis()) return saved
        val keys = newKey(AUTHORITY_KEY)
        val made = LocalCerts.authority(keys.public, keys.private, System.currentTimeMillis())
        file.parentFile?.mkdirs()
        file.writeText(LocalCerts.pem(made))
        server = null
        return made
    }

    /** The certificate to serve with at [current] (the phone's Wi-Fi address). Remade when the address changes or it runs short. */
    @Synchronized fun identity(current: String?): ServerIdentity {
        val authority = authority()
        val now = System.currentTimeMillis()
        server?.let { if (address == current && !LocalCerts.needsRenewal(it.chain[0], authority, now)) return it }
        val key = store.getKey(SERVER_KEY, null) as? PrivateKey
        val public = store.getCertificate(SERVER_KEY)?.publicKey
        val pair = if (key != null && public != null) KeyPair(public, key) else newKey(SERVER_KEY)
        val certificate = LocalCerts.server(authority, store.getKey(AUTHORITY_KEY, null) as PrivateKey, pair.public, current, now)
        address = current
        return ServerIdentity("server-${++issued}", pair.private, arrayOf(certificate, authority)).also { server = it }
    }

    /** Throws the keys and certificates away; the next use makes new ones, which the laptop must trust again. */
    @Synchronized fun replace() {
        store.deleteEntry(AUTHORITY_KEY)
        store.deleteEntry(SERVER_KEY)
        file.delete()
        server = null
    }

    /** Where Android says the authority's private key lives. */
    fun keyProtection(): String {
        val key = store.getKey(AUTHORITY_KEY, null) as? PrivateKey ?: return "No key yet"
        val info = KeyFactory.getInstance(key.algorithm, PROVIDER).getKeySpec(key, KeyInfo::class.java)
        return when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX, KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "Key kept in this phone's secure hardware; it cannot be copied out."
            else -> "Key kept in Android's keystore (software); it cannot be copied out."
        }
    }

    private fun newKey(alias: String): KeyPair = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER).run {
        initialize(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                // TLS hands the keystore a ready-made digest, so NONE is needed besides the SHA-2 ones.
                .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                .build(),
        )
        generateKeyPair()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val AUTHORITY_KEY = "saayu_laptop_authority"
        const val SERVER_KEY = "saayu_laptop_server"
    }
}
