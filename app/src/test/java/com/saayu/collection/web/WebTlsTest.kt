package com.saayu.collection.web

import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.asn1.x509.PKIXNameConstraintValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection

/** The certificates and the encrypted server. */
class WebTlsTest {
    private val now = System.currentTimeMillis()
    private val day = 24L * 60 * 60 * 1000
    private val tls = TestTls()

    private fun leafFor(address: String) = LocalCerts.server(tls.authority, tls.authorityKeys.private, tls.serverKeys.public, address, now)

    /**
     * The limits written in the authority, evaluated by Bouncy Castle's name checker. (The JDK ignores limits on a
     * trusted root; that OpenSSL and macOS enforce them is checked from the sample files below.)
     */
    @Test fun theAuthorityCanOnlyVouchForHomeAddresses() {
        val value = ASN1OctetString.getInstance(tls.authority.getExtensionValue("2.5.29.30")).octets
        val checker = PKIXNameConstraintValidator()
        checker.intersectPermittedSubtree(NameConstraints.getInstance(value).permittedSubtrees)
        fun allowed(type: Int, name: String) = runCatching { checker.checkPermitted(GeneralName(type, name)) }.isSuccess
        for (home in listOf("192.168.1.5", "10.1.2.3", "172.16.0.9", "172.31.255.1", "169.254.3.4", "127.0.0.1")) {
            assertTrue(home, allowed(GeneralName.iPAddress, home))
        }
        for (outside in listOf("8.8.8.8", "172.32.0.1", "193.168.1.1", "11.0.0.1", "100.64.0.1", "2001:db8::1")) {
            assertTrue(outside, !allowed(GeneralName.iPAddress, outside))
        }
        assertTrue(allowed(GeneralName.dNSName, "localhost"))
        assertTrue(!allowed(GeneralName.dNSName, "example.com"))
        assertTrue(!allowed(GeneralName.dNSName, "mybank.in"))
    }

    @Test fun theAuthorityIsMarkedForItsOneJob() {
        val a = tls.authority
        assertEquals("may sign server certificates, not further authorities", 0, a.basicConstraints)
        assertEquals(listOf("1.3.6.1.5.5.7.3.1"), a.extendedKeyUsage)
        assertTrue("name constraints must not be skippable", "2.5.29.30" in a.criticalExtensionOIDs)
        assertTrue(a.keyUsage[5])
        assertTrue(a.notAfter.time - now <= LocalCerts.AUTHORITY_DAYS * day + 1000)
    }

    @Test fun theServerCertificateNamesTheAddressAndRunsOut() {
        val leaf = tls.server
        assertEquals(setOf("192.168.1.5", "127.0.0.1", "localhost"), leaf.subjectAlternativeNames.map { it[1] as String }.toSet())
        assertEquals(-1, leaf.basicConstraints)
        assertTrue(leaf.notAfter.time - now <= LocalCerts.SERVER_DAYS * day + 1000)
        assertTrue(!LocalCerts.needsRenewal(leaf, tls.authority, now))
        assertTrue(LocalCerts.needsRenewal(leaf, tls.authority, now + (LocalCerts.SERVER_DAYS - LocalCerts.RENEW_DAYS + 1) * day))
        leaf.verify(tls.authority.publicKey)
    }

    @Test fun aNewAddressIsServedWithoutARestartAndAReplacedAuthorityIsNotTrusted() {
        var identity = ServerIdentity("a", tls.serverKeys.private, arrayOf(leafFor("192.168.1.5"), tls.authority))
        val server = LocalHttpServer(serverTls { identity }, { true }, { _, _ -> 1024 }) { HttpResponse.text(200, "ok") }
        val port = server.start(0)
        try {
            fun served(client: javax.net.ssl.SSLContext): String {
                val c = URL("https://127.0.0.1:$port/").openConnection() as HttpsURLConnection
                c.sslSocketFactory = client.socketFactory
                c.connectTimeout = 20_000
                c.readTimeout = 20_000
                return c.inputStream.use { body ->
                    val names = (c.serverCertificates[0] as X509Certificate).subjectAlternativeNames.joinToString { it[1] as String }
                    body.readBytes()
                    names
                }
            }
            val browser = tls.client()
            assertTrue("192.168.1.5" in served(browser))
            identity = ServerIdentity("b", tls.serverKeys.private, arrayOf(leafFor("192.168.1.77"), tls.authority))
            assertTrue("192.168.1.77" in served(tls.client()))
            val replaced = TestTls()
            assertNotEquals(LocalCerts.fingerprint(tls.authority), LocalCerts.fingerprint(replaced.authority))
            identity = ServerIdentity("c", replaced.serverKeys.private, arrayOf(replaced.server, replaced.authority))
            assertThrows(javax.net.ssl.SSLException::class.java) { served(tls.client()) }
        } finally { server.stop() }
    }

    @Test fun thereIsNoUnencryptedWayIn() {
        var reached = 0
        val server = LocalHttpServer(tls.context, { true }, { _, _ -> 1024 }) { reached++; HttpResponse.text(200, "secret") }
        val port = server.start(0)
        try {
            val answer = Socket("127.0.0.1", port).use { s ->
                s.soTimeout = 5000
                s.getOutputStream().write("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".toByteArray())
                runCatching { String(s.getInputStream().readBytes()) }.getOrDefault("")
            }
            assertTrue(answer, "HTTP" !in answer && "secret" !in answer)
            assertEquals(0, reached)
            // And a browser that does not trust the certificate gets nothing either.
            assertThrows(javax.net.ssl.SSLException::class.java) { (URL("https://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply { connectTimeout = 20_000; readTimeout = 20_000 }.inputStream }
            assertEquals(0, reached)
        } finally { server.stop() }
    }

    /** Certificates for checking with the system's own tools (openssl, macOS), only when asked for. */
    @Test fun writeSamplesForOutsideChecks() {
        val dir = System.getenv("SAAYU_CERT_SAMPLES")?.let(::File) ?: return
        dir.mkdirs()
        File(dir, "authority.pem").writeText(LocalCerts.pem(tls.authority))
        for (address in listOf("192.168.1.5", "8.8.8.8")) File(dir, "leaf-$address.pem").writeText(LocalCerts.pem(leafFor(address)))
        // What a stolen authority key might try: a certificate for a website's name.
        val website = org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(
            org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(tls.authority).subject, java.math.BigInteger.TEN, java.util.Date(now - day),
            java.util.Date(now + day), org.bouncycastle.asn1.x500.X500Name("CN=x"), tls.serverKeys.public,
        ).addExtension(org.bouncycastle.asn1.x509.Extension.subjectAlternativeName, false, org.bouncycastle.asn1.x509.GeneralNames(GeneralName(GeneralName.dNSName, "example.com")))
            .build(org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA").build(tls.authorityKeys.private))
        File(dir, "leaf-example.com.pem").writeText(LocalCerts.pem(org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(website)))
    }
}
