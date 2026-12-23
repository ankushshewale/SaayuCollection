package com.saayu.collection.web

import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager

/** A server certificate with its key and chain. A new certificate needs a new [alias]. */
class ServerIdentity(val alias: String, val key: PrivateKey, val chain: Array<X509Certificate>)

/** The server side of TLS. [identity] is asked at every handshake, so a new address or certificate needs no restart. */
fun serverTls(identity: () -> ServerIdentity): SSLContext = SSLContext.getInstance("TLS").apply {
    val known = ConcurrentHashMap<String, ServerIdentity>()
    fun choose(keyType: String?): String? =
        if (keyType?.startsWith("EC") != true) null else identity().also { known[it.alias] = it }.alias
    val manager = object : X509ExtendedKeyManager() {
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?) = choose(keyType)
        override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out Principal>?, engine: SSLEngine?) = choose(keyType)
        override fun getCertificateChain(alias: String?) = known[alias]?.chain
        override fun getPrivateKey(alias: String?) = known[alias]?.key
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?) = choose(keyType)?.let { arrayOf(it) }
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    }
    init(arrayOf(manager), null, null)
}
