package com.saayu.collection.web

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

fun ecKeys(): KeyPair = KeyPairGenerator.getInstance("EC").run { initialize(ECGenParameterSpec("secp256r1")); generateKeyPair() }

/** A throwaway authority and server certificate, made by the same code the phone uses. */
class TestTls(address: String? = "192.168.1.5", now: Long = System.currentTimeMillis()) {
    val authorityKeys = ecKeys()
    val serverKeys = ecKeys()
    val authority: X509Certificate = LocalCerts.authority(authorityKeys.public, authorityKeys.private, now)
    val server: X509Certificate = LocalCerts.server(authority, authorityKeys.private, serverKeys.public, address, now)
    val context: SSLContext = serverTls { ServerIdentity("test", serverKeys.private, arrayOf(server, authority)) }

    /** A browser that trusts this authority and nothing else. */
    fun client(): SSLContext {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null); setCertificateEntry("authority", authority) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        return SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
    }
}
