package com.saayu.collection.web

import org.bouncycastle.asn1.DEROctetString
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.GeneralSubtree
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.net.InetAddress
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date

/**
 * The two certificates of the laptop view's HTTPS: an authority the owner trusts once on the laptop, and the
 * short server certificate it signs for the phone's address of the day. The authority carries name
 * constraints, so even its private key could not be used to pose as a website: it can vouch only for home
 * network addresses and "localhost".
 */
object LocalCerts {
    const val AUTHORITY_DAYS = 5L * 365
    const val SERVER_DAYS = 90L
    /** A server certificate with less than this left is replaced. */
    const val RENEW_DAYS = 30L
    private const val DAY = 24L * 60 * 60 * 1000

    /** Home network ranges (and the phone itself), as address and mask. */
    private val RANGES = listOf("10.0.0.0" to 8, "172.16.0.0" to 12, "192.168.0.0" to 16, "169.254.0.0" to 16, "127.0.0.0" to 8)

    fun authority(publicKey: PublicKey, privateKey: PrivateKey, now: Long): X509Certificate {
        val random = SecureRandom()
        val name = X500Name("O=Saayu's Collection,CN=Saayu laptop view %06x".format(random.nextInt(1 shl 24)))
        val builder = JcaX509v3CertificateBuilder(name, serial(), Date(now - DAY), Date(now + AUTHORITY_DAYS * DAY), name, publicKey)
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(0))
        builder.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign))
        builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
        val allowed = RANGES.map { (address, bits) ->
            val mask = ByteArray(4) { i -> (0xff shl (8 - (bits - i * 8).coerceIn(0, 8))).toByte() }
            GeneralSubtree(GeneralName(GeneralName.iPAddress, DEROctetString(InetAddress.getByName(address).address + mask)))
        } + GeneralSubtree(GeneralName(GeneralName.dNSName, "localhost"))
        builder.addExtension(Extension.nameConstraints, true, NameConstraints(allowed.toTypedArray(), null))
        builder.addExtension(Extension.subjectKeyIdentifier, false, JcaX509ExtensionUtils().createSubjectKeyIdentifier(publicKey))
        return sign(builder, privateKey)
    }

    /** The server certificate for [address] (the phone's Wi-Fi address, if it has one) and for the phone itself. */
    fun server(authority: X509Certificate, authorityKey: PrivateKey, publicKey: PublicKey, address: String?, now: Long): X509Certificate {
        val names = listOfNotNull(address, "127.0.0.1").distinct().map { GeneralName(GeneralName.iPAddress, it) } +
            GeneralName(GeneralName.dNSName, "localhost")
        val issuer = JcaX509CertificateHolder(authority).subject
        val end = minOf(now + SERVER_DAYS * DAY, authority.notAfter.time)
        val builder = JcaX509v3CertificateBuilder(issuer, serial(), Date(now - DAY), Date(end), X500Name("CN=Saayu phone"), publicKey)
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        builder.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature))
        builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
        builder.addExtension(Extension.subjectAlternativeName, false, GeneralNames(names.toTypedArray()))
        builder.addExtension(Extension.authorityKeyIdentifier, false, JcaX509ExtensionUtils().createAuthorityKeyIdentifier(authority))
        return sign(builder, authorityKey)
    }

    /** One that already ends with its authority cannot be bettered, so it is not remade at every connection. */
    fun needsRenewal(server: X509Certificate, authority: X509Certificate, now: Long) =
        server.notAfter.time - now < RENEW_DAYS * DAY && server.notAfter.before(authority.notAfter)

    /** SHA-256 of the certificate, the way Keychain Access and `openssl x509 -fingerprint` write it. */
    fun fingerprint(certificate: X509Certificate): String =
        MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString(":") { "%02X".format(it) }

    fun pem(certificate: X509Certificate): String =
        "-----BEGIN CERTIFICATE-----\n" +
            java.util.Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(certificate.encoded) +
            "\n-----END CERTIFICATE-----\n"

    private fun serial() = BigInteger(127, SecureRandom()).add(BigInteger.ONE)

    private fun sign(builder: X509v3CertificateBuilder, key: PrivateKey): X509Certificate =
        JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(key)))
}
